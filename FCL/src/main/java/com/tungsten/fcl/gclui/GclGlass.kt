package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min

/**
 * GV1.0.3 毛玻璃材质（沿用原风格去 AI 味）：
 * - 去掉旧版逐面板 SDF 折射 + RGB 色散逐像素循环（lensWarp 滚动/拖滑块时拖垮主线程，边缘彩边贴纸感重）；
 * - 同棵视图树的玻璃面板共享一张模糊底图，用硬件加速 Matrix 平移对齐绘制（零逐面板像素循环、零逐面板新位图）；
 * - 主线程只做 0.32 倍快照并立即恢复可见性，模糊放到后台单线程跑，过期结果按版本号丢弃；
 * - 表面 LinearGradient 仅在尺寸变化时重建，高光与描边 alpha 收敛。
 * 承重墙保留：叠层 onMeasure 只认 EXACTLY，绝不用 AT_MOST 撑满 wrap_content 弹层（如 GclLaunchSheet）。
 */
object GclGlass {
    private val refs = ArrayList<WeakReference<FrameLayout>>()
    private val main = Handler(Looper.getMainLooper())
    private val blurExecutor = Executors.newSingleThreadExecutor()
    private val gen = AtomicInteger(0)
    private var pending = false
    private var snapBmp: Bitmap? = null
    private var sharedBlurBmp: Bitmap? = null
    private val surfaceByTint = WeakHashMap<View, GlassSurfaceDrawable>()
    private val debounceRunnable = Runnable {
        pending = false
        doSnapshotAndBlur()
    }

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT

    fun fillColor(level: Float = GclTheme.glassLevel): Int {
        val a = (0.26f + level.coerceIn(0f, 1f) * 0.62f) * 255f
        return Color.argb(a.toInt().coerceIn(0, 255), 28, 28, 30)
    }

    fun blurRadiusPx(ctx: Context, level: Float = GclTheme.glassLevel): Float =
        GclTheme.dp(ctx, (13f - level.coerceIn(0f, 1f) * 4f))

    fun background(ctx: Context, radiusDp: Float, level: Float = GclTheme.glassLevel): GradientDrawable {
        val d = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor(level))
            cornerRadius = GclTheme.dp(ctx, radiusDp)
        }
        return d
    }

    fun attach(container: FrameLayout, radiusDp: Float) {
        if (container.getTag(R_ID_GLASS) != null) return
        val ctx = container.context
        container.clipToOutline = true
        container.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        container.background = GclTheme.rounded(0x00000000, GclTheme.dp(ctx, radiusDp))
        val backdrop = GlassLayerImageView(ctx).apply {
            visibility = if (supported()) View.VISIBLE else View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val surface = GlassSurfaceDrawable(GclTheme.dp(ctx, radiusDp).toFloat(), ctx.resources.displayMetrics.density)
        val tint = GlassLayerView(ctx).apply {
            background = surface
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        surfaceByTint[tint] = surface
        container.addView(backdrop, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container.addView(tint, 1, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container.setTag(R_ID_GLASS, GlassParts(radiusDp, backdrop, tint, surface))
        refs.add(WeakReference(container))
        container.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) requestRefresh()
        }
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = requestRefresh()
            override fun onViewDetachedFromWindow(v: View) { requestRefresh() }
        })
    }

    /** 只更新表面色调（滑块拖动时零重绘位图，直接硬件 invalidate） */
    fun invalidateTints() {
        val it = refs.iterator()
        while (it.hasNext()) {
            val c = it.next().get()
            if (c == null) { it.remove(); continue }
            val parts = c.getTag(R_ID_GLASS) as? GlassParts ?: continue
            parts.surface.setLevel(GclTheme.glassLevel)
            parts.tint.invalidate()
        }
    }

    fun updateStyle(container: FrameLayout) {
        val parts = container.getTag(R_ID_GLASS) as? GlassParts ?: return
        parts.surface.setLevel(GclTheme.glassLevel)
        parts.tint.invalidate()
    }

    fun requestRefresh() {
        if (pending) return
        pending = true
        main.postDelayed(debounceRunnable, 150)
    }

    /** 非阻塞刷新：主线程仅 0.32 倍快照，模糊在后台线程 */
    fun refreshNow() {
        if (pending) {
            main.removeCallbacks(debounceRunnable)
            pending = false
        }
        main.post { doSnapshotAndBlur() }
    }

    private class SnapTask(val px: IntArray, val w: Int, val h: Int, val blurPx: Int, val token: Int, val rootRef: WeakReference<View>, val targets: List<WeakReference<FrameLayout>>)

    private fun doSnapshotAndBlur() {
        if (!supported()) return
        val containers = ArrayList<FrameLayout>()
        val it = refs.iterator()
        while (it.hasNext()) {
            val c = it.next().get()
            if (c == null) { it.remove(); continue }
            if (c.isAttachedToWindow && c.isShown && c.width > 0 && c.height > 0) containers.add(c)
        }
        if (containers.isEmpty()) return
        val byRoot = containers.groupBy { it.rootView }
        for ((root, list) in byRoot) {
            val rw = root.width
            val rh = root.height
            if (rw <= 0 || rh <= 0) continue
            val snapW = max(1, (rw * SCALE).toInt())
            val snapH = max(1, (rh * SCALE).toInt())
            var snap = snapBmp
            if (snap == null || snap.width != snapW || snap.height != snapH) {
                snap = Bitmap.createBitmap(snapW, snapH, Bitmap.Config.ARGB_8888)
                snapBmp = snap
            }
            val cv = Canvas(snap)
            cv.drawColor(Color.BLACK)
            cv.scale(snapW.toFloat() / rw, snapH.toFloat() / rh)
            val oldVis = IntArray(list.size)
            list.forEachIndexed { i, c -> oldVis[i] = c.visibility; c.visibility = View.INVISIBLE }
            val drawn = try {
                root.draw(cv)
                true
            } catch (_: Throwable) {
                false
            } finally {
                list.forEachIndexed { i, c -> c.visibility = oldVis[i] }
            }
            if (!drawn) continue
            val px = IntArray(snapW * snapH)
            snap.getPixels(px, 0, snapW, 0, 0, snapW, snapH)
            val blurPx = max(2, (blurRadiusPx(root.context, GclTheme.glassLevel) * SCALE).toInt())
            val task = SnapTask(px, snapW, snapH, blurPx, gen.incrementAndGet(), WeakReference(root), list.map { WeakReference(it) })
            blurExecutor.execute { runBlurTask(task) }
        }
    }

    private fun runBlurTask(task: SnapTask) {
        val out = IntArray(task.w * task.h)
        boxBlur(task.px, out, task.w, task.h, task.blurPx)
        main.post {
            if (task.token != gen.get()) return@post
            val r = task.rootRef.get() ?: return@post
            val outBmp = sharedBlurBmp?.takeIf { it.width == task.w && it.height == task.h }
                ?: Bitmap.createBitmap(task.w, task.h, Bitmap.Config.ARGB_8888).also { sharedBlurBmp = it }
            outBmp.setPixels(out, 0, task.w, 0, task.w, 0, task.h)
            val rootLoc = IntArray(2)
            r.getLocationInWindow(rootLoc)
            val sx = r.width.toFloat() / task.w.toFloat()
            val sy = r.height.toFloat() / task.h.toFloat()
            for (ref in task.targets) {
                val c = ref.get() ?: continue
                if (!c.isAttachedToWindow || !c.isShown) continue
                val parts = c.getTag(R_ID_GLASS) as? GlassParts ?: continue
                val loc = IntArray(2)
                c.getLocationInWindow(loc)
                val offX = (loc[0] - rootLoc[0]).toFloat()
                val offY = (loc[1] - rootLoc[1]).toFloat()
                parts.backdrop.setFrame(outBmp, sx, sy, offX, offY)
            }
        }
    }

    /** 可分离滑动窗口箱式模糊（H+V 各一次，严格 O(w*h)，无内层循环） */
    private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, r0: Int) {
        val r = min(r0, max(1, min(w, h) / 2))
        val tmp = IntArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            var sr = 0; var sg = 0; var sb = 0
            val initR = min(w - 1, r)
            for (x in 0..initR) {
                val c = src[row + x]; sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF
            }
            var curL = 0
            var curR = initR
            for (x in 0 until w) {
                val wantL = max(0, x - r)
                val wantR = min(w - 1, x + r)
                while (curR < wantR) {
                    curR++
                    val c = src[row + curR]; sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF
                }
                while (curL < wantL) {
                    val c = src[row + curL]; sr -= (c shr 16) and 0xFF; sg -= (c shr 8) and 0xFF; sb -= c and 0xFF
                    curL++
                }
                val cnt = curR - curL + 1
                tmp[row + x] = ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
            }
        }
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in 0..min(h - 1, r)) {
                val c = tmp[k * w + x]; sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF
            }
            var curL = 0
            var curR = min(h - 1, r)
            for (y in 0 until h) {
                val wantL = max(0, y - r)
                val wantR = min(h - 1, y + r)
                while (curR < wantR) {
                    curR++
                    val c = tmp[curR * w + x]; sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF
                }
                while (curL < wantL) {
                    val c = tmp[curL * w + x]; sr -= (c shr 16) and 0xFF; sg -= (c shr 8) and 0xFF; sb -= c and 0xFF
                    curL++
                }
                val cnt = curR - curL + 1
                dst[y * w + x] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
            }
        }
    }

    private class GlassSurfaceDrawable(private val cornerPx: Float, private val density: Float) : Drawable() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val path = Path()
        private val rect = RectF()
        private var lastW = -1f
        private var lastH = -1f

        fun setLevel(level: Float) {
            fill.color = fillColor(level)
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            path.reset()
            path.addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW)
            fill.color = fillColor(GclTheme.glassLevel)
            canvas.drawPath(path, fill)
            if (lastW != rect.width() || lastH != rect.height()) {
                lastW = rect.width(); lastH = rect.height()
                sheen.shader = LinearGradient(rect.left, rect.top, rect.left, rect.top + rect.height() * 0.42f,
                    0x2EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                rim.shader = LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(0x4DFFFFFF, 0x1FFFFFFF, 0x0DFFFFFF, 0x2EFFFFFF),
                    floatArrayOf(0f, 0.2f, 0.72f, 1f), Shader.TileMode.CLAMP)
                inner.shader = LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(0x00000000, 0x00000000, 0x24000000),
                    floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
            }
            canvas.save()
            canvas.clipPath(path)
            canvas.drawRect(rect, sheen)
            canvas.restore()
            canvas.save()
            canvas.clipPath(path)
            rim.strokeWidth = max(1f, 0.85f * density)
            canvas.drawPath(path, rim)
            inner.strokeWidth = 4f * density
            canvas.drawPath(path, inner)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private data class GlassParts(val radiusDp: Float, val backdrop: GlassLayerImageView, val tint: View, val surface: GlassSurfaceDrawable)

    private const val SCALE = 0.32f
    private val R_ID_GLASS = 0x7f0b7e01

    private class GlassLayerImageView(ctx: Context) : View(ctx) {
        private var bmp: Bitmap? = null
        private val m = Matrix()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun setFrame(b: Bitmap, sx: Float, sy: Float, offX: Float, offY: Float) {
            bmp = b
            m.reset()
            m.setScale(sx, sy)
            m.postTranslate(-offX, -offY)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val b = bmp ?: return
            if (!b.isRecycled) canvas.drawBitmap(b, m, paint)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(
                if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0,
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
            )
        }
    }

    private class GlassLayerView(ctx: Context) : View(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(
                if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0,
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
            )
        }
    }
}

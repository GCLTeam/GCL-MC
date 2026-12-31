package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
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
import android.widget.ImageView
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * GV1.0 真折射液态玻璃实现（Liquid Glass，不再只是「拿系统模糊糊一层」的假毛玻璃）：
 *
 * 1. 每次刷新对页面背景做一次快照（0.5 倍缩放），做小半径高斯近似模糊（箱式模糊）；
 * 2. 对每块玻璃面板用圆角矩形有向距离场（SDF）算折射：靠近边缘一圈把背景采样往边缘外「掰」，
 *    边缘越近掰得越狠，玻璃中间的背景保持清晰——这就是真实液态玻璃的透镜折射感；
 * 3. 边缘同时做轻微色散（R/G/B 三通道按不同折射强度采样），出现真玻璃边的彩边；
 * 4. 面板表面再叠：顶部柔光 + 上亮下暗的弧形高光描边 + 底部内阴影（[GlassSurfaceDrawable]）。
 *
 * 全程只使用 android.graphics 的 Bitmap / Canvas / Drawable，不引入任何第三方库，全版本可用；
 * 玻璃强度仍由 [GclTheme.glassLevel] 控制（.30 透明 ↔ .72 色调）。
 */
object GclGlass {
    private val refs = ArrayList<WeakReference<FrameLayout>>()
    private val main = Handler(Looper.getMainLooper())
    private var pending = false

    /** 纯软件折射（Bitmap + Canvas），所有 Android 版本均可用 */
    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT

    /** rgba(30,30,34, .26 + level*.62) */
    fun fillColor(level: Float): Int {
        val a = (0.26f + level.coerceIn(0f, 1f) * 0.62f) * 255f
        return Color.argb(a.toInt().coerceIn(0, 255), 30, 30, 34)
    }

    fun blurRadiusPx(ctx: Context, level: Float): Float =
        GclTheme.dp(ctx, (13f - level.coerceIn(0f, 1f) * 4f))

    /** 通用半透明底（非 FrameLayout 的简单场合继续用它） */
    fun background(ctx: Context, radiusDp: Float, level: Float = GclTheme.glassLevel): GradientDrawable {
        val d = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor(level))
            cornerRadius = GclTheme.dp(ctx, radiusDp)
            setStroke(max(1, GclTheme.dp(ctx, 1)), 0x24FFFFFF.toInt())
        }
        return d
    }

    /** 把任意 FrameLayout 变成真折射玻璃面板：插入折射背影层（index 0）与高光着色层（index 1） */
    fun attach(container: FrameLayout, radiusDp: Float) {
        if (container.getTag(R_ID_GLASS) != null) return
        val ctx = container.context
        container.clipToOutline = true
        container.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        container.background = GclTheme.rounded(0x00000000, GclTheme.dp(ctx, radiusDp))
        val backdrop = GlassLayerImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            visibility = if (supported()) View.VISIBLE else View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val tint = GlassLayerView(ctx).apply {
            background = GlassSurfaceDrawable(GclTheme.dp(ctx, radiusDp).toFloat(), ctx.resources.displayMetrics.density)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        container.addView(backdrop, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container.addView(tint, 1, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container.setTag(R_ID_GLASS, GlassParts(radiusDp, backdrop, tint))
        refs.add(WeakReference(container))
        container.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) requestRefresh()
        }
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = requestRefresh()
            override fun onViewDetachedFromWindow(v: View) { requestRefresh() }
        })
    }

    /** 圆角/玻璃强度/主题变化时刷新描边高光层 */
    fun updateStyle(container: FrameLayout) {
        val parts = container.getTag(R_ID_GLASS) as? GlassParts ?: return
        val ctx = container.context
        container.background = GclTheme.rounded(0x00000000, GclTheme.dp(ctx, parts.radiusDp))
        parts.tint.background = GlassSurfaceDrawable(
            GclTheme.dp(ctx, parts.radiusDp).toFloat(),
            ctx.resources.displayMetrics.density
        )
    }

    /** 全量刷新（切页 / 弹层 / 滚动后触发，合并 60ms 内多次请求） */
    fun requestRefresh() {
        if (pending) return
        pending = true
        main.postDelayed({
            pending = false
            refreshNow()
        }, 90)
    }

    fun refreshNow() {
        val containers = ArrayList<FrameLayout>()
        val it = refs.iterator()
        while (it.hasNext()) {
            val c = it.next().get()
            if (c == null) { it.remove(); continue }
            updateStyle(c)
            if (supported() && c.isAttachedToWindow && c.isShown && c.width > 0 && c.height > 0) {
                containers.add(c)
            }
        }
        if (containers.isEmpty()) return
        // 同一棵视图树的玻璃面板共用一次根视图快照 + 一次模糊
        val byRoot = containers.groupBy { it.rootView }
        for ((root, list) in byRoot) {
            val rw = root.width
            val rh = root.height
            if (rw <= 0 || rh <= 0) continue
            val snapW = max(1, (rw * SCALE).toInt())
            val snapH = max(1, (rh * SCALE).toInt())
            val snap = Bitmap.createBitmap(snapW, snapH, Bitmap.Config.ARGB_8888)
            val cv = Canvas(snap)
            cv.scale(snapW.toFloat() / rw, snapH.toFloat() / rh)
            // 隐藏所有玻璃面板，避免玻璃把自己（旧快照）拍进背影
            val oldVis = IntArray(list.size)
            list.forEachIndexed { i, c -> oldVis[i] = c.visibility; c.visibility = View.INVISIBLE }
            val drawn = try {
                root.draw(cv)
                true
            } catch (_: Throwable) {
                false
            }
            list.forEachIndexed { i, c -> c.visibility = oldVis[i] }
            if (!drawn) continue
            val density = root.resources.displayMetrics.density
            val blurPx = max(1, (blurRadiusPx(root.context, GclTheme.glassLevel) * SCALE).toInt())
            val blurred = blurCopy(snap, blurPx)
            snap.recycle()
            val rootLoc = IntArray(2)
            root.getLocationInWindow(rootLoc)
            for (c in list) {
                val parts = c.getTag(R_ID_GLASS) as? GlassParts ?: continue
                val loc = IntArray(2)
                c.getLocationInWindow(loc)
                val ox = (loc[0] - rootLoc[0]) * SCALE
                val oy = (loc[1] - rootLoc[1]) * SCALE
                val pw = max(1, (c.width * SCALE).toInt())
                val ph = max(1, (c.height * SCALE).toInt())
                val radiusPx = GclTheme.dp(c.context, parts.radiusDp) * SCALE
                val out = lensWarp(blurred, ox, oy, pw, ph, radiusPx, density)
                parts.backdrop.setImageBitmap(out)
            }
            // 只回收用完的模糊底图（ImageView 里显示的是 lensWarp 产出的新图）
            blurred.recycle()
        }
    }

    /**
     * 从快照里按圆角矩形 SDF 做透镜折射 + 色散，输出面板大小（pw×ph）的位图。
     * 采样坐标用快照像素（面板左上角在快照里的位置为 ox,oy）。
     */
    private fun lensWarp(
        src: Bitmap, ox: Float, oy: Float, pw: Int, ph: Int, radius: Float, density: Float
    ): Bitmap {
        val sw = src.width
        val sh = src.height
        val srcPx = IntArray(sw * sh)
        src.getPixels(srcPx, 0, sw, 0, 0, sw, sh)
        val out = IntArray(pw * ph)
        val w = pw.toFloat()
        val h = ph.toFloat()
        val r = min(radius, min(w, h) / 2f)
        // 折射带宽：面板短边的 14% 左右，至少 12px 快照像素
        val band = max(10f, min(w, h) * 0.16f)
        val strength = band * 0.88f
        val fringe = 0.16f
        val half = 1.0f
        for (y in 0 until ph) {
            val fy = y + 0.5f
            for (x in 0 until pw) {
                val fx = x + 0.5f
                val dIn = inset(fx, fy, w, h, r)
                if (dIn <= 0f) {
                    out[y * pw + x] = 0
                    continue
                }
                var dx = 0f
                var dy = 0f
                var edge = 0f
                if (dIn < band) {
                    edge = 1f - dIn / band
                    val nx0 = inset(fx + half, fy, w, h, r) - inset(fx - half, fy, w, h, r)
                    val ny0 = inset(fx, fy + half, w, h, r) - inset(fx, fy - half, w, h, r)
                    val len = sqrt(nx0 * nx0 + ny0 * ny0).coerceAtLeast(0.0001f)
                    val nx = nx0 / len
                    val ny = ny0 / len
                    val shift = edge * edge * strength
                    dx = -nx * shift
                    dy = -ny * shift
                }
                val sx = ox + fx + dx
                val sy = oy + fy + dy
                val fr = edge * fringe
                val cr = sampleCh(srcPx, sw, sh, sx + dx * fr, sy + dy * fr, 16)
                val cg = sampleCh(srcPx, sw, sh, sx, sy, 8)
                val cb = sampleCh(srcPx, sw, sh, sx - dx * fr, sy - dy * fr, 0)
                out[y * pw + x] = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
            }
        }
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, pw, 0, 0, pw, ph)
        return bmp
    }

    /** 圆角矩形内部距离：>0 在形状内，0 在边界，<0 在外部 */
    private fun inset(x: Float, y: Float, w: Float, h: Float, r: Float): Float {
        val qx = abs(x - w / 2f) - (w / 2f - r)
        val qy = abs(y - h / 2f) - (h / 2f - r)
        val ax = max(qx, 0f)
        val ay = max(qy, 0f)
        val outside = sqrt(ax * ax + ay * ay) + min(max(qx, qy), 0f) - r
        return -outside
    }

    /** 双线性采样单通道（shift: 16=R, 8=G, 0=B），越界取边缘像素 */
    private fun sampleCh(px: IntArray, w: Int, h: Int, fx: Float, fy: Float, shift: Int): Int {
        val x = fx.coerceIn(0f, (w - 1).toFloat())
        val y = fy.coerceIn(0f, (h - 1).toFloat())
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = min(x0 + 1, w - 1)
        val y1 = min(y0 + 1, h - 1)
        val tx = x - x0
        val ty = y - y0
        val c00 = (px[y0 * w + x0] ushr shift) and 0xFF
        val c10 = (px[y0 * w + x1] ushr shift) and 0xFF
        val c01 = (px[y1 * w + x0] ushr shift) and 0xFF
        val c11 = (px[y1 * w + x1] ushr shift) and 0xFF
        val top = c00 + (c10 - c00) * tx
        val bot = c01 + (c11 - c01) * tx
        return (top + (bot - top) * ty + 0.5f).toInt().coerceIn(0, 255)
    }

    /** 可分离箱式模糊（跑两遍近似高斯），原地返回新图 */
    private fun blurCopy(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val r = radius.coerceIn(1, 24)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(2) {
            boxBlurH(pixels, tmp, w, h, r)
            boxBlurV(tmp, pixels, w, h, r)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun boxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val base = y * w
            var a = 0; var rr = 0; var gg = 0; var bb = 0
            for (i in -r..r) {
                val c = src[base + i.coerceIn(0, w - 1)]
                a += (c ushr 24) and 0xFF; rr += (c ushr 16) and 0xFF; gg += (c ushr 8) and 0xFF; bb += c and 0xFF
            }
            for (x in 0 until w) {
                dst[base + x] = ((a / div) shl 24) or ((rr / div) shl 16) or ((gg / div) shl 8) or (bb / div)
                val out = src[base + (x - r).coerceIn(0, w - 1)]
                val inn = src[base + (x + r + 1).coerceIn(0, w - 1)]
                a += ((inn ushr 24) and 0xFF) - ((out ushr 24) and 0xFF)
                rr += ((inn ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
                gg += ((inn ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
                bb += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    private fun boxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var a = 0; var rr = 0; var gg = 0; var bb = 0
            for (i in -r..r) {
                val c = src[i.coerceIn(0, h - 1) * w + x]
                a += (c ushr 24) and 0xFF; rr += (c ushr 16) and 0xFF; gg += (c ushr 8) and 0xFF; bb += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((a / div) shl 24) or ((rr / div) shl 16) or ((gg / div) shl 8) or (bb / div)
                val out = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inn = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                a += ((inn ushr 24) and 0xFF) - ((out ushr 24) and 0xFF)
                rr += ((inn ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
                gg += ((inn ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
                bb += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    /** 玻璃表面层：半透明色调 + 顶部柔光 + 上亮下暗的折射边高光 + 底部内阴影 */
    private class GlassSurfaceDrawable(private val radiusPx: Float, private val density: Float) : Drawable() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rect = RectF()
        private val path = Path()
        private val radii = FloatArray(8)

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            val r = min(radiusPx, min(rect.width(), rect.height()) / 2f)
            radii.fill(r)
            path.reset()
            path.addRoundRect(rect, radii, Path.Direction.CW)

            // 1) 半透明色调
            fill.color = fillColor(GclTheme.glassLevel)
            canvas.drawPath(path, fill)

            // 2) 顶部柔光（内高光）
            canvas.save()
            canvas.clipPath(path)
            sheen.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.top + rect.height() * 0.46f,
                0x5CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
            )
            canvas.drawRect(rect, sheen)
            canvas.restore()

            // 3) 折射边高光：上亮下暗，左上更亮（像光从上方打进来的玻璃边）
            rim.strokeWidth = max(1.1f * density, 1.4f)
            rim.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(0xE6FFFFFF.toInt(), 0x66FFFFFF, 0x14FFFFFF, 0x80FFFFFF.toInt()),
                floatArrayOf(0f, 0.22f, 0.68f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rim)

            // 4) 底部内阴影（玻璃的厚度感）
            canvas.save()
            canvas.clipPath(path)
            inner.strokeWidth = 7f * density
            inner.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(0x00000000, 0x00000000, 0x4D000000.toInt()),
                floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, inner)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private data class GlassParts(val radiusDp: Float, val backdrop: ImageView, val tint: View)

    private const val SCALE = 0.5f
    private val R_ID_GLASS = 0x7f0b7e01

    /**
     * GV1.0.2 修复：玻璃面板会往容器里塞两层 MATCH_PARENT 叠层（折射背影 + 高光着色）。
     * 普通 View/ImageView 在 AT_MOST 测量下会取满可用高度，把 wrap_content 的玻璃容器（如底部启动面板
     * GclLaunchSheet）撑到整屏高——模拟器实测「该版本尚未安装」面板下方大片空白。
     * 叠层在测量阶段只认 EXACTLY（＝固定高度容器），其余报 0，不参与撑大容器；
     * FrameLayout 的第二轮测量会按 MATCH_PARENT 把它们重新量成容器最终大小。
     */
    private class GlassLayerView(ctx: Context) : View(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(
                if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0,
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
            )
        }
    }

    private class GlassLayerImageView(ctx: Context) : ImageView(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(
                if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0,
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
            )
        }
    }
}

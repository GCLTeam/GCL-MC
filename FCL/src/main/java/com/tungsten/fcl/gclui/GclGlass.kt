package com.tungsten.fcl.gclui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import java.lang.ref.WeakReference
import kotlin.math.max

/**
 * v17 玻璃材质（Liquid Glass）实现：
 * - 安卓 12（API 31）及以上：对玻璃面板背后的画面做快照，用系统 RenderEffect 真模糊，再叠半透明底与细描边；
 * - 安卓 11 及以下：自动降级为半透明底 + 细描边（无模糊）；
 * - 不引入任何第三方库。玻璃强度由 [GclTheme.glassLevel] 统一控制（.30 透明 ↔ .72 色调）。
 */
object GclGlass {
    private val refs = ArrayList<WeakReference<FrameLayout>>()
    private val main = Handler(Looper.getMainLooper())
    private var pending = false

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** rgba(30,30,34, .26 + level*.62) */
    fun fillColor(level: Float): Int {
        val a = (0.26f + level.coerceIn(0f, 1f) * 0.62f) * 255f
        return android.graphics.Color.argb(a.toInt().coerceIn(0, 255), 30, 30, 34)
    }

    fun blurRadiusPx(ctx: Context, level: Float): Float =
        GclTheme.dp(ctx, (26f - level.coerceIn(0f, 1f) * 10f))

    fun background(ctx: Context, radiusDp: Float, level: Float = GclTheme.glassLevel): GradientDrawable {
        val d = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor(level))
            cornerRadius = GclTheme.dp(ctx, radiusDp)
            setStroke(max(1, GclTheme.dp(ctx, 1)), 0x24FFFFFF.toInt())
        }
        return d
    }

    /** 把任意 FrameLayout 变成玻璃面板：插入模糊背影层（index 0）与着色描边层（index 1） */
    fun attach(container: FrameLayout, radiusDp: Float) {
        if (container.getTag(R_ID_GLASS) != null) return
        val ctx = container.context
        container.clipToOutline = true
        container.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        container.background = GclTheme.rounded(0x00000000, GclTheme.dp(ctx, radiusDp))
        val backdrop = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            visibility = if (supported()) View.VISIBLE else View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val tint = View(ctx).apply {
            background = background(ctx, radiusDp)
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

    /** 设置新圆角（外观页切玻璃强度/重建时用不到，尺寸变化时调用） */
    fun updateStyle(container: FrameLayout) {
        val parts = container.getTag(R_ID_GLASS) as? GlassParts ?: return
        val ctx = container.context
        container.background = GclTheme.rounded(0x00000000, GclTheme.dp(ctx, parts.radiusDp))
        parts.tint.background = background(ctx, parts.radiusDp)
        parts.backdrop.setRenderEffect(
            if (supported()) RenderEffect.createBlurEffect(
                blurRadiusPx(ctx, GclTheme.glassLevel),
                blurRadiusPx(ctx, GclTheme.glassLevel),
                Shader.TileMode.CLAMP
            ) else null
        )
    }

    /** 全量刷新（切页 / 弹层 / 滚动后触发，60ms 合并一次） */
    fun requestRefresh() {
        if (pending) return
        pending = true
        main.postDelayed({
            pending = false
            refreshNow()
        }, 60)
    }

    fun refreshNow() {
        val it = refs.iterator()
        while (it.hasNext()) {
            val c = it.next().get()
            if (c == null) { it.remove(); continue }
            updateStyle(c)
            if (supported()) capture(c)
        }
    }

    private fun capture(container: FrameLayout) {
        val parts = container.getTag(R_ID_GLASS) as? GlassParts ?: return
        val w = container.width
        val h = container.height
        if (w <= 0 || h <= 0 || !container.isAttachedToWindow || !container.isShown) return
        val root = container.rootView ?: return
        val loc = IntArray(2)
        container.getLocationInWindow(loc)
        val scale = 0.34f
        val bw = max(1, (w * scale).toInt())
        val bh = max(1, (h * scale).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw.toFloat() / w, bh.toFloat() / h)
        cv.translate(-loc[0].toFloat(), -loc[1].toFloat())
        val old = container.visibility
        container.visibility = View.INVISIBLE
        try {
            root.draw(cv)
        } catch (_: Throwable) {
            container.visibility = old
            return
        }
        container.visibility = old
        val r = blurRadiusPx(container.context, GclTheme.glassLevel)
        parts.backdrop.setImageBitmap(bmp)
        parts.backdrop.setRenderEffect(
            RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
        )
        parts.tint.background = background(container.context, parts.radiusDp)
    }

    private data class GlassParts(val radiusDp: Float, val backdrop: ImageView, val tint: View)

    private val R_ID_GLASS = 0x7f0b7e01
}
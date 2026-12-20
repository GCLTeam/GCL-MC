package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * 全屏氛围背景（V6 深色玻璃底层）：
 * 石墨黑纵向渐变 + 右上蓝色柔光 + 左下靛蓝微光；浅色模式为暖灰底 + 淡蓝柔光。
 * 用 onDraw 渐变绘制，不依赖位图与 RenderEffect，低端机也不掉帧。
 */
class GclBackgroundView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shaderTop: Shader? = null
    private var shaderGlow: Shader? = null
    private var shaderGlow2: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val dark = GclTheme.dark(context)
        val top = if (dark) 0xFF0B1326.toInt() else 0xFFF7F9FF.toInt()
        val bottom = if (dark) 0xFF02040A.toInt() else 0xFFECEEF4.toInt()
        shaderTop = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        val glowColor = if (dark) Color.argb(92, 10, 132, 255) else Color.argb(46, 0, 122, 255)
        shaderGlow = RadialGradient(
            w * 0.88f, h * 0.10f, w * 0.72f,
            intArrayOf(glowColor, Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        val glow2 = if (dark) Color.argb(52, 70, 90, 255) else Color.argb(30, 90, 120, 255)
        shaderGlow2 = RadialGradient(
            w * 0.05f, h * 0.62f, w * 0.62f,
            intArrayOf(glow2, Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = shaderTop
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = shaderGlow
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = shaderGlow2
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }
}
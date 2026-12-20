package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * 1.5.0 背景：iOS 系统底色（暗：纯黑 #000；亮：#F2F2F7），不再叠加蓝色光晕。
 * 视觉重心交给真实 Minecraft 美术与内容卡片，符合 Apple Games 的内容优先原则。
 */
class GclBackgroundView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val paint = Paint()
    private var shader: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val dark = GclTheme.dark(context)
        val top = if (dark) 0xFF000000.toInt() else 0xFFF9F9FB.toInt()
        val bottom = if (dark) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
        shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        paint.shader = shader
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }
}
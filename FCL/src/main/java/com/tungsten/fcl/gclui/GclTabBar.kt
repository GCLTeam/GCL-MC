package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.tungsten.fcl.R

/**
 * 底部悬浮胶囊四 tab（V6 概念稿）：毛玻璃深色胶囊 + 选中项淡蓝胶囊底 + 蓝色图标文字。
 * 纯自研 onDraw 视图，不依赖第三方组件库。
 */
class GclTabBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onTabSelected(index: Int)
    }

    var listener: Listener? = null

    private val iconRes = intArrayOf(
        R.drawable.ic_gcl_home,
        R.drawable.ic_gcl_versions,
        R.drawable.ic_gcl_person,
        R.drawable.ic_gcl_gear
    )
    private var labels = arrayOf("首页", "版本", "账号", "设置")
    private var icons: Array<Drawable?> = Array(4) { null }
    private var selected = 0
    private var pressed = -1
    private var downX = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val childRect = RectF()

    private val density = resources.displayMetrics.density
    private fun d(v: Float) = v * density

    init {
        isClickable = true
        icons = Array(iconRes.size) { ContextCompat.getDrawable(context, iconRes[it])?.mutate() }
    }

    fun setLabels(array: Array<String>) {
        labels = array
        invalidate()
    }

    /** index 传 -1 表示当前页不属于四个 tab（如版本管理/下载页），只清高亮不触发回调 */
    fun setSelected(index: Int, notify: Boolean = false) {
        val clamped = if (index < 0) -1 else index.coerceIn(0, labels.size - 1)
        if (selected != clamped) {
            selected = clamped
            invalidate()
            if (notify && clamped >= 0) listener?.onTabSelected(clamped)
        }
    }

    fun getSelected(): Int = selected

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxW = d(520f).toInt()
        val w = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED -> maxW
            else -> minOf(MeasureSpec.getSize(widthMeasureSpec), maxW)
        }
        setMeasuredDimension(w, MeasureSpec.getSize(heightMeasureSpec))
    }

    private fun indexAt(x: Float, y: Float): Int {
        if (y < 0 || y > height) return -1
        val n = labels.size
        val idx = (x / (width.toFloat() / n)).toInt()
        return if (idx in 0 until n) idx else -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = indexAt(event.x, event.y)
                downX = event.x
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val now = indexAt(event.x, event.y)
                if (now != pressed) {
                    pressed = now
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                val up = if (kotlin.math.abs(event.x - downX) < d(24f)) indexAt(event.x, event.y) else -1
                pressed = -1
                invalidate()
                if (up >= 0) {
                    performClick()
                    if (up != selected) {
                        selected = up
                        invalidate()
                        listener?.onTabSelected(selected)
                    }
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = -1
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f
        // 胶囊底：深色玻璃 + 1dp 高光描边
        fill.color = GclTheme.glass(context)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, fill)
        stroke.color = GclTheme.stroke(context)
        stroke.strokeWidth = d(1f)
        rect.set(d(0.5f), d(0.5f), w - d(0.5f), h - d(0.5f))
        canvas.drawRoundRect(rect, radius, radius, stroke)

        val n = labels.size
        val colW = w / n
        for (i in 0 until n) {
            val left = i * colW
            val isSel = i == selected
            if (isSel) {
                fill.color = GclTheme.tabSelected(context)
                childRect.set(left + d(4f), d(4f), left + colW - d(4f), h - d(4f))
                canvas.drawRoundRect(childRect, radius - d(4f), radius - d(4f), fill)
            }
            val color = when {
                isSel -> GclTheme.blue(context)
                i == pressed -> GclTheme.label(context)
                else -> GclTheme.secondary(context)
            }
            val iconSize = d(22f)
            val cx = left + colW / 2f
            val iconTop = h * 0.16f
            icons[i]?.let { icon ->
                icon.setTint(color)
                icon.setBounds(
                    (cx - iconSize / 2f).toInt(), iconTop.toInt(),
                    (cx + iconSize / 2f).toInt(), (iconTop + iconSize).toInt()
                )
                icon.draw(canvas)
            }
            textPaint.color = color
            textPaint.textSize = d(11f)
            textPaint.typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(labels[i], cx, h * 0.86f, textPaint)
        }
    }
}
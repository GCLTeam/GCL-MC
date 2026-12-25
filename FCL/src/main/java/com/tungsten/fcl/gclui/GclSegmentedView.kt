package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/** iOS 分段控件（版本页 已安装/可下载/整合包）：深色轨道 + 选中项浅色胶囊。 */
class GclSegmentedView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onSegmentSelected(index: Int)
    }

    var listener: Listener? = null
    private var labels: List<String> = listOf("已安装", "可下载", "整合包")
    private var selected = 0
    private val density = resources.displayMetrics.density
    private fun d(v: Float) = v * density

    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    fun setLabels(list: List<String>) {
        labels = list
        selected = selected.coerceIn(0, list.size - 1)
        invalidate()
    }

    fun setSelectedIndex(index: Int, notify: Boolean = false) {
        val v = index.coerceIn(0, labels.size - 1)
        if (v != selected) {
            selected = v
            invalidate()
            if (notify) listener?.onSegmentSelected(v)
        }
    }

    fun getSelectedIndex(): Int = selected

    private var downX = 0f
    private fun indexAt(x: Float, y: Float, slack: Float): Int {
        if (width <= 0) return -1
        if (y < -slack || y > height + slack) return -1
        val cx = x.coerceIn(0f, (width - 1).toFloat())
        return (cx / (width.toFloat() / labels.size)).toInt().coerceIn(0, labels.size - 1)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                isPressed = true
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                return true
            }
            MotionEvent.ACTION_UP -> {
                isPressed = false
                // GCL 1.7.5：允许 18dp 边缘误差，避免点在分段控件边缘时没反应
                if (kotlin.math.abs(event.x - downX) > d(28f)) return true
                val idx = indexAt(event.x, event.y, d(18f))
                if (idx < 0) return true
                performClick()
                if (idx != selected) {
                    selected = idx
                    invalidate()
                    listener?.onSegmentSelected(selected)
                }
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        track.color = if (GclTheme.dark(context)) 0xFF161A23.toInt() else 0xFFE5E7EE.toInt()
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, track)

        val segW = w / labels.size
        thumb.color = if (GclTheme.dark(context)) 0xFF3B4150.toInt() else 0xFFFFFFFF.toInt()
        rect.set(
            selected * segW + d(3f), d(3f),
            (selected + 1) * segW - d(3f), h - d(3f)
        )
        canvas.drawRoundRect(rect, r - d(3f), r - d(3f), thumb)

        text.textSize = d(14f)
        val baseline = h / 2f - (text.descent() + text.ascent()) / 2f
        for (i in labels.indices) {
            val isSel = i == selected
            text.color = if (isSel) GclTheme.label(context) else GclTheme.secondary(context)
            text.typeface = if (isSel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(labels[i], (i + 0.5f) * segW, baseline, text)
        }
    }
}
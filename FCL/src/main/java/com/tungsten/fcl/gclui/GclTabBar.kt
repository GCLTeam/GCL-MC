package com.tungsten.fcl.gclui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.content.ContextCompat
import com.tungsten.fcl.R

/**
 * iOS 26 风格悬浮胶囊标签栏（GCL 1.5.0）：
 * 暗色液态玻璃底 + 顶部高光细线；选中项由弹簧感缓动滑块跟随（OvershootInterpolator），
 * 点击触发轻触觉反馈。四个 tab：游戏 / 版本 / 站点 / 我的。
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
        R.drawable.ic_gcl_globe,
        R.drawable.ic_gcl_person
    )
    private var labels = arrayOf("游戏", "版本", "站点", "我的")
    private var icons: Array<Drawable?> = Array(iconRes.size) { null }
    private var selected = 0
    private var pressed = -1
    private var downX = 0f

    /** 当前滑块中心（像素），用于在两 tab 间做弹性过渡 */
    private var bubbleCenter = -1f
    private var bubbleAnim: ValueAnimator? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val childRect = RectF()

    private val density = resources.displayMetrics.density
    private fun d(v: Float) = v * density

    init {
        isClickable = true
        icons = Array(iconRes.size) { ContextCompat.getDrawable(context, iconRes[it])?.mutate() }
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setLabels(array: Array<String>) {
        if (array.size != iconRes.size) return
        labels = array
        invalidate()
    }

    /** index 传 -1 表示当前页不属于四个 tab（如旧下载/设置页），只清高亮不触发回调 */
    fun setSelected(index: Int, notify: Boolean = false) {
        val clamped = if (index < 0) -1 else index.coerceIn(0, labels.size - 1)
        if (selected != clamped) {
            selected = clamped
            if (clamped >= 0) animateBubbleTo(clamped) else invalidate()
            if (notify && clamped >= 0) listener?.onTabSelected(clamped)
        }
    }

    fun getSelected(): Int = selected

    private fun tabCenter(index: Int): Float =
        if (width == 0) -1f else (index + 0.5f) * (width / labels.size.toFloat())

    private fun animateBubbleTo(index: Int) {
        val target = tabCenter(index)
        if (target < 0f) return
        if (bubbleCenter < 0f || !isLaidOut) {
            bubbleCenter = target
            invalidate()
            return
        }
        bubbleAnim?.cancel()
        bubbleAnim = ValueAnimator.ofFloat(bubbleCenter, target).apply {
            duration = 420L
            interpolator = OvershootInterpolator(0.85f)
            addUpdateListener {
                bubbleCenter = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bubbleCenter = if (selected >= 0) tabCenter(selected) else -1f
    }

    override fun onDetachedFromWindow() {
        bubbleAnim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxW = d(520f).toInt()
        val w = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED -> maxW
            else -> minOf(MeasureSpec.getSize(widthMeasureSpec), maxW)
        }
        setMeasuredDimension(w, MeasureSpec.getSize(heightMeasureSpec))
    }

    /**
     * 命中检测（GCL 1.7.5）：手指落在胶囊边缘外 18dp 内也算命中。
     * 旧实现要求落点严格在 View 内，竖屏贴底时手指略滑出上沿就整次点击丢失（表现为「点了没反应」）。
     */
    private fun indexAt(x: Float, y: Float, slack: Float = 0f): Int {
        if (width <= 0) return -1
        if (y < -slack || y > height + slack) return -1
        if (x < -slack || x > width + slack) return -1
        val n = labels.size
        val cx = x.coerceIn(0f, (width - 1).toFloat())
        val idx = (cx / (width.toFloat() / n)).toInt()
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
                val up = if (kotlin.math.abs(event.x - downX) < d(28f)) indexAt(event.x, event.y, d(18f)) else -1
                pressed = -1
                invalidate()
                if (up >= 0) {
                    performClick()
                    if (up != selected) {
                        selected = up
                        animateBubbleTo(up)
                        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        listener?.onTabSelected(selected)
                    } else {
                        animateBubbleTo(up)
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
        val dark = GclTheme.dark(context)

        // 胶囊底：液态玻璃
        fill.shader = null
        fill.color = if (dark) 0xB81C1C1E.toInt() else 0xC7FFFFFF.toInt()
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, fill)

        // 顶部高光细线（模拟玻璃上缘反光）
        highlight.strokeWidth = d(1f)
        highlight.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(0x00FFFFFF, if (dark) 0x59FFFFFF else 0x99FFFFFF.toInt(), 0x00FFFFFF),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawLine(radius, d(1.2f), w - radius, d(1.2f), highlight)
        highlight.shader = null

        stroke.color = if (dark) 0x14FFFFFF.toInt() else 0x10000000.toInt()
        stroke.strokeWidth = d(1f)
        rect.set(d(0.5f), d(0.5f), w - d(0.5f), h - d(0.5f))
        canvas.drawRoundRect(rect, radius, radius, stroke)

        val n = labels.size
        val colW = w / n
        val bubbleW = colW - d(8f)

        // 选中滑块：先画底，再画内容，保证高光在上面
        if (selected >= 0 && bubbleCenter >= 0f) {
            fill.color = if (dark) 0x2EFFFFFF.toInt() else 0xDFFFFFFF.toInt()
            childRect.set(
                bubbleCenter - bubbleW / 2f, d(4f),
                bubbleCenter + bubbleW / 2f, h - d(4f)
            )
            canvas.drawRoundRect(childRect, radius - d(4f), radius - d(4f), fill)
            stroke.color = if (dark) 0x1FFFFFFF else 0x14000000
            stroke.strokeWidth = d(0.8f)
            canvas.drawRoundRect(childRect, radius - d(4f), radius - d(4f), stroke)
        }

        for (i in 0 until n) {
            val left = i * colW
            val cx = left + colW / 2f
            val isSel = i == selected
            val color = when {
                isSel -> GclTheme.blue(context)
                i == pressed -> GclTheme.label(context)
                else -> GclTheme.secondary(context)
            }
            val iconSize = d(22f)
            val iconTop = h * 0.16f
            // 选中图标轻微上浮 1dp（iOS 26 交互反馈）
            val lift = if (isSel) -d(1f) else 0f
            icons[i]?.let { icon ->
                icon.setTint(color)
                icon.setBounds(
                    (cx - iconSize / 2f).toInt(), (iconTop + lift).toInt(),
                    (cx + iconSize / 2f).toInt(), (iconTop + lift + iconSize).toInt()
                )
                icon.draw(canvas)
            }
            textPaint.color = color
            textPaint.textSize = d(10.5f)
            textPaint.typeface = GclTheme.typeface(if (isSel) 600 else 500)
            canvas.drawText(labels[i], cx, h * 0.85f + lift, textPaint)
        }
    }
}
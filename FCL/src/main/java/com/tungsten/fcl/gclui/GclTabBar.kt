package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R

private fun dpi(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

/**
 * v17 底部 Tab 栏：玻璃胶囊（模糊背影 + 半透明底 + 细描边），
 * 4 个图标＋文字项（游戏 / 版本 / 站点 / 我的），选中项有白色半透明胶囊滑块。
 * 滚动时可由 GclRouter 调用 [setMinimized] 收起文字、只留图标。
 */
class GclTabBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onTabSelected(index: Int)
    }

    var listener: Listener? = null

    var selected: Int = 0
        private set

    private var labels = arrayOf("游戏", "版本", "站点", "我的")
    private val icons = intArrayOf(
        R.drawable.ic_gcl_home, R.drawable.ic_gcl_cube, R.drawable.ic_gcl_globe, R.drawable.ic_gcl_person
    )
    private val items = ArrayList<LinearLayout>()
    private val iconViews = ArrayList<ImageView>()
    private val labelViews = ArrayList<TextView>()
    private var pill: View? = null
    private var track: FrameLayout? = null
    private var minimized = false

    init {
        GclGlass.attach(this, 31f)
        clipToOutline = true
        val t = FrameLayout(context)
        track = t
        addView(t, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val p = View(context).apply {
            background = GclTheme.rounded(0x29FFFFFF, dpi(context, 18f).toFloat())
            layoutParams = FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT).apply {
                topMargin = dpi(context, 5f)
                bottomMargin = dpi(context, 5f)
            }
        }
        pill = p
        t.addView(p)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        t.addView(row)
        for (i in 0 until 4) {
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { v ->
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    selectFromUser(i)
                }
            }
            val iv = ImageView(context).apply {
                setImageResource(icons[i])
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            item.addView(iv, LinearLayout.LayoutParams(dpi(context, 22f), dpi(context, 22f)))
            val tv = TextView(context).apply {
                text = labels[i]
                textSize = 10.5f
                includeFontPadding = false
                typeface = GclTheme.typeface(500)
                gravity = Gravity.CENTER
            }
            item.addView(tv, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpi(context, 3f)
            })
            items.add(item)
            iconViews.add(iv)
            labelViews.add(tv)
            row.addView(item, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        paintItems()
    }

    fun setLabels(labels: Array<String>) {
        if (labels.size < 4) return
        this.labels = labels
        for (i in 0 until 4) labelViews[i].text = labels[i]
    }

    fun setSelected(index: Int) {
        if (index == selected && index >= 0) return
        selected = index
        paintItems()
    }

    private fun selectFromUser(index: Int) {
        val changed = selected != index
        setSelected(index)
        if (changed || true) listener?.onTabSelected(index)
    }

    private fun paintItems() {
        for (i in 0 until 4) {
            val on = selected == i
            val color = if (on) GclTheme.label(context) else GclTheme.tertiary(context)
            GclTheme.tintIcon(iconViews[i], color)
            labelViews[i].setTextColor(color)
            labelViews[i].typeface = GclTheme.typeface(if (on) 600 else 500)
            labelViews[i].alpha = if (minimized) 0f else 1f
            iconViews[i].scaleX = if (on) 1.06f else 1f
            iconViews[i].scaleY = if (on) 1.06f else 1f
            items[i].translationY = if (minimized) dpi(context, 5f).toFloat() else 0f
        }
        val p = pill ?: return
        if (selected < 0 || track == null || track!!.width <= 0) {
            p.visibility = View.INVISIBLE
            return
        }
        p.visibility = View.VISIBLE
        val w = track!!.width / 4f
        val m = dpi(context, 4f).toFloat()
        val lp = p.layoutParams as FrameLayout.LayoutParams
        lp.width = (w - m * 2).toInt().coerceAtLeast(0)
        lp.leftMargin = (w * selected + m).toInt()
        p.layoutParams = lp
    }

    fun setMinimized(min: Boolean) {
        if (minimized == min) return
        minimized = min
        for (i in 0 until 4) {
            labelViews[i].animate().alpha(if (min) 0f else 1f).setDuration(160).start()
            items[i].animate().translationY(if (min) dpi(context, 5f).toFloat() else 0f).setDuration(180)
                .setInterpolator(PathInterpolator(0.3f, 0f, 0.2f, 1f)).start()
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        paintItems()
    }
}

/** 玻璃圆形图标按钮（底部搜索键 #searchBtn / 推入页返回圆钮） */
class GclGlassIconButton @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val icon: ImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    init {
        GclGlass.attach(this, 28f)
        clipToOutline = true
        isClickable = true
        addView(icon, LayoutParams(dpi(context, 24f), dpi(context, 24f), Gravity.CENTER))
    }

    fun setIcon(res: Int, tint: Int) {
        icon.setImageResource(res)
        GclTheme.tintIcon(icon, tint)
    }

    override fun performClick(): Boolean {
        animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction {
            animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(android.view.animation.OvershootInterpolator(2.2f)).start()
        }.start()
        return super.performClick()
    }
}
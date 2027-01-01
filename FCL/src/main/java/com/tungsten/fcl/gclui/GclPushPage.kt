package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * 推入页基类（v17 .push）：全屏黑底、自右滑入、左侧 26dp 边缘右滑返回（>80dp 生效）。
 * 同时提供 v17 推入页公共顶部栏（玻璃圆返回键 + 返回字样 + 居中标题）与滚动容器。
 */
abstract class GclPushPage(protected val activity: MainActivity) : FrameLayout(activity) {
    protected val c: Context get() = context
    private var downX = 0f
    private var dragging = false
    private var edgeEligible = false

    init {
        layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(GclTheme.bg(c))
        clipChildren = true
        isClickable = true
    }

    /** 子类在此返回页面内容视图（通常由 scrollPage(...) 生成） */
    abstract fun createView(): View

    fun build() {
        val v = createView()
        addView(v, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** 返回 true 表示允许关闭（例如有未保存状态时可拦截） */
    open fun onWillPop(): Boolean = true


    protected fun statusBarH(): Int = runCatching {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) resources.getDimensionPixelSize(id) else GclKit.dp(c, 24)
    }.getOrDefault(GclKit.dp(c, 24))

    /** 标准推入页骨架：固定顶部栏（玻璃圆返回键 + 返回字样 + 标题）＋ 其下可滚动内容列 */
    /**
     * GV1.0.1 第五批修：占位必须插到 col 的最前面（index 0）。
     * 旧代码 col.addView 追加到末尾：先建内容再调 frameWithHeader 的页面（设置/更多系统设置/账户/键位等）
     * 内容从 y=0 起画，被固定顶栏盖住——真机表现为「返回」后面叠着半截页面标题、首条内容被裁掉。
     * 用 index 0 插入后：先建内容再调用的页面得到真正的顶部占位；先调 frameWithHeader 再追加内容的页面
     * （如 GclFilesPage）结果不变（占位仍在最前）。
     */
    protected fun frameWithHeader(title: String, backText: String?, col: LinearLayout): View {
        val wrap = FrameLayout(c)
        val sb = statusBarH()
        // 占位打 tag「gcl_hdr_spacer」：col 最前面已有同类占位（如联机页先 render 再调本函数）就只校准高度，不重复插入
        val exist = if (col.childCount > 0 && col.getChildAt(0).tag == "gcl_hdr_spacer") col.getChildAt(0) else null
        if (exist != null) {
            exist.layoutParams = LinearLayout.LayoutParams(1, sb + GclKit.dp(c, 54))
        } else {
            col.addView(View(c).apply { tag = "gcl_hdr_spacer" }, 0, LinearLayout.LayoutParams(1, sb + GclKit.dp(c, 54)))
        }
        wrap.addView(scrollPage(col), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val header = pushHeader(title, backText)
        // GV1.0.2 修复：顶栏原来从状态栏下沿开始，滚动内容在状态栏那一条透出半截字；
        // 现在顶栏黑底从屏幕顶端铺起，内部用 paddingTop 把返回键/标题留在状态栏下方。
        wrap.addView(header, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sb + GclKit.dp(c, 54)).apply {
            topMargin = 0
        })
        return wrap
    }

    /**
     * v17 推入页顶部栏：玻璃圆返回键 + 返回字样 + 居中标题。
     * GV1.0.1 修（第四批复验）：
     * 1) 顶部栏必须是不透明底：原来透明，页面往下滚时内容从标题/返回键下面透出来叠字
     *    （设置页出现「我的」「Java 运行时」残影、更多系统设置页「下载源」被顶掉）；
     * 2) 返回字样统一显示「返回」：原来传「我的 / 设置主页」等长文案，在窄屏上会顶到居中标题。
     */
    protected fun pushHeader(title: String, backText: String? = "返回"): View {
        val label = if (backText.isNullOrBlank()) null else "返回"
        val sbTop = statusBarH()
        val wrap = FrameLayout(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sbTop + GclKit.dp(c, 54))
            setBackgroundColor(GclTheme.bg(c))
            setPadding(0, sbTop, 0, 0)
        }
        val left = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                marginStart = GclKit.dp(c, 16)
            }
            isClickable = true
            setOnClickListener { GclRouter.pop() }
        }
        val back = ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_back)
            GclTheme.tintIcon(this, GclTheme.label(c))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        left.addView(back, LinearLayout.LayoutParams(GclKit.dp(c, 22), GclKit.dp(c, 22)))
        if (label != null) {
            left.addView(GclKit.text(c, label, 17f, GclTheme.label(c), 400).apply {
                setPadding(GclKit.dp(c, 6), 0, 0, 0)
            })
        }
        wrap.addView(left)
        wrap.addView(GclKit.text(c, title, 17f, GclTheme.label(c), 600).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                leftMargin = GclKit.dp(c, 92)
                rightMargin = GclKit.dp(c, 92)
            }
            isClickable = false
        })
        wrap.addView(View(c).apply {
            setBackgroundColor(GclTheme.separator(c))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, (c.resources.displayMetrics.density * 0.5f).toInt()), Gravity.BOTTOM)
        })
        return wrap
    }

    /** 推入页滚动容器：黑底、不显示滚动条、底部安全留白 */
    protected fun scrollPage(content: View, onScrolled: ((scrollY: Int, dy: Int) -> Unit)? = null): ScrollView {
        val last = intArrayOf(0, 0)
        val sv = ScrollView(c).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            setBackgroundColor(GclTheme.bg(c))
            clipToPadding = false
            addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            setOnScrollChangeListener { _, _, sy, _, _ ->
                val dy = sy - last[0]
                last[0] = sy
                onScrolled?.invoke(sy, dy)
            }
        }
        return sv
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                edgeEligible = ev.x <= 26 * d
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (edgeEligible) {
                    val dx = ev.x - downX
                    if (!dragging && dx > 8 * d) dragging = true
                    if (dragging) {
                        translationX = dx.coerceAtLeast(0f)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    val dx = translationX
                    if (ev.actionMasked == MotionEvent.ACTION_UP && dx > 80 * d && onWillPop()) {
                        GclRouter.pop()
                    } else {
                        animate().translationX(0f).setDuration(200).start()
                    }
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
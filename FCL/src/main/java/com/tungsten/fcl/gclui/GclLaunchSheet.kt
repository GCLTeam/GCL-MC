package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * v17 启动面板（#launch）：底部 8dp 内缩的玻璃圆角面板，
 * 头部（苦力怕图标 + 版本名 + 加载器/Java/内存）+ 进度条 + 五步清单 + 主按钮。
 * 五步为启动前展示的管线步骤（检查版本文件 → 校对资源与前置库 → 检查 Java 运行时 → 解压本地库 → 启动游戏进程），
 * 走完后按按钮才真正调用现有启动管线；未安装版本按钮为「安装此版本」，打开真实安装页。
 */
@SuppressLint("ViewConstructor")
class GclLaunchSheet(
    private val act: MainActivity,
    private val item: GclData.VersionItem,
    private val onClosed: () -> Unit
) : FrameLayout(act) {

    private val steps = listOf("检查版本文件", "校对资源与前置库", "检查 Java 运行时", "解压本地库", "启动游戏进程")
    private val stepRows = ArrayList<LinearLayout>()
    private val stepDots = ArrayList<FrameLayout>()
    private val stepLabels = ArrayList<TextView>()
    private var fill: View? = null
    private var trackW = 0
    private var btn: TextView? = null
    private var idx = 0
    private var done = false
    private var closed = false
    private val handler = Handler(Looper.getMainLooper())

    init {
        layoutParams = FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        ).apply {
            setMargins(dp(8), 0, dp(8), dp(8) + navBottom())
        }
        GclGlass.attach(this, 36f)
        clipToOutline = true
        build()
    }

    private fun dp(v: Int) = GclTheme.dp(act, v)
    private fun navBottom(): Int = runCatching {
        val id = act.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        if (id > 0) act.resources.getDimensionPixelSize(id) else 0
    }.getOrDefault(0)

    private fun build() {
        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(20))
        }
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // 抓手
        val grabWrap = FrameLayout(act)
        val grab = View(act).apply {
            background = GclTheme.rounded(0x59FFFFFF, dp(3).toFloat())
        }
        grabWrap.addView(grab, FrameLayout.LayoutParams(dp(38), dp(5), Gravity.CENTER))
        root.addView(grabWrap, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(8 + 12 + 5)).apply {
            topMargin = dp(8)
        })

        // 头部
        val head = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(GclKit.creeper(act, 52))
        val ht = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, 0, 0)
        }
        ht.addView(GclKit.text(act, item.displayTitle(), 20f, GclTheme.label(act), 700))
        ht.addView(GclKit.text(act, item.meta, 13f, GclTheme.secondary(act)).apply {
            setPadding(0, dp(2), 0, 0)
        })
        head.addView(ht)
        root.addView(head, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // 进度条
        val bar = FrameLayout(act).apply {
            background = GclTheme.rounded(0x52787880, dp(3).toFloat())
            clipToOutline = true
        }
        val f = View(act).apply { background = GclTheme.rounded(GclTheme.PRIMARY, dp(3).toFloat()) }
        bar.addView(f, FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT))
        fill = f
        bar.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ -> trackW = r - l }
        root.addView(bar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(6)).apply {
            topMargin = dp(16)
        })

        // 五步清单
        steps.forEachIndexed { i, label ->
            val row = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
            }
            val dot = FrameLayout(act).apply {
                background = GclTheme.roundedStroke(0x00000000, 0x3DEBEBF5, dp(2), dp(9).toFloat())
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(18), dp(18)))
            val tv = GclKit.text(act, label, 15f, GclTheme.tertiary(act))
            row.addView(tv, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(10)
            })
            stepRows.add(row); stepDots.add(dot); stepLabels.add(tv)
            root.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = if (i == 0) dp(12) else 0
            })
        }

        // 主按钮
        val b = TextView(act).apply {
            gravity = Gravity.CENTER
            text = "取消"
            textSize = 17f
            typeface = GclTheme.typeface(600)
            setTextColor(Color.WHITE)
            includeFontPadding = false
            background = GclTheme.rounded(0x3D767680, dp(16).toFloat())
            isClickable = true
            setOnClickListener { onBtn() }
        }
        btn = b
        root.addView(b, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(50)).apply {
            topMargin = dp(10)
        })
    }

    private fun setProgress(p: Float) {
        val w = trackW
        val f = fill ?: return
        val target = (w * p.coerceIn(0f, 1f)).toInt()
        if (w <= 0) return
        f.animate().cancel()
        f.layoutParams = (f.layoutParams as FrameLayout.LayoutParams).apply { width = target }
        f.requestLayout()
    }

    private fun paintStep(i: Int, state: Int) { // 0 待办 1 进行中 2 完成
        val dot = stepDots[i]
        val label = stepLabels[i]
        when (state) {
            1 -> {
                label.setTextColor(Color.WHITE)
                dot.background = GclTheme.roundedStroke(0x00000000, GclTheme.PRIMARY, dp(2), dp(9).toFloat())
                dot.removeAllViews()
                val inner = View(act).apply { background = GclTheme.rounded(GclTheme.PRIMARY, dp(4).toFloat()) }
                dot.addView(inner, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER))
            }
            2 -> {
                label.setTextColor(GclTheme.secondary(act))
                dot.background = GclTheme.rounded(GclTheme.PRIMARY, dp(9).toFloat())
                dot.removeAllViews()
                val ic = ImageView(act).apply {
                    setImageResource(R.drawable.ic_gcl_check)
                    GclTheme.tintIcon(this, Color.WHITE)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                dot.addView(ic, FrameLayout.LayoutParams(dp(11), dp(11), Gravity.CENTER))
            }
            else -> {
                label.setTextColor(GclTheme.tertiary(act))
                dot.removeAllViews()
                dot.background = GclTheme.roundedStroke(0x00000000, 0x3DEBEBF5, dp(2), dp(9).toFloat())
            }
        }
    }

    private fun onBtn() {
        if (done) {
            val id = item.id
            if (item.installed) {
                GclRouter.toast("已启动 ${item.displayTitle()}")
                close()
                act.launchVersionById(id)
            } else {
                GclRouter.toast("正在打开 ${item.displayTitle()} 安装页")
                close()
                act.installVersionById(id)
            }
        } else {
            GclRouter.toast("已取消启动")
            close()
        }
    }

    fun open() {
        translationY = dp(520).toFloat()
        alpha = 0f
        post {
            animate().translationY(0f).alpha(1f).setDuration(500)
                .setInterpolator(PathInterpolator(0.22f, 1f, 0.36f, 1f)).start()
        }
        handler.postDelayed({ step() }, 260)
    }

    private fun step() {
        if (closed) return
        if (idx > 0) paintStep(idx - 1, 2)
        if (idx >= steps.size) {
            done = true
            setProgress(1f)
            val b = btn ?: return
            b.text = if (item.installed) "进入游戏" else "安装此版本"
            b.setTextColor(Color.BLACK)
            b.background = GclTheme.rounded(Color.WHITE, dp(16).toFloat())
            return
        }
        paintStep(idx, 1)
        setProgress((idx + 1f) / steps.size)
        idx++
        handler.postDelayed({ step() }, 560)
    }

    fun close(then: (() -> Unit)? = null) {
        if (closed) { then?.invoke(); return }
        closed = true
        handler.removeCallbacksAndMessages(null)
        animate().translationY(height.coerceAtLeast(dp(300)).toFloat()).alpha(0f).setDuration(300)
            .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f))
            .withEndAction { then?.invoke() ?: onClosed() }.start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // 吞掉面板内点击，避免穿透到遮罩关闭面板
        return super.dispatchTouchEvent(ev)
    }
}
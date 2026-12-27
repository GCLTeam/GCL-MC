package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.activity.MainActivity

/**
 * v17 启动面板（#launch）：底部 8dp 内缩的玻璃圆角面板，
 * 头部（苦力怕图标 + 版本名 + 加载器/Java/内存）+ 说明 + 主按钮。
 *
 * GV1.0.1 修（第四批复验发现的假打勾缺陷）：
 * 原来面板里画了五步清单（检查版本文件 → 校对资源 → 检查 Java → 解压本地库 → 启动游戏进程），
 * 还没点按钮就自动逐条打勾、把「启动游戏进程」也钩上，未安装的版本同样全勾——纯装饰假进度。
 * 现在只如实说明「点按钮后由启动器真实检查并显示进度」，不再预演假打勾。
 */
@SuppressLint("ViewConstructor")
class GclLaunchSheet(
    private val act: MainActivity,
    private val item: GclData.VersionItem,
    private val onClosed: () -> Unit
) : FrameLayout(act) {

    private var btn: TextView? = null
    private var closed = false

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

        // 如实说明（不再预演五步假打勾）
        val note = if (item.installed)
            "点「进入游戏」后，启动器会真实检查版本文件、资源与 Java 运行时，并在任务列表里逐步打勾；本机 GPU 不支持 Vulkan 时会自动改用 OpenGL + MobileGlues 启动。"
        else
            "该版本尚未安装。点「安装此版本」进入安装页选择安装器（可不选＝原版），装完自动回到版本页。"
        root.addView(GclKit.text(act, note, 13.5f, GclTheme.secondary(act), 400, 4).apply {
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(16), 0, 0)
        })

        // 主按钮
        val b = TextView(act).apply {
            gravity = Gravity.CENTER
            text = if (item.installed) "进入游戏" else "安装此版本"
            textSize = 17f
            typeface = GclTheme.typeface(700)
            setTextColor(if (item.installed) Color.BLACK else GclTheme.ON_PRIMARY)
            includeFontPadding = false
            background = GclTheme.rounded(if (item.installed) Color.WHITE else GclTheme.PRIMARY, dp(16).toFloat())
            isClickable = true
            setOnClickListener { onBtn() }
        }
        btn = b
        root.addView(b, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(18)
        })
    }

    private fun onBtn() {
        val id = item.id
        if (item.installed) {
            close()
            act.launchVersionById(id)
        } else {
            close()
            act.installVersionById(id)
        }
    }

    fun open() {
        translationY = dp(420).toFloat()
        alpha = 0f
        post {
            animate().translationY(0f).alpha(1f).setDuration(360)
                .setInterpolator(PathInterpolator(0.22f, 1f, 0.36f, 1f)).start()
        }
    }

    fun close(then: (() -> Unit)? = null) {
        if (closed) { then?.invoke(); return }
        closed = true
        animate().translationY(height.coerceAtLeast(dp(300)).toFloat()).alpha(0f).setDuration(260)
            .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f))
            .withEndAction { then?.invoke() ?: onClosed() }.start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // 吞掉面板内点击，避免穿透到遮罩关闭面板
        return super.dispatchTouchEvent(ev)
    }
}

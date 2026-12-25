package com.tungsten.fcl.gclui

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * 键位布局推入页（v17 #keysPage）：横屏默认布局玻璃按键预览（按父容器实测宽高定位，
 * 横竖屏切换不重叠）＋ 真实入口「控制器与按键设置」（打开 FCL 控制器页调整按钮）。
 */
class GclKeysPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(GclKit.text(c, "默认布局 · 横屏预览", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(6), dp(20), dp(7))
        })
        val keypad = FrameLayout(c).apply {
            clipToOutline = true
            background = GclTheme.roundedStroke(Color.BLACK, 0x1AFFFFFF, dp(1), dp(22).toFloat())
        }
        keypad.addView(ImageView(c).apply {
            setImageResource(R.drawable.gcl_art_cover)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.78f
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // 按键表：左/上 或 右/上，宽高（dp）与 v17 概念稿一致
        data class Key(val label: String, val left: Int, val right: Int, val top: Int, val w: Int, val h: Int, val round: Boolean = false)
        val keys = listOf(
            Key("ESC", 10, -1, 10, 54, 38),
            Key("F3", 70, -1, 10, 44, 38),
            Key("BackSp", -1, 76, 10, 56, 38),
            Key("Enter", -1, 10, 10, 60, 38),
            Key("W", 54, -1, 106, 44, 40),
            Key("A", 10, -1, 150, 44, 40),
            Key("S", 54, -1, 150, 44, 40),
            Key("D", 98, -1, 150, 44, 40),
            Key("鼠标", 160, -1, 118, 52, 52, true),
            Key("↑", -1, 54, 106, 44, 40),
            Key("←", -1, 98, 150, 44, 40),
            Key("↓", -1, 54, 150, 44, 40),
            Key("→", -1, 10, 150, 44, 40)
        )
        keys.forEach { k ->
            val btn = GclKit.glassFrame(c, if (k.round) 26 else 12)
            btn.addView(GclKit.text(c, k.label, 11.5f, 0xF0FFFFFF.toInt(), 700).apply {
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val lp = FrameLayout.LayoutParams(dp(k.w), dp(k.h)).apply {
                topMargin = dp(k.top)
                if (k.left >= 0) leftMargin = dp(k.left) else rightMargin = dp(k.right)
            }
            keypad.addView(btn, lp)
        }
        col.addView(keypad, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214)).apply {
            setMargins(dp(16), 0, dp(16), 0)
        })
        col.addView(GclKit.footnote(c, "按键按容器实测宽高计算位置，横竖屏切换后自动重排、不重叠。", 9))

        col.addView(GclKit.text(c, "控制", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(22), dp(20), dp(7))
        })
        val g = GclKit.group(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), 0, dp(16), 0)
            }
        }
        g.addView(GclKit.row(c, "控制器与按键设置", "调整按钮位置、大小与透明度", R.drawable.ic_gcl_keys, GclTheme.iconBg(), Color.WHITE) {
            GclRouter.clearPush()
            activity.openController()
        })
        col.addView(g)
        col.addView(GclKit.footnote(c, "键位设置会随屏幕尺寸与横竖屏方向自动校正；此处显示的是默认布局预览。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("键位布局", "我的", col)
    }
}
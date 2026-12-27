package com.tungsten.fcl.gclui

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Controllers
import com.tungsten.fcl.setting.Profiles

/**
 * 键位布局推入页（v17 #keysPage）：横屏默认布局玻璃按键预览＋原生深色控制器布局切换。
 * GV1.0.1 旧页清零：不再跳旧 FCL ControllerUI（白底 Material 页），改为页内列出已加载的控制器布局，
 * 点选即写入当前版本的 VersionSetting.controller（立即持久化）。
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

        // 控制器布局切换（原生页内完成，不再进旧 ControllerUI）
        col.addView(GclKit.text(c, "控制器布局", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(22), dp(20), dp(7))
        })
        val vs = runCatching { Profiles.getSelectedProfile().getVersionSetting(Profiles.getSelectedVersion()) }.getOrNull()
        val currentId = vs?.controller ?: Controllers.DEFAULT_CONTROLLER?.id
        val list = runCatching { Controllers.getControllers()?.toList() }.getOrNull().orEmpty()
        val g = GclKit.group(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), 0, dp(16), 0)
            }
        }
        if (list.isEmpty()) {
            g.addView(GclKit.text(c, "尚未加载到控制器布局（首次启动会自动释放默认布局）", 15f, GclTheme.secondary(c), 400, 2).apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
            })
        } else {
            list.forEachIndexed { i, ctrl ->
                if (i > 0) g.addView(GclKit.divider(c, 56))
                val active = ctrl.id == currentId
                val sub = buildString {
                    val d = runCatching { ctrl.description }.getOrNull().orEmpty()
                    if (d.isNotBlank()) append(d) else append("按键布局")
                    val a = runCatching { ctrl.author }.getOrNull().orEmpty()
                    if (a.isNotBlank()) append(" · ").append(a)
                }
                val row = GclKit.row(c, ctrl.name ?: "未命名布局", sub, chevron = false, minHeightDp = 56) {
                    if (vs == null) {
                        GclRouter.toast("尚未选中版本，无法切换布局")
                        return@row
                    }
                    vs.controller = ctrl.id
                    GclRouter.toast("已切换为「${ctrl.name}」")
                    GclRouter.clearPush()
                    GclRouter.push(GclKeysPage(activity))
                }
                if (active) {
                    row.addView(GclKit.icon(c, R.drawable.ic_gcl_check, 18, GclTheme.PRIMARY).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(2) }
                    })
                }
                g.addView(row)
            }
        }
        col.addView(g)
        col.addView(GclKit.footnote(c, "点选布局即写入当前选中版本，下次启动生效。自定义布局的逐键拖拽编辑暂未内置，可在后续版本补充。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("键位布局", "返回", col)
    }
}

package com.tungsten.fcl.gclui

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.control.data.ControlViewGroup
import com.tungsten.fcl.setting.Controller
import com.tungsten.fcl.setting.Controllers
import com.tungsten.fcl.setting.Profiles

/**
 * 键位布局推入页（v17 #keysPage）。
 * GV1.0.1 旧页清零：不再跳旧 FCL ControllerUI（白底 Material 页）。
 * GV1.0.1 第六批：内置真实拖拽编辑器（[GclKeyEditorView]）——按当前控制器布局的按键数据画在画布上，
 * 拖动改位置、拖右下角圆点改大小、松手自动保存（controller.saveToDisk()）；
 * 下方仍为控制器布局切换列表，点选即写入当前选中版本的 VersionSetting.controller（立即持久化）。
 */
class GclKeysPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private var groupIndex = 0

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val vs = runCatching { Profiles.getSelectedProfile().getVersionSetting(Profiles.getSelectedVersion()) }.getOrNull()
        val currentId = vs?.controller ?: Controllers.DEFAULT_CONTROLLER?.id
        val list = runCatching { Controllers.getControllers()?.toList() }.getOrNull().orEmpty()
        val controller = list.firstOrNull { it.id == currentId } ?: list.firstOrNull()

        // ── 键位编辑区（真实控制器布局，可拖可缩放） ──
        if (controller == null) {
            col.addView(GclKit.text(c, "键位编辑", 13f, GclTheme.secondary(c)).apply {
                setPadding(dp(32), dp(6), dp(20), dp(7))
            })
            col.addView(GclKit.footnote(c, "尚未加载到控制器布局（首次启动会自动释放默认布局）。", 8))
        } else {
            col.addView(GclKit.text(c, "键位编辑 · ${controller.name?.takeIf { it.isNotBlank() } ?: "未命名布局"}", 13f, GclTheme.secondary(c)).apply {
                setPadding(dp(32), dp(6), dp(20), dp(4))
            })
            col.addView(GclKit.footnote(c, "按住按键拖动改位置，拖右下角圆点改大小；松手自动保存到当前布局。", 2))

            // 一个布局有多个按键组时给出分组切换
            val chipsHost: LinearLayout? = if (controller.viewGroups().size > 1) {
                val chipsRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                val hsv = HorizontalScrollView(c).apply {
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    addView(chipsRow)
                }
                col.addView(hsv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(6), dp(16), 0)
                })
                chipsRow
            } else null

            val editorHost = FrameLayout(c)
            col.addView(editorHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(6), dp(16), 0)
            })
            bindGroup(controller, 0, editorHost, chipsHost)
        }

        // ── 控制器布局切换（原生页内完成，不再进旧 ControllerUI） ──
        col.addView(GclKit.text(c, "控制器布局", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(22), dp(20), dp(7))
        })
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
                val active = ctrl.id == (controller?.id ?: currentId)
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
        col.addView(GclKit.footnote(c, "点选布局即写入当前选中版本，下次启动生效；上方拖拽编辑的改动已即时保存到布局文件。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("键位布局", "返回", col)
    }

    /** 绑定并显示指定按键组：未加载过按键数据时经 Controllers.loadViewGroup 异步补全 */
    private fun bindGroup(controller: Controller, index: Int, host: FrameLayout, chipsHost: LinearLayout?) {
        val groups = controller.viewGroups()
        host.removeAllViews()
        if (groups.isEmpty()) {
            host.addView(GclKit.footnote(c, "该控制器布局还没有任何按键组。", 8))
            return
        }
        val i = index.coerceIn(0, groups.size - 1)
        groupIndex = i
        val group = groups[i]
        renderChips(controller, chipsHost, host)
        if (group.isDataLoaded) {
            showEditor(controller, group, host)
        } else {
            host.addView(GclKit.text(c, "正在加载布局…", 14f, GclTheme.secondary(c)).apply {
                setPadding(dp(4), dp(16), dp(4), dp(16))
            })
            Controllers.loadViewGroup(controller, group, object : Controllers.ViewGroupLoadCallback {
                override fun onLoaded(viewGroup: ControlViewGroup) {
                    if (groupIndex == i) showEditor(controller, viewGroup, host)
                }

                override fun onFailed(e: Throwable) {
                    if (groupIndex == i) {
                        host.removeAllViews()
                        host.addView(GclKit.footnote(c, "布局加载失败：${e.message ?: "未知错误"}", 8))
                    }
                }
            })
        }
    }

    private fun renderChips(controller: Controller, chipsHost: LinearLayout?, host: FrameLayout) {
        chipsHost ?: return
        chipsHost.removeAllViews()
        controller.viewGroups().forEachIndexed { idx, grp ->
            val on = idx == groupIndex
            val chip = GclKit.text(c, grp.name?.takeIf { it.isNotBlank() } ?: "按键组 ${idx + 1}", 13f,
                if (on) GclTheme.PRIMARY else GclTheme.secondary(c), if (on) 600 else 400).apply {
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = if (on) {
                    GclTheme.roundedStroke(0x223DDC97, GclTheme.PRIMARY, dp(1), dp(1000).toFloat())
                } else {
                    GclTheme.rounded(GclTheme.cardHi(c), dp(1000).toFloat())
                }
                isClickable = true
                setOnClickListener { bindGroup(controller, idx, host, chipsHost) }
            }
            chipsHost.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                rightMargin = dp(8)
            })
        }
    }

    private fun showEditor(controller: Controller, group: ControlViewGroup, host: FrameLayout) {
        host.removeAllViews()
        val editor = GclKeyEditorView(c, group, onChanged = {
            runCatching { controller.saveToDisk() }
            GclRouter.toast("已保存到「${controller.name?.takeIf { it.isNotBlank() } ?: "当前布局"}」")
        })
        if (!editor.hasItems()) {
            host.addView(GclKit.footnote(c, "这个按键组里还没有按键。", 8))
            return
        }
        host.addView(editor, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}

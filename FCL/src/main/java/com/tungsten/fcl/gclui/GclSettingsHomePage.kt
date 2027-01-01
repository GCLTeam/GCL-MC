package com.tungsten.fcl.gclui

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * 设置主页（推入页，原生 v17 风格）：替代旧 GclSettingsUI。
 * 分组：主页（卡片直开游戏 / 永远最新版本存档）、悬浮球、文件夹与工具、系统（更多系统设置 / 导出 / 导入配置）。
 */
class GclSettingsHomePage(activity: MainActivity) : GclPushPage(activity) {

    private fun group(vararg rows: View): LinearLayout = GclKit.group(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(GclKit.dp(c, 16), 0, GclKit.dp(c, 16), 0)
        }
        rows.forEachIndexed { i, v ->
            if (i > 0) addView(GclKit.divider(c, 16))
            addView(v)
        }
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

        col.addView(GclKit.sectionLabel(c, "主页", 10))
        val targetSub = GclV17.latestInstance(c)?.let { id ->
            val mc = GclV17.latestReleaseFromCache(c)
            "当前目标：$id" + if (mc != null) " · 最新正式版 $mc" else ""
        } ?: "未选定（选一个实例，新版正式版发布时提示迁移）"
        col.addView(group(
            GclKit.switchRow(c, "卡片直开游戏", GclV17.homeCardLaunch(c), { on ->
                GclV17.setHomeCardLaunch(c, on)
            }, sub = "点主页顶部卡片直接启动并加载最近存档"),
            GclKit.row(c, "永远最新版本存档", targetSub, iconRes = R.drawable.ic_gcl_download, iconBg = GclTheme.iconBg()) { pickLatestInstance() }
        ))

        col.addView(GclKit.sectionLabel(c, "悬浮球"))
        val modeTitle = when (GclV17.ballMode(c)) {
            GclV17.BallMode.ON -> "已开启"
            GclV17.BallMode.OFF -> "已关闭"
            GclV17.BallMode.ASK -> "首次启动时询问"
        }
        col.addView(group(
            GclKit.row(c, "悬浮球", "当前：$modeTitle · 存档状态、区块小地图、启动状态、内存",
                iconRes = R.drawable.ic_gcl_cube, iconBg = GclTheme.teal()) { pickBallMode() }
        ))

        col.addView(GclKit.sectionLabel(c, "文件夹与工具"))
        col.addView(group(
            GclKit.row(c, "文件夹管理", "可改 / 有风险 / 勿动，备注与改名",
                iconRes = R.drawable.ic_gcl_versions, iconBg = GclTheme.orange()) { GclRouter.openFolders() },
            GclKit.row(c, "外观与贴图", "皮肤、图腾、披风、鞘翅、潜影盒",
                iconRes = R.drawable.ic_gcl_cube, iconBg = GclTheme.iconBg()) { GclRouter.openLook() },
            GclKit.row(c, "版本与模组", "版本别名、加载器识别、模组生成",
                iconRes = R.drawable.ic_gcl_versions, iconBg = GclTheme.iconBg()) { GclRouter.openExtras() },
            GclKit.row(c, "全版本列表", "《我的世界》全量版本，搜索与安装",
                iconRes = R.drawable.ic_gcl_download, iconBg = GclTheme.iconBg()) { GclRouter.openVanilla() }
        ))

        col.addView(GclKit.sectionLabel(c, "系统"))
        col.addView(group(
            GclKit.row(c, "插件管理", "渲染器 / 驱动插件的启用开关与在线获取",
                iconRes = R.drawable.ic_gcl_cube, iconBg = GclTheme.iconBg()) {
                runCatching { GclRouter.push(GclPluginsPage(activity)) }
            },
            GclKit.row(c, "更多系统设置", "下载源、并发连接、检查更新",
                iconRes = R.drawable.ic_gcl_gear, iconBg = GclTheme.secondary(c)) {
                GclRouter.openMoreSettings()
            },
            GclKit.row(c, "导出配置", "把 GCL 配置与别名、文件夹备注打包到 gcl/backup",
                iconRes = R.drawable.ic_gcl_download, iconBg = GclTheme.iconBg()) {
                val f = runCatching { GclV16.exportConfig(c) }.getOrNull()
                Toast.makeText(c, if (f != null) "已导出：${f.name}" else "导出失败", Toast.LENGTH_LONG).show()
            },
            GclKit.row(c, "导入配置", "从最近一份备份恢复 GCL 配置",
                iconRes = R.drawable.ic_gcl_versions, iconBg = GclTheme.teal()) {
                Toast.makeText(c, GclV16.importConfig(c), Toast.LENGTH_LONG).show()
            }
        ))
        col.addView(View(c), LinearLayout.LayoutParams(1, GclKit.dp(c, 40)))
        return frameWithHeader("设置主页", "返回", col)
    }

    private fun pickLatestInstance() {
        val ids = GclV17.instances(c).map { it.id }
        val items = ArrayList<String>()
        items.add("不选定（关闭提醒）")
        items.addAll(ids)
        val cur = GclV17.latestInstance(c)
        GclDialog.list(c, "永远最新版本存档 · 选择实例", items, if (cur == null) 0 else ids.indexOf(cur) + 1) { which ->
            if (which == 0) {
                GclV17.setLatestInstance(c, null)
                Toast.makeText(c, "已关闭「永远最新版本存档」", Toast.LENGTH_SHORT).show()
            } else {
                val id = ids[which - 1]
                GclV17.setLatestInstance(c, id)
                Toast.makeText(c, "已选定：$id", Toast.LENGTH_SHORT).show()
            }
            GclRouter.clearPush()
            GclRouter.push(GclSettingsHomePage(activity))
        }
    }

    private fun pickBallMode() {
        val modes = arrayOf(
            GclV17.BallMode.ASK to "首次启动时询问",
            GclV17.BallMode.ON to "开启悬浮球",
            GclV17.BallMode.OFF to "关闭悬浮球"
        )
        val cur = modes.indexOfFirst { it.first == GclV17.ballMode(c) }
        GclDialog.list(c, "悬浮球", modes.map { it.second }, cur) { which ->
            val m = modes[which].first
            GclV17.setBallMode(c, m)
            if (m == GclV17.BallMode.ON) GclFloatingBall.show(c) else GclFloatingBall.hide(c)
            GclRouter.clearPush()
            GclRouter.push(GclSettingsHomePage(activity))
        }
    }
}
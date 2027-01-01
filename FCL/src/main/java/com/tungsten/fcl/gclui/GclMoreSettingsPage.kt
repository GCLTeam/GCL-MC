package com.tungsten.fcl.gclui

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.tungsten.fclcore.task.FetchTask
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.ConfigHolder
import com.tungsten.fcl.setting.DownloadSource

/**
 * GV1.0.1「更多系统设置」推入页（缺陷 U-05）：替代旧 FCL 设置壳（SettingUI 四个横排 tab）里
 * 真正还在用的启动器级设置 —— 下载源、并发连接、检查更新。全部深色原生行，不再切去旧壳。
 */
class GclMoreSettingsPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun group(): LinearLayout = GclKit.group(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), 0)
        }
    }

    private fun srcLabel(v: String?): String = when {
        v == null -> "自动"
        v.contains("MIRROR", true) -> "BMCLAPI 镜像"
        v.contains("OFFICIAL", true) -> "官方源"
        else -> "自动"
    }

    private fun rebuild() {
        GclRouter.clearPush()
        GclRouter.push(GclMoreSettingsPage(activity))
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val cfg = runCatching { ConfigHolder.config() }.getOrNull()

        col.addView(GclKit.sectionLabel(c, "下载", 10))
        val g1 = group()
        val sources = listOf(DownloadSource.DEFAULT.name, DownloadSource.OFFICIAL.name, DownloadSource.MIRROR.name)
        g1.addView(GclKit.row(c, "文件下载源", "版本文件与资源从哪个源下载", value = srcLabel(cfg?.fileDownloadSource)) {
            GclDialog.list(c, "文件下载源", listOf("自动", "官方源", "BMCLAPI 镜像"), sources.indexOf(cfg?.fileDownloadSource)) { which ->
                runCatching { cfg?.fileDownloadSource = sources[which] }
                GclRouter.toast("已切换下载源：${srcLabel(sources[which])}")
                rebuild()
            }
        })
        g1.addView(GclKit.divider(c, 16))
        val auto = runCatching { cfg?.autoDownloadThreads ?: true }.getOrDefault(true)
        g1.addView(GclKit.switchRow(c, "自动调整并发连接", auto, { on ->
            runCatching {
                cfg?.autoDownloadThreads = on
                if (on) cfg?.downloadThreads = FetchTask.DEFAULT_CONCURRENCY
            }
            rebuild()
        }, sub = "按网络情况自动决定同时下载几个文件"))
        g1.addView(GclKit.divider(c, 16))
        val threads = runCatching { cfg?.downloadThreads ?: 0 }.getOrDefault(0)
        g1.addView(GclKit.row(c, "最大并发连接", "同时下载的文件数（1–64）", value = if (auto) "自动" else threads.toString()) {
            GclDialog.input(c, "最大并发连接", "1–64", threads.toString(), numeric = true) { v ->
                val n = v.toIntOrNull()
                if (n == null || n !in 1..64) {
                    GclRouter.toast("请输入 1–64 之间的数字")
                } else {
                    runCatching { cfg?.downloadThreads = n }
                    GclRouter.toast("最大并发连接：$n")
                    rebuild()
                }
            }
        })
        col.addView(g1)

        col.addView(GclKit.sectionLabel(c, "关于与更新", 16))
        val g2 = group()
        g2.addView(GclKit.row(c, "检查更新", "从 GitHub Releases 检查 GCL 新版本", iconRes = R.drawable.ic_gcl_download, iconBg = GclTheme.iconBg()) {
            runCatching { GclV16.checkUpdateUi(c, false) }
        })
        g2.addView(GclKit.divider(c, 16))
        g2.addView(GclKit.row(c, "开源许可与致谢", "GPL-3.0 许可、致谢与法律文档", iconRes = R.drawable.ic_gcl_shield, iconBg = GclTheme.iconBg()) {
            GclRouter.openAbout()
        })
        col.addView(g2)

        col.addView(GclKit.footnote(c, "主题与语言跟随系统；版本级设置（隔离、内存、JVM 参数、渲染器）在「设置」或版本详情页调整。", 10))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("更多系统设置", "返回", col)
    }
}
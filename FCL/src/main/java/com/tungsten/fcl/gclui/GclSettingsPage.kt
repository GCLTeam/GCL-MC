package com.tungsten.fcl.gclui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.RuntimeActivity
import android.app.AlertDialog
import com.mio.data.Renderer
import com.mio.manager.RendererManager
import com.tungsten.fcl.setting.ConfigHolder
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.setting.VersionSetting

/**
 * 设置推入页（v17 #settingsPage）：下载 / 运行 / Java 三组真实设置，
 * 外加「更多工具」保留 GCL 1.6/1.7 的全部功能入口（文件夹管理、外观与贴图、版本与模组、全版本列表、悬浮球与主页、原生设置页）。
 */
class GclSettingsPage(activity: MainActivity, private val backText: String) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun gf(text: String, topDp: Int = 22): android.widget.TextView =
        GclKit.text(c, text, 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(topDp), dp(20), dp(7))
        }

    private fun group(): LinearLayout = GclKit.group(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), 0)
        }
    }

    private fun leaveTo(action: () -> Unit) {
        GclRouter.clearPush()
        action()
    }

    /** 渲染器单选：写入当前选中版本的 VersionSetting.renderer（立即持久化） */
    private fun pickRenderer(vs: VersionSetting?) {
        if (vs == null) {
            GclRouter.toast("尚未选中版本，无法切换渲染器")
            return
        }
        val list = runCatching { RendererManager.rendererList.toList() }.getOrDefault(emptyList())
        if (list.isEmpty()) {
            GclRouter.toast("渲染器列表为空")
            return
        }
        val labels = list.map { r ->
            val src = if (r.source.isNullOrBlank()) "" else " · ${r.source}"
            r.des + src + if (r.id == vs.renderer) "（当前）" else "" 
        }.toTypedArray()
        val current = list.indexOfFirst { it.id == vs.renderer }
        GclDialog.list(c, "选择渲染器", labels.toList(), current) { which ->
            val r = list[which]
            vs.renderer = r.id
            GclRouter.toast("已切换渲染器：${r.des}")
        }
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val cfg = runCatching { ConfigHolder.config() }.getOrNull()
        val profile = runCatching { Profiles.getSelectedProfile() }.getOrNull()
        val selectedId = runCatching { Profiles.getSelectedVersion() }.getOrNull()
        val vs = runCatching { profile?.getVersionSetting(selectedId) }.getOrNull()

        // ---------------- 下载 ----------------
        col.addView(gf("下载", 6))
        val g1 = group()
        val sourceName = runCatching {
            when {
                cfg == null -> "—"
                cfg.fileDownloadSource.contains("MIRROR", true) -> "BMCLAPI 镜像"
                cfg.fileDownloadSource.contains("OFFICIAL", true) -> "官方源"
                else -> "自动"
            }
        }.getOrDefault("—")
        g1.addView(GclKit.row(c, "下载源", null, value = sourceName, minHeightDp = 50) {
            val srcs = listOf("DEFAULT", "OFFICIAL", "MIRROR")
            val labels = listOf("自动", "官方源", "BMCLAPI 镜像")
            val cur = srcs.indexOfFirst { it == runCatching { cfg?.fileDownloadSource }.getOrNull() }
            GclDialog.list(c, "文件下载源", labels, cur) { which ->
                runCatching { cfg?.fileDownloadSource = srcs[which] }
                GclRouter.toast("已切换下载源：${labels[which]}")
                GclRouter.clearPush(); GclRouter.push(GclSettingsPage(activity, backText))
            }
        })
        g1.addView(GclKit.divider(c, 16))
        val autoThreads = runCatching { cfg?.autoDownloadThreads ?: true }.getOrDefault(true)
        val threads = runCatching { cfg?.downloadThreads ?: 0 }.getOrDefault(0)
        g1.addView(GclKit.row(c, "最大并发连接", null, value = if (autoThreads) "自动" else threads.toString(), minHeightDp = 50) {
            GclDialog.input(c, "最大并发连接", "1–64", threads.toString(), numeric = true) { v ->
                val n = v.toIntOrNull()
                if (n == null || n !in 1..64) GclRouter.toast("请输入 1–64 之间的数字")
                else {
                    runCatching { cfg?.downloadThreads = n; cfg?.autoDownloadThreads = false }
                    GclRouter.toast("最大并发连接：$n")
                    GclRouter.clearPush(); GclRouter.push(GclSettingsPage(activity, backText))
                }
            }
        })
        g1.addView(GclKit.divider(c, 16))
        g1.addView(GclKit.switchRow(c, "自动调整并发连接", autoThreads, { on ->
            runCatching { cfg?.autoDownloadThreads = on }
            GclRouter.toast(if (on) "已改为自动调整并发连接" else "已改为手动并发连接")
        }))
        col.addView(g1)

        // ---------------- 运行 ----------------
        col.addView(gf("运行"))
        val g2 = group()
        val isolate = vs?.isIsolateGameDir ?: true
        var mem = vs?.maxMemory ?: 0
        g2.addView(GclKit.switchRow(c, "版本隔离", isolate, { on ->
            runCatching { vs?.isIsolateGameDir = on }
            GclRouter.toast(if (on) "已开启版本隔离" else "已关闭版本隔离")
        }, iconRes = 0))
        g2.addView(GclKit.divider(c, 16))
        g2.addView(GclKit.switchRow(c, "启动前自动备份世界", com.tungsten.fcl.util.WorldBackup.isEnabled(c), { on ->
            com.tungsten.fcl.util.WorldBackup.setEnabled(c, on)
            GclRouter.toast(if (on) "已开启启动前备份世界（保留最近 3 份）" else "已关闭启动前备份世界")
        }, sub = "存档打包到 backups/worlds，保留最近 3 份"))
        g2.addView(GclKit.divider(c, 16))
        g2.addView(GclKit.switchRow(c, "自动分配内存", vs?.isAutoMemory ?: true, { on ->
            runCatching { vs?.isAutoMemory = on }
            GclRouter.toast(if (on) "已开启自动分配内存" else "已改为手动内存")
        }))
        g2.addView(GclKit.divider(c, 16))
        g2.addView(GclKit.row(c, "内存分配", "当前选中版本的最大内存（MB，0 为自动）", value = if (mem > 0) "$mem MB" else "自动", minHeightDp = 50) {
            if (vs == null) { GclRouter.toast("尚未选中版本，无法设置内存"); return@row }
            GclDialog.input(c, "内存分配（MB）", "例如 2048；0 为自动", mem.toString(), numeric = true) { v ->
                val n = v.toIntOrNull()
                if (n == null || n < 0) GclRouter.toast("请输入非负整数")
                else {
                    runCatching { vs.maxMemory = n; if (n > 0) vs.isAutoMemory = false }
                    GclRouter.toast(if (n > 0) "已设置内存：$n MB" else "已改为自动分配内存")
                    GclRouter.clearPush(); GclRouter.push(GclSettingsPage(activity, backText))
                }
            }
        })
        // D-14 修复：新设置页原来没有图形后端/渲染器入口，Vulkan 警告让用户「切 OpenGL/MobileGlues」却无处可切
        g2.addView(GclKit.divider(c, 16))
        val curRenderer = runCatching {
            RendererManager.getRenderer(vs?.renderer ?: Renderer.ID_NGGL4ES).des
        }.getOrDefault("Krypton Wrapper")
        g2.addView(GclKit.row(c, "渲染器", "Vulkan 不可用或启动报错时，换 OpenGL 系渲染器", value = curRenderer, minHeightDp = 50) {
            pickRenderer(vs)
        })
        col.addView(g2)

        // ---------------- Java ----------------
        col.addView(gf("Java"))
        val g3 = group()
        val javaVal = vs?.java?.let { if (it == "Auto" || it.isBlank()) "自动" else it } ?: "自动"
        g3.addView(GclKit.row(c, "Java 运行时", null, value = javaVal, minHeightDp = 50) {
            leaveTo { activity.startActivity(Intent(activity, RuntimeActivity::class.java)) }
        })
        g3.addView(GclKit.divider(c, 16))
        val args = vs?.javaArgs?.takeIf { it.isNotBlank() } ?: "默认"
        g3.addView(GclKit.row(c, "JVM 参数", "当前选中版本；留空为默认", value = args.take(18), minHeightDp = 50) {
            if (vs == null) { GclRouter.toast("尚未选中版本，无法编辑 JVM 参数"); return@row }
            GclDialog.input(c, "JVM 参数", "例如 -XX:+UseG1GC", runCatching { vs.javaArgs }.getOrNull().orEmpty()) { v ->
                runCatching { vs.javaArgs = v }
                GclRouter.toast(if (v.isBlank()) "已清空 JVM 参数（默认）" else "已保存 JVM 参数")
                GclRouter.clearPush(); GclRouter.push(GclSettingsPage(activity, backText))
            }
        })
        col.addView(g3)

        // ---------------- 更多工具（保留 1.6 / 1.7 功能） ----------------
        col.addView(gf("更多工具"))
        val g4 = group()
        g4.addView(GclKit.row(c, "文件夹管理", "游戏目录与存档快捷入口", R.drawable.ic_gcl_folder, GclTheme.iconBg(), Color.WHITE) {
            leaveTo { activity.openFolders() }
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "外观与贴图", "皮肤、披风、图腾与鞘翅（3D 绘画）", R.drawable.ic_gcl_brush, GclTheme.iconBg(), Color.WHITE) {
            // 期 F 批 0 追加：设置页这条入口原来仍走旧 FCL 页 MainActivity.openLook()（半宽叠层根源），改走 GclRouter 推入页
            GclRouter.openLook()
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "版本与模组", "版本别名、加载器与模组工程", R.drawable.ic_gcl_cube, GclTheme.iconBg(), Color.WHITE) {
            leaveTo { activity.openExtras() }
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "全版本列表", "Mojang 全量版本清单", R.drawable.ic_gcl_doc, GclTheme.iconBg(), Color.WHITE) {
            leaveTo { activity.openVanilla() }
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "悬浮球与主页", "悬浮球、永远最新版本存档", R.drawable.ic_gcl_sliders, GclTheme.iconBg(), Color.WHITE) {
            leaveTo { activity.openSettingsV17() }
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "更多系统设置", "下载源、并发连接、检查更新", R.drawable.ic_gcl_gear, GclTheme.iconBg(), Color.WHITE) {
            GclRouter.openMoreSettings()
        })
        col.addView(g4)
        col.addView(GclKit.footnote(c, if (selectedId != null) "运行与 Java 项作用于当前选中版本 $selectedId；其余版本请在版本详情页进入版本设置。" else "尚未选中版本，运行与 Java 项显示默认值。", 10))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("设置", backText, col)
    }
}
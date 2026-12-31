package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.mio.plugin.PluginManager
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * 插件管理页（GV1.0.1）：把 FCL 的渲染器 / 驱动插件能力搬进 GCL 新界面。
 * 列出本机已安装的渲染器、驱动等插件（PluginManager.allApps），可逐个启用 / 禁用；
 * 顶部给出在线获取入口（打开 FCL 官方插件发布页，系统浏览器下载安装包后回到本页刷新）。
 */
class GclPluginsPage(activity: MainActivity, private val backText: String? = "返回") : GclPushPage(activity) {
    private var listWrap: LinearLayout? = null
    private var meta: android.widget.TextView? = null

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    @SuppressLint("SetTextI18n")
    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(8), dp(20), 0)
        }
        col.addView(meta)
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap)
        col.addView(GclKit.footnote(c, "插件来自已安装的插件 APK（渲染器 / 驱动 / 原生库等）；关闭后下一次启动游戏不再加载该插件。新装插件后回到本页会自动重新扫描。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        render()
        return frameWithHeader("插件管理", backText, col)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        runCatching { PluginManager.invalidate() }
        c.post { render() }
    }

    @SuppressLint("SetTextI18n")
    private fun render() {
        val wrap = listWrap ?: return
        wrap.removeAllViews()
        val apps = runCatching { PluginManager.allApps(c) }.getOrDefault(emptyList())
        meta?.text = if (apps.isEmpty()) "还没有检测到插件" else "已安装 ${apps.size} 个插件 · 点开关启用或禁用"

        val grp = GclKit.group(c, 18).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        // 在线获取入口
        grp.addView(GclKit.row(
            c, "在线获取插件", "打开 FCL 官方发布页下载渲染器 / 驱动插件，装完回到本页即生效",
            R.drawable.ic_gcl_download, GclTheme.blue(c)
        ) {
            runCatching {
                c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/FCL-Team")))
            }.onFailure { GclRouter.toast("无法打开浏览器：${it.message}") }
        })
        if (apps.isNotEmpty()) {
            grp.addView(GclKit.divider(c, 58))
        }
        apps.forEachIndexed { i, app ->
            if (i > 0) grp.addView(GclKit.divider(c, 58))
            val enabled = runCatching { PluginManager.isEnabled(c, app.packageName) }.getOrDefault(true)
            val types = app.types.joinToString(" / ") { t ->
                when (t) {
                    PluginManager.PluginType.RENDERER -> "渲染器"
                    PluginManager.PluginType.DRIVER -> "驱动"
                    PluginManager.PluginType.NATIVE_LIB -> "原生库"
                    PluginManager.PluginType.FFMPEG -> "FFmpeg"
                }
            }.ifBlank { "插件" }
            val ver = app.versionName?.takeIf { it.isNotBlank() }?.let { " v$it" } ?: ""
            val row = GclKit.switchRow(c, app.label + ver, enabled, { on ->
                runCatching { PluginManager.setEnabled(c, app.packageName, on) }
                    .onSuccess { GclRouter.toast((if (on) "已启用 " else "已禁用 ") + app.label) }
                    .onFailure { GclRouter.toast("操作失败：${it.message ?: "未知错误"}") }
                    c.post { render() }
            }, sub = "$types · ${app.packageName}", iconRes = R.drawable.ic_gcl_cube, iconBg = GclTheme.iconBg())
            grp.addView(row)
        }
        wrap.addView(grp)
    }
}

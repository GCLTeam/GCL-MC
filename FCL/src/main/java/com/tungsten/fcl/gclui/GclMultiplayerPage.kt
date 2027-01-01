package com.tungsten.fcl.gclui

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.mio.util.openLink

/**
 * 多人游戏页（GV1.0.1）：把「陶瓦联机」与「EasyTier 直连」并列为两种联机方式，可切换。
 * - 陶瓦联机：进入原有陶瓦联机设置页（GclMultiplayerLegacyPage，内置 EasyTier 传输层）；
 * - EasyTier 直连：给出使用说明，可打开官网或尝试拉起本机已安装的 EasyTier App。
 * 选择记在 SharedPreferences("gcl_multiplayer") 的 mode 键（terracotta / easytier）。
 */
class GclMultiplayerPage(activity: MainActivity) : GclPushPage(activity) {
    private val prefs by lazy { c.getSharedPreferences("gcl_multiplayer", Context.MODE_PRIVATE) }
    private lateinit var col: LinearLayout

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        render()
        return frameWithHeader("多人游戏", "返回", col)
    }

    private fun render() {
        // GV1.0.2 修复：原来 removeAllViews 连 frameWithHeader 插在 index 0 的「状态栏+顶栏」占位一起删掉，
        // 切换联机方式后内容顶到 y=0 与固定顶栏叠字；上一版又在每次重建时无条件补一份占位，
        // 初始渲染变成双份留白（标题栏下空出一大条）。改为：占位打 tag，重建时原地保留 frameWithHeader 那一份，
        // 只有确实找不到时才补。
        val spacer = if (col.childCount > 0 && col.getChildAt(0).tag == "gcl_hdr_spacer") col.getChildAt(0) else null
        col.removeAllViews()
        if (spacer != null) col.addView(spacer) else col.addView(
            View(c).apply { tag = "gcl_hdr_spacer" },
            LinearLayout.LayoutParams(1, statusBarH() + GclKit.dp(c, 54))
        )
        val mode = prefs.getString("mode", "terracotta") ?: "terracotta"

        col.addView(GclKit.text(c, "联机方式", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(10), dp(20), dp(6))
        })
        val chips = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        chips.addView(modeChip("陶瓦联机", mode == "terracotta") { setMode("terracotta") })
        chips.addView(modeChip("EasyTier 直连", mode == "easytier") { setMode("easytier") })
        col.addView(chips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(20), 0, dp(20), 0)
        })
        col.addView(GclKit.footnote(c, "两种方式二选一，切换后下方显示对应设置；改的是同一台设备的联机方式，重启启动器不会丢。", 4))

        if (mode == "terracotta") {
            col.addView(GclKit.text(c, "陶瓦联机", 13f, GclTheme.secondary(c)).apply {
                setPadding(dp(32), dp(10), dp(20), dp(7))
            })
            col.addView(GclKit.row(c, "打开陶瓦联机设置", "内置 EasyTier 传输层；开启后支持联机大厅、房间号加入", iconRes = R.drawable.ic_gcl_globe, iconBg = GclTheme.iconBg()) {
                GclRouter.push(GclMultiplayerLegacyPage(activity))
            })
            col.addView(GclKit.footnote(c, "进入后按原页面操作：打开「陶瓦联机」开关，房主建房、朋友用房间号加入。", 8))
        } else {
            col.addView(GclKit.text(c, "EasyTier 直连", 13f, GclTheme.secondary(c)).apply {
                setPadding(dp(32), dp(10), dp(20), dp(7))
            })
            col.addView(GclKit.row(c, "打开 EasyTier 官网", "easytier.cn · 下载 EasyTier 客户端、查看组网教程", iconRes = R.drawable.ic_gcl_globe, iconBg = GclTheme.iconBg()) {
                runCatching { openLink(c, "https://easytier.cn/") }
                    .onFailure { GclRouter.toast("无法打开浏览器") }
            })
            col.addView(GclKit.row(c, "启动本机的 EasyTier App", "已安装 EasyTier 客户端时直接拉起；没装会提示", iconRes = R.drawable.ic_gcl_play, iconBg = GclTheme.iconBg()) {
                launchEasyTierApp()
            })
            col.addView(GclKit.group(c, 18).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(8), dp(16), 0)
                }
                addView(GclKit.text(c,
                    "怎么用：\n1. 房主和朋友的设备都安装并打开 EasyTier，加入同一个网络；\n2. 房主开《我的世界》局域网世界并记下「端口号」；\n3. 朋友在游戏里「多人游戏 → 直接连接」填房主的 EasyTier 虚拟 IP:端口号 即可进入。\n\n陶瓦联机已经把 EasyTier 当传输层内置在启动器里，不想另装 App 就用陶瓦。",
                    14f, GclTheme.secondary(c), 400, 14).apply { setLineSpacing(dp(3).toFloat(), 1f); setPadding(dp(16), dp(14), dp(16), dp(14)) })
            })
        }
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
    }

    private fun setMode(m: String) {
        prefs.edit().putString("mode", m).apply()
        render()
        GclGlass.requestRefresh()
    }

    private fun modeChip(label: String, active: Boolean, onClick: () -> Unit) =
        android.widget.TextView(c).apply {
            text = label
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(18), 0, dp(18), 0)
            setTextColor(if (active) android.graphics.Color.BLACK else GclTheme.label(c))
            background = GclTheme.rounded(if (active) GclTheme.chipSelectedBg(c) else GclTheme.fill(c), dp(18).toFloat())
            isClickable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { rightMargin = dp(10) }
        }

    private fun launchEasyTierApp() {
        val candidates = listOf("io.easytier.app", "com.easytier.app", "com.easytier.android", "io.easytier")
        for (pkg in candidates) {
            val intent = c.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                runCatching { activity.startActivity(intent) }
                    .onSuccess { return }
            }
        }
        GclRouter.toast("本机没有检测到 EasyTier App，可先点上方「打开 EasyTier 官网」下载")
    }
}

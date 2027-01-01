package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import java.io.File

/**
 * 「我的」Tab（v17）：账户卡（真实选中账户）、内容与游戏（下载管理 / 管理版本 / 存档）、
 * 游玩体验（键位布局 / 多人游戏）、偏好（外观 / 设置 / 关于 GCL）与版本页脚。
 */
class GclMeUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var scroll: ScrollView

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        scroll.setOnScrollChangeListener { _, _, y, _, _ -> GclRouter.onPageScrolled(title(), y, 0) }
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun title(): String = c.getString(R.string.gcl_tab_me)
    private fun main(): MainActivity? = c as? MainActivity

    private fun render() {
        val oldY = scroll.scrollY
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.removeAllViews()
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)

        col.addView(GclKit.text(c, title(), 34f, GclTheme.label(c), 700).apply {
            setPadding(dp(20), dp(14), dp(20), dp(8))
        })

        // ---------------- 账户卡 ----------------
        val acc = runCatching { Accounts.getSelectedAccount() }.getOrNull()
        val accName = acc?.username ?: "未登录"
        val accSub = if (acc == null) "未登录账户 · 点击前往账户页" else when (acc.javaClass.simpleName) {
            "MicrosoftAccount" -> "微软账户 · 正版登录"
            "OfflineAccount" -> "离线账户"
            "AuthlibInjectorAccount" -> "外置登录（Authlib-Injector）"
            else -> acc.javaClass.simpleName.removeSuffix("Account") + " 账户"
        }
        val profileGroup = GclKit.group(c).apply { layoutParams = groupLp(2) }
        val profileRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            setOnClickListener { GclRouter.openAccount() }
        }
        // GV1.0 修：账户卡头像改用账户名首字头像，不再拿应用图标顶替
        profileRow.addView(GclKit.accountAvatar(c, acc?.username, 60))
        val names = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        names.addView(GclKit.text(c, accName, 22f, GclTheme.label(c), 600))
        names.addView(GclKit.text(c, accSub, 13.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        profileRow.addView(names)
        profileRow.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 18, GclTheme.tertiary(c)))
        profileGroup.addView(profileRow)
        col.addView(profileGroup)

        val selectedId = runCatching { Profiles.getSelectedVersion() }.getOrNull()
        val saves = runCatching {
            val dir = Profiles.getSelectedProfile()?.repository?.getRunDirectory(selectedId ?: return@runCatching null)
            File(dir, "saves").listFiles()?.filter { it.isDirectory && File(it, "level.dat").exists() }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
        }.getOrNull().orEmpty()

        // ---------------- 内容与游戏 ----------------
        col.addView(gf("内容与游戏"))
        val g1 = GclKit.group(c).apply { layoutParams = groupLp(2) }
        // GV1.0.1：原「下载管理」进旧 FCL 下载页，改走全版本列表 → 新版深色安装页
        g1.addView(GclKit.row(c, "版本下载", "搜索《我的世界》全量版本并安装", R.drawable.ic_gcl_download, GclTheme.PRIMARY, GclTheme.ON_PRIMARY) {
            GclRouter.openVanilla()
        })
        g1.addView(GclKit.divider(c, 58))
        // GV1.0.1：下载任务入口（与下载中心右上角入口两处都放）
        g1.addView(GclKit.row(c, "下载任务", "正在下载与待安装的任务队列", R.drawable.ic_gcl_download, GclTheme.iconBg(), Color.WHITE) {
            main()?.let { GclRouter.push(GclDownloadsPage(it)) } ?: GclRouter.toast("当前无法打开下载任务")
        })
        g1.addView(GclKit.divider(c, 58))
        // D-07 修复：原来打开旧 FCL 管理页（ManageUI），现走新界面版本详情页
        // U-10：管理版本 = 打开「版本」页签（已安装列表，可逐个进详情重命名/删除），不再直接跳单个版本的详情
        g1.addView(GclKit.row(c, "管理版本", "已安装版本列表，进出逐个重命名、删除", R.drawable.ic_gcl_cube, GclTheme.PRIMARY, GclTheme.ON_PRIMARY, value = selectedId) {
            main()?.openTab(1)
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(GclKit.row(
            c, "存档",
            if (selectedId == null) "暂无选中版本" else "共 ${saves.size} 个世界" + (saves.firstOrNull()?.let { " · 最近：${it.name}" } ?: ""),
            R.drawable.ic_gcl_folder, GclTheme.iconBg(), Color.WHITE,
            value = if (selectedId != null) saves.size.toString() else null
        ) {
            val vid = selectedId
            if (vid == null) {
                GclRouter.toast("请先在「游戏」页选择一个实例，再查看世界存档")
            } else {
                main()?.let { GclRouter.push(GclWorldSavesPage(it, vid, vid)) }
                    ?: GclRouter.toast("当前无法打开世界存档")
            }
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(GclKit.row(c, "外观与贴图", "皮肤与披风 3D 绘画，图腾/鞘翅/潜影盒", R.drawable.ic_gcl_brush, GclTheme.iconBg(), Color.WHITE) {
            GclRouter.openLook()
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(GclKit.row(c, "建筑列表", "管理本机建筑/结构文件，可从在线建筑库下载开源结构", R.drawable.ic_gcl_cube, GclTheme.iconBg(), Color.WHITE) {
            GclRouter.openBuildList()
        })
        col.addView(g1)

        // ---------------- 游玩体验 ----------------
        col.addView(gf("游玩体验"))
        val g2 = GclKit.group(c).apply { layoutParams = groupLp(2) }
        g2.addView(GclKit.row(c, "键位布局", null, R.drawable.ic_gcl_keys, GclTheme.iconBg(), Color.WHITE, value = "默认") {
            GclRouter.openKeys()
        })
        g2.addView(GclKit.divider(c, 58))
        g2.addView(GclKit.row(c, "多人游戏", "联机与大厅", R.drawable.ic_gcl_globe, GclTheme.iconBg(), Color.WHITE) {
            main()?.openMultiplayer()
        })
        col.addView(g2)

        // ---------------- 偏好 ----------------
        col.addView(gf("偏好"))
        val g3 = GclKit.group(c).apply { layoutParams = groupLp(2) }
        // U-10：右侧值原来显示的是毛玻璃强度（「透明」），改为当前主题模式
        val modeVal = when (runCatching { GclTheme.mode(c) }.getOrDefault("dark")) {
            "light" -> "浅色"
            "system" -> "跟随系统"
            else -> "深色"
        }
        g3.addView(GclKit.row(c, "外观", "主题模式、背景与图标色调", R.drawable.ic_gcl_appear, GclTheme.iconBg(), Color.WHITE,
            value = modeVal) {
            GclRouter.openAppearance()
        })
        g3.addView(GclKit.divider(c, 58))
        g3.addView(GclKit.row(c, "设置", "游戏、启动器与插件", R.drawable.ic_gcl_gear, GclTheme.iconBg(), Color.WHITE) {
            GclRouter.openSettings("我的")
        })
        g3.addView(GclKit.divider(c, 58))
        g3.addView(buildAboutRow())
        col.addView(g3)

        // ---------------- GV1.0.2 社区与站点（原「站点」页下线的四张站点卡 + 官方 B 站 + 皮肤站入口搬到这里） ----------------
        col.addView(gf("社区与站点"))
        val g4 = GclKit.group(c).apply { layoutParams = groupLp(2) }
        g4.addView(GclKit.row(c, "官方 B 站", "GCL-Team 官方账号主页，点开直达", R.drawable.ic_gcl_globe, 0xFFFF6699.toInt(), Color.WHITE) {
            openSite("https://space.bilibili.com/3747603776801501")
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "皮肤站网页", "LittleSkin 皮肤站（littleskin.cn）", R.drawable.ic_gcl_person, GclTheme.purple(), Color.WHITE) {
            openSite("https://littleskin.cn/")
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "MC 百科", "中文模组资料库", R.drawable.gcl_fav_mcmod, GclTheme.iconBg(), Color.WHITE, imageRes = R.drawable.gcl_fav_mcmod, chevron = true) {
            openSite("https://www.mcmod.cn")
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "BBSMC", "中文玩家社区", R.drawable.gcl_fav_bbsmc, GclTheme.iconBg(), Color.WHITE, imageRes = R.drawable.gcl_fav_bbsmc) {
            openSite("https://bbsmc.net")
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "Minecraft 官网", "官方资讯", R.drawable.gcl_fav_minecraft, GclTheme.iconBg(), Color.WHITE, imageRes = R.drawable.gcl_fav_minecraft) {
            openSite("https://www.minecraft.net/zh-hans")
        })
        g4.addView(GclKit.divider(c, 58))
        g4.addView(GclKit.row(c, "Modrinth", "模组与整合包", R.drawable.gcl_fav_modrinth, GclTheme.iconBg(), Color.WHITE, imageRes = R.drawable.gcl_fav_modrinth) {
            openSite("https://modrinth.com")
        })
        col.addView(g4)

        // 页脚
        val verCode = runCatching {
            c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
        }.getOrDefault(0L)
        col.addView(GclKit.text(c, "GCL ${GclData.currentVersionName(c)} ($verCode)", 13f, GclTheme.tertiary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        })
        // U-13：页脚再留足底部标签栏高度，关于卡片/D 版权文字不再被胶囊遮住
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(132)))
        scroll.post { scroll.scrollTo(0, oldY) }
        GclGlass.requestRefresh()
    }

    private fun buildAboutRow(): LinearLayout {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            isClickable = true
            setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                main()?.openAbout()
            }
        }
        val appIcon = ImageView(c).apply {
            setImageResource(R.drawable.gcl_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GclTheme.rounded(0xFF1C1C1E.toInt(), GclTheme.dp(c, 7.5f))
        }
        row.addView(appIcon, LinearLayout.LayoutParams(dp(30), dp(30)))
        val tx = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
            }
        }
        tx.addView(GclKit.text(c, "关于 GCL", 17f, GclTheme.label(c), 500))
        tx.addView(GclKit.text(c, "版本、开源许可与致谢", 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(1), 0, 0) })
        row.addView(tx)
        row.addView(GclKit.text(c, GclData.currentVersionName(c), 16f, GclTheme.secondary(c)).apply {
            setPadding(dp(8), 0, 0, 0)
        })
        row.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 18, GclTheme.tertiary(c)).apply {
            setPadding(dp(4), 0, 0, 0)
        })
        return row
    }

    private fun openSite(url: String) {
        runCatching { c.startActivity(android.content.Intent(c, com.tungsten.fcl.activity.WebActivity::class.java).putExtra("url", url)) }
            .onFailure { GclRouter.toast("无法打开网页：${it.message}") }
    }

    private fun gf(text: String): TextView = GclKit.text(c, text, 13f, GclTheme.secondary(c)).apply {
        setPadding(dp(32), dp(22), dp(20), dp(7))
    }

    private fun groupLp(topDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(topDp), dp(16), 0)
        }
}
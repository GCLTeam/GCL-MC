package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mio.data.ModsChanged
import com.mio.download.DownloadManager
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.WebActivity
import com.tungsten.fcl.addon.AddonProjectInfoRegistry
import com.tungsten.fcl.game.LocalizedRemoteModRepository
import com.tungsten.fcl.setting.DownloadProviders
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.ui.version.Versions
import com.tungsten.fclcore.download.LibraryAnalyzer
import com.tungsten.fclcore.mod.RemoteMod
import com.tungsten.fclcore.mod.RemoteModRepository
import com.tungsten.fclcore.mod.curse.CurseForgeRemoteModRepository
import com.tungsten.fclcore.mod.modrinth.ModrinthRemoteModRepository
import com.tungsten.fclcore.task.FileDownloadTask
import com.tungsten.fclcore.util.io.NetworkUtils
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import java.io.File
import java.util.stream.Collectors

/**
 * 「站点」Tab 升级为下载中心（GV1.0.1）：
 * 顶部搜索框 + 四类切换（模组 / 整合包 / 资源包 / 光影），Modrinth + CurseForge 双源检索，
 * 中文名/简介用内置 MC 百科映射补全（查不到回退原名）；结果点开选版本 → 弹窗选实例 → 入队下载；
 * 原四张站点快捷卡降到页面下方保留。
 */
class GclSitesUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private data class Site(val title: String, val desc: String, val url: String, val category: String, val iconRes: Int)

    private enum class Kind(val label: String) {
        MOD("模组"), MODPACK("整合包"), RES("资源包"), SHADER("光影")
    }

    private val sites = listOf(
        Site("MC 百科", "中文模组资料库", "https://www.mcmod.cn", "资源", R.drawable.gcl_fav_mcmod),
        Site("BBSMC", "中文玩家社区", "https://bbsmc.net", "社区", R.drawable.gcl_fav_bbsmc),
        Site("Minecraft 官网", "官方资讯", "https://www.minecraft.net/zh-hans", "创作", R.drawable.gcl_fav_minecraft),
        Site("Modrinth", "模组与整合包", "https://modrinth.com", "资源", R.drawable.gcl_fav_modrinth)
    )

    private lateinit var root: FrameLayout
    private lateinit var listArea: LinearLayout
    private lateinit var status: TextView
    private lateinit var chipsRow: LinearLayout
    private val chipViews = ArrayList<TextView>()
    private val main = Handler(Looper.getMainLooper())
    private var kind = Kind.MOD
    private var query = ""
    private var seq = 0
    private var loading = false
    private var searched = false
    private var results: List<RemoteMod> = emptyList()
    private var errorMsg: String? = null
    private val searchRunnable = Runnable { doSearch() }

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        build()
        renderResults()
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun title(): String = c.getString(R.string.gcl_tab_sites)
    private fun activity(): MainActivity? = c as? MainActivity

    private fun build() {
        val scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        scroll.setOnScrollChangeListener { _, _, y, _, _ -> GclRouter.onPageScrolled(title(), y, 0) }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 标题行：左标题，右「下载任务」入口
        val head = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), 0)
        }
        head.addView(GclKit.text(c, title(), 34f, GclTheme.label(c), 700), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val taskBtn = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.rounded(0x1A767680, dp(16).toFloat())
            setPadding(dp(12), 0, dp(12), 0)
            isClickable = true
            setOnClickListener { activity()?.let { GclRouter.push(GclDownloadsPage(it)) } ?: GclRouter.toast("当前无法打开下载任务") }
        }
        taskBtn.addView(GclKit.icon(c, R.drawable.ic_gcl_download, 15, GclTheme.label(c)))
        taskBtn.addView(GclKit.text(c, "下载任务", 13f, GclTheme.label(c), 500).apply { setPadding(dp(5), 0, 0, 0) })
        head.addView(taskBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)))
        col.addView(head)

        col.addView(GclKit.text(c, "在启动器内搜索并安装模组、整合包、资源包与光影。", 14f, GclTheme.secondary(c), 400, 2).apply {
            setPadding(dp(20), dp(6), dp(20), 0)
        })

        // 搜索框
        val (box, _) = GclKit.searchBox(c, "搜索模组 / 整合包 / 资源包 / 光影", false) { q ->
            query = q
            main.removeCallbacks(searchRunnable)
            main.postDelayed(searchRunnable, 450)
        }
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
            setMargins(dp(16), dp(12), dp(16), 0)
        })

        // 导入整合包（.mrpack / .zip）
        val importRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.rounded(0x1A767680, dp(14).toFloat())
            setPadding(dp(12), 0, dp(10), 0)
            isClickable = true
            setOnClickListener { activity()?.pickModpackFile() ?: GclRouter.toast("当前无法打开文件选择器") }
        }
        importRow.addView(GclKit.icon(c, R.drawable.ic_gcl_download, 15, GclTheme.label(c)))
        importRow.addView(GclKit.text(c, "导入整合包文件（.mrpack / .zip）一键建实例", 13.5f, GclTheme.label(c), 500).apply { setPadding(dp(6), 0, 0, 0) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        importRow.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 14, GclTheme.tertiary(c)))
        col.addView(importRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply {
            setMargins(dp(16), dp(8), dp(16), 0)
        })

        // 四类切换
        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        chipsRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }
        Kind.values().forEach { k ->
            val chip = TextView(c).apply {
                text = k.label
                textSize = 14f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(dp(14), 0, dp(14), 0)
                isClickable = true
                setOnClickListener {
                    if (kind == k) return@setOnClickListener
                    kind = k
                    paintChips()
                    if (query.isNotBlank()) doSearch() else renderResults()
                }
            }
            chipViews.add(chip)
            chipsRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                marginEnd = dp(8)
            })
        }
        hs.addView(chipsRow)
        col.addView(hs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        paintChips()

        status = GclKit.text(c, "", 13.5f, GclTheme.secondary(c), 400, 3).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(6))
            visibility = View.GONE
        }
        col.addView(status)

        listArea = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listArea)

        // 站点卡保留在页面下方
        col.addView(GclKit.sectionLabel(c, "常用站点", 22))
        val sitesWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        var i = 0
        while (i < sites.size) {
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(16), dp(8), dp(16), 0)
            }
            for (j in 0..1) {
                val site = sites.getOrNull(i + j)
                if (site != null) {
                    row.addView(buildSiteCard(site), LinearLayout.LayoutParams(0, dp(74), 1f).apply {
                        if (j == 0) marginEnd = dp(5) else marginStart = dp(5)
                    })
                } else {
                    row.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                }
            }
            sitesWrap.addView(row)
            i += 2
        }
        col.addView(sitesWrap)
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(90)))
    }

    private fun paintChips() {
        Kind.values().forEachIndexed { i, k ->
            val on = k == kind
            val tv = chipViews[i]
            tv.text = k.label
            tv.setTextColor(if (on) Color.BLACK else GclTheme.label(c))
            tv.typeface = GclTheme.typeface(if (on) 600 else 500)
            tv.background = GclTheme.rounded(if (on) Color.WHITE else 0x2E767680, dp(16).toFloat())
        }
    }

    // ---------------- 检索 ----------------

    private fun repoFor(k: Kind, modrinth: Boolean): RemoteModRepository = when (k) {
        Kind.MOD -> LocalizedRepo(ModrinthRemoteModRepository.MODS, CurseForgeRemoteModRepository.MODS, RemoteModRepository.Type.MOD, modrinth)
        Kind.MODPACK -> LocalizedRepo(ModrinthRemoteModRepository.MODPACKS, CurseForgeRemoteModRepository.MODPACKS, RemoteModRepository.Type.MODPACK, modrinth)
        Kind.RES -> LocalizedRepo(ModrinthRemoteModRepository.RESOURCE_PACKS, CurseForgeRemoteModRepository.RESOURCE_PACKS, RemoteModRepository.Type.MOD, modrinth)
        Kind.SHADER -> LocalizedRepo(ModrinthRemoteModRepository.SHADER_PACKS, CurseForgeRemoteModRepository.SHADER_PACKS, RemoteModRepository.Type.MOD, modrinth)
    }

    private class LocalizedRepo(
        private val mr: RemoteModRepository,
        private val cf: RemoteModRepository,
        private val type: RemoteModRepository.Type,
        private val useModrinth: Boolean
    ) : LocalizedRemoteModRepository() {
        override fun getBackedRemoteModRepository(): RemoteModRepository = if (useModrinth) mr else cf
        override fun getBackedRemoteModRepositorySortOrder(): RemoteModRepository.SortType =
            if (useModrinth) RemoteModRepository.SortType.NAME else RemoteModRepository.SortType.POPULARITY

        override fun getType(): RemoteModRepository.Type = type
    }

    private fun doSearch() {
        val q = query.trim()
        val k = kind
        val my = ++seq
        searched = true
        errorMsg = null
        if (q.isEmpty()) {
            loading = false
            results = emptyList()
            renderResults()
            return
        }
        loading = true
        renderResults()
        Thread {
            val mrList = ArrayList<RemoteMod>()
            val cfList = ArrayList<RemoteMod>()
            var firstErr: Throwable? = null
            val provider = runCatching { DownloadProviders.getDownloadProvider() }.getOrNull()
            if (provider != null) {
                try {
                    val r = repoFor(k, true).search(provider, "", null, 0, PAGE_SIZE, q, RemoteModRepository.SortType.POPULARITY, RemoteModRepository.SortOrder.DESC)
                    r.results.forEach { mrList.add(it) }
                } catch (t: Throwable) {
                    if (firstErr == null) firstErr = t
                }
                try {
                    val r = repoFor(k, false).search(provider, "", null, 0, PAGE_SIZE, q, RemoteModRepository.SortType.POPULARITY, RemoteModRepository.SortOrder.DESC)
                    r.results.forEach { cfList.add(it) }
                } catch (t: Throwable) {
                    if (firstErr == null) firstErr = t
                }
            }
            val merged = ArrayList<RemoteMod>()
            val n = maxOf(mrList.size, cfList.size)
            for (i in 0 until n) {
                if (i < mrList.size) merged.add(mrList[i])
                if (i < cfList.size) merged.add(cfList[i])
            }
            main.post {
                if (my != seq) return@post
                loading = false
                results = merged
                if (merged.isEmpty() && firstErr != null) errorMsg = firstErr?.message ?: "网络请求失败"
                renderResults()
            }
        }.start()
    }

    @SuppressLint("SetTextI18n")
    private fun renderResults() {
        if (!::listArea.isInitialized) return
        listArea.removeAllViews()
        when {
            query.isBlank() -> {
                status.text = "输入关键词搜索${kind.label}，结果会装进你选的实例；查中文名也能搜到。"
                status.visibility = View.VISIBLE
            }
            loading -> {
                status.text = "正在搜索「${query.trim()}」…"
                status.visibility = View.VISIBLE
            }
            results.isEmpty() -> {
                status.text = if (errorMsg != null) "搜索失败：$errorMsg" else "没有找到与「${query.trim()}」匹配的${kind.label}"
                status.visibility = View.VISIBLE
            }
            else -> {
                status.text = "共 ${results.size} 条结果 · 点一项选择版本与实例"
                status.visibility = View.VISIBLE
            }
        }
        if (results.isNotEmpty()) {
            val grp = GclKit.group(c, 18).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(6), dp(16), 0)
                }
            }
            results.forEachIndexed { i, mod ->
                if (i > 0) grp.addView(GclKit.divider(c, 16))
                grp.addView(buildResultRow(mod))
            }
            listArea.addView(grp)
        }
        GclGlass.requestRefresh()
    }

    private fun isCurse(m: RemoteMod): Boolean = m.data?.javaClass?.simpleName?.contains("Curse") == true

    private fun modTitle(m: RemoteMod): String {
        val reg = runCatching { AddonProjectInfoRegistry.getByAddonType(registryType()) }.getOrNull()
        val info = runCatching { reg?.getInfoByCurseForgeId(m.slug) }.getOrNull()
        val cn = runCatching { info?.displayName() }.getOrNull()
        return if (!cn.isNullOrBlank() && cn != m.title) cn else (m.title ?: m.slug ?: "未命名")
    }

    private fun registryType(): RemoteModRepository.Type = when (kind) {
        Kind.MOD -> RemoteModRepository.Type.MOD
        Kind.MODPACK -> RemoteModRepository.Type.MODPACK
        else -> RemoteModRepository.Type.MOD
    }

    @SuppressLint("SetTextI18n")
    private fun buildResultRow(m: RemoteMod): View {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { openMod(m) }
        }
        row.addView(GclKit.modIcon(c, 42))
        val tx = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(GclKit.text(c, modTitle(m), 15.5f, GclTheme.label(c), 600), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(GclKit.text(c, if (isCurse(m)) "CurseForge" else "Modrinth", 10.5f, GclTheme.tertiary(c), 500))
        tx.addView(head)
        val desc = (m.description ?: "").replace('\n', ' ').trim()
        if (desc.isNotEmpty()) {
            tx.addView(GclKit.text(c, desc, 12.5f, GclTheme.secondary(c), 400, 2).apply { setPadding(0, dp(2), 0, 0) })
        }
        val meta = buildString {
            val author = m.author
            if (!author.isNullOrBlank()) append(author)
            if (m.downloadCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("下载 ").append(m.downloadCount)
            }
        }
        if (meta.isNotEmpty()) {
            tx.addView(GclKit.text(c, meta, 11.5f, GclTheme.tertiary(c)).apply { setPadding(0, dp(3), 0, 0) })
        }
        row.addView(tx)
        row.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 15, GclTheme.tertiary(c)))
        return row
    }

    // ---------------- 版本与安装 ----------------

    private data class InstInfo(val id: String, val mc: String, val loaders: Set<String>)

    private fun currentInstance(): InstInfo? = runCatching {
        val profile = Profiles.getSelectedProfile() ?: return null
        val id = Profiles.getSelectedVersion() ?: return null
        val analyzer = LibraryAnalyzer.analyze(profile.repository.getResolvedPreservingPatchesVersion(id), id)
        val mc = analyzer.getVersion(LibraryAnalyzer.LibraryType.MINECRAFT).orElse("")
        val lds = analyzer.modLoaders.map { it.name }.toSet()
        InstInfo(id, mc, lds)
    }.getOrNull()

    private fun openMod(m: RemoteMod) {
        val k = kind
        val repo = repoFor(k, !isCurse(m))
        val dlg = GclDialog.progress(c, "加载版本", "正在获取 ${modTitle(m)} 的版本列表…")
        Thread {
            try {
                val list: List<RemoteMod.Version> = m.data.loadVersions(repo).collect(Collectors.toList())
                main.post {
                    dlg.dismiss()
                    if (k != kind) return@post
                    showVersions(m, list)
                }
            } catch (t: Throwable) {
                main.post {
                    dlg.dismiss()
                    GclRouter.toast("获取版本失败：${t.message ?: "网络错误"}")
                }
            }
        }.start()
    }

    private fun compatOf(v: RemoteMod.Version, inst: InstInfo?, k: Kind): Int {
        if (inst == null || inst.mc.isBlank()) return -1
        val gameOk = v.gameVersions().contains(inst.mc)
        if (!gameOk) return 0
        if (k == Kind.MOD) {
            val ls = v.loaders()
            if (!ls.isNullOrEmpty()) {
                val has = ls.any { it.name in inst.loaders }
                if (!has) return 0
            }
        }
        return 1
    }

    private fun showVersions(m: RemoteMod, all: List<RemoteMod.Version>) {
        val k = kind
        val inst = currentInstance()
        val list = all.sortedByDescending { runCatching { it.datePublished() }.getOrNull() ?: java.time.Instant.EPOCH }
        if (list.isEmpty()) {
            GclDialog.alert(c, modTitle(m), "这个项目没有可下载的版本。")
            return
        }
        val items = list.map { v ->
            val tag = when (compatOf(v, inst, k)) {
                1 -> "兼容当前实例 · "
                0 -> "可能不兼容 · "
                else -> ""
            }
            val lds = v.loaders()?.joinToString("/") { it.name }.orEmpty()
            val gv = v.gameVersions()?.take(3)?.joinToString("/").orEmpty()
            buildString {
                append(tag).append(v.name() ?: v.version() ?: "版本")
                val detail = buildString {
                    if (gv.isNotEmpty()) append(gv)
                    if (lds.isNotEmpty()) { if (isNotEmpty()) append(" · "); append(lds) }
                }
                if (detail.isNotEmpty()) append("  [").append(detail).append("]")
            }
        }
        GclDialog.list(c, "${modTitle(m)} · 选择版本", items, 0) { which ->
            val v = list.getOrNull(which) ?: return@list
            if (k == Kind.MODPACK) {
                installModpack(v)
            } else {
                pickInstance(v, k)
            }
        }
    }

    private fun pickInstance(v: RemoteMod.Version, k: Kind) {
        val ids = runCatching { GclData.installedIds() }.getOrDefault(emptyList())
        if (ids.isEmpty()) {
            GclDialog.alert(c, "还没有实例", "请先到「版本」页安装一个《我的世界》版本，再回来安装${k.label}。")
            return
        }
        val selected = runCatching { Profiles.getSelectedVersion() }.getOrNull()
        val sel = ids.indexOf(selected).coerceAtLeast(0)
        GclDialog.list(c, "选择安装到哪个实例", ids, sel) { which ->
            val id = ids.getOrNull(which) ?: return@list
            installFile(v, k, id)
        }
    }

    private fun installFile(v: RemoteMod.Version, k: Kind, instanceId: String) {
        val profile = Profiles.getSelectedProfile()
        if (profile == null) {
            GclRouter.toast("未选择游戏目录")
            return
        }
        val sub = when (k) {
            Kind.MOD -> "mods"
            Kind.RES -> "resourcepacks"
            else -> "shaderpacks"
        }
        runCatching {
            val runDir = profile.repository.getRunDirectory(instanceId)
            val dir = File(runDir, sub).apply { mkdirs() }
            val dest = File(dir, v.file().filename())
            startFileDownload(v, dest)
            if (k == Kind.MOD) runCatching { ModsChanged.notifyChanged() }
            GclRouter.toast("已加入下载队列：${v.file().filename()} → 实例 $instanceId")
        }.onFailure {
            GclRouter.toast("无法开始下载：${it.message ?: "未知错误"}")
        }
    }

    /** 发起一个文件下载任务，并带上「重试/继续」再提交同一文件的动作 */
    private fun startFileDownload(v: RemoteMod.Version, dest: File) {
        val fileTask = FileDownloadTask(NetworkUtils.toURL(v.file().url()), dest, v.file().integrityCheck)
        fileTask.setName(v.file().filename())
        val exec = fileTask.executor()
        DownloadManager.submit(v.file().filename(), fileTask, exec, null, null, Runnable { startFileDownload(v, dest) })
        exec.start()
    }

    private fun installModpack(v: RemoteMod.Version) {
        val profile = Profiles.getSelectedProfile()
        if (profile == null) {
            GclRouter.toast("未选择游戏目录")
            return
        }
        runCatching { Versions.downloadModpackImpl(c, profile, v) }
            .onSuccess { GclRouter.toast("整合包已加入下载队列，完成后在「下载任务」里点安装") }
            .onFailure { GclRouter.toast("无法开始下载整合包：${it.message ?: "未知错误"}") }
    }

    // ---------------- 站点卡 ----------------

    private fun buildSiteCard(site: Site): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.rounded(0xFF1C1C1E.toInt(), dp(20).toFloat())
            setPadding(dp(11), 0, dp(10), 0)
            isClickable = true
            setOnClickListener { open(site.url) }
        }
        card.addView(ImageView(c).apply {
            setImageResource(site.iconRes)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        val tx = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), 0, 0, 0)
        }
        tx.addView(GclKit.text(c, site.title, 14.5f, GclTheme.label(c), 600))
        tx.addView(GclKit.text(c, site.desc, 11.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        card.addView(tx, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return card
    }

    private fun open(url: String) {
        runCatching { c.startActivity(Intent(c, WebActivity::class.java).putExtra("url", url)) }
            .onFailure { GclRouter.toast("无法打开网页：${it.message}") }
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}

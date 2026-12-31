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
 * GV1.0.2「下载」Tab（原「站点」页下线，改为 App Store 风格独立下载页）：
 * 顶部搜索框 + 右上角「下载任务」入口；
 * 未搜索时：热门推荐（Modrinth 与 CurseForge 双源热门榜合并去重）+ 四个大分类卡片（模组 / 整合包 / 资源包 / 光影）
 * + 导入整合包文件行；
 * 输入关键词后：切到搜索结果（双源检索 + MC 百科中文名补全）→ 选版本 → 选实例 → 入队下载。
 * 原站点页下方四张站点卡已搬到「我的 → 社区与站点」。
 */
class GclSitesUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private enum class Kind(val label: String, val sub: String, val color: Int, val iconRes: Int) {
        MOD("模组", "玩法扩展与优化", 0xFF3DDC97.toInt(), R.drawable.ic_gcl_cube),
        MODPACK("整合包", "一键装齐整套玩法", 0xFFFF9F0A.toInt(), R.drawable.ic_gcl_download),
        RES("资源包", "材质与画面风格", 0xFF64D2FF.toInt(), R.drawable.ic_gcl_photo),
        SHADER("光影", "真实光照与大气", 0xFFBF5AF2.toInt(), R.drawable.ic_gcl_appear)
    }

    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var listArea: LinearLayout
    private lateinit var status: TextView
    private lateinit var chipsRow: LinearLayout
    private lateinit var homeArea: LinearLayout
    private lateinit var hotRow: LinearLayout
    private lateinit var hotTitle: TextView
    private lateinit var hotStatus: TextView
    private lateinit var resultsArea: LinearLayout
    private val chipViews = ArrayList<TextView>()
    private val main = Handler(Looper.getMainLooper())
    private var kind = Kind.MOD
    private var query = ""
    private var seq = 0
    private var hotSeq = 0
    private var loading = false
    private var searched = false
    private var results: List<RemoteMod> = emptyList()
    private var hot: List<RemoteMod> = emptyList()
    private var hotLoading = false
    private var hotError: String? = null
    private var hotLoadedKind: Kind? = null
    private var errorMsg: String? = null
    private val searchRunnable = Runnable { doSearch() }

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        build()
        renderResults()
        loadHot(kind)
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized && query.isBlank() && hot.isEmpty() && !hotLoading) loadHot(kind)
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun title(): String = c.getString(R.string.gcl_tab_download)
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

        // 搜索框
        val (box, _) = GclKit.searchBox(c, "搜索模组 / 整合包 / 资源包 / 光影", false) { q ->
            query = q
            main.removeCallbacks(searchRunnable)
            main.postDelayed(searchRunnable, 450)
        }
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
            setMargins(dp(16), dp(12), dp(16), 0)
        })

        content = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(content)
        content.addView(View(c), LinearLayout.LayoutParams(1, dp(4)))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(50)))

        // ---- 首页态：热门推荐 + 四个大分类卡片 ----
        homeArea = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        content.addView(homeArea)

        hotTitle = GclKit.sectionLabel(c, "热门推荐", 18)
        homeArea.addView(hotTitle)
        hotStatus = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 2).apply {
            setPadding(dp(20), dp(4), dp(20), dp(4))
            visibility = View.GONE
        }
        homeArea.addView(hotStatus)
        val hotScroll = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        hotRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        hotScroll.addView(hotRow)
        homeArea.addView(hotScroll)

        // 四个大分类卡片
        homeArea.addView(GclKit.sectionLabel(c, "分类", 12))
        val grid = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val kinds = Kind.values()
        var i = 0
        while (i < kinds.size) {
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(16), dp(5), dp(16), dp(5))
            }
            for (j in 0..1) {
                val k = kinds.getOrNull(i + j)
                if (k != null) {
                    row.addView(buildCategoryCard(k), LinearLayout.LayoutParams(0, dp(96), 1f).apply {
                        if (j == 0) marginEnd = dp(6) else marginStart = dp(6)
                    })
                } else {
                    row.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                }
            }
            grid.addView(row)
            i += 2
        }
        homeArea.addView(grid)

        // 导入整合包（.mrpack / .zip）
        val importRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.rounded(0x1A767680, dp(16).toFloat())
            setPadding(dp(14), 0, dp(12), 0)
            isClickable = true
            setOnClickListener { activity()?.pickModpackFile() ?: GclRouter.toast("当前无法打开文件选择器") }
        }
        importRow.addView(GclKit.icon(c, R.drawable.ic_gcl_folder, 17, GclTheme.label(c)))
        importRow.addView(GclKit.text(c, "导入整合包文件（.mrpack / .zip）一键建实例", 14f, GclTheme.label(c), 500).apply { setPadding(dp(8), 0, 0, 0) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        importRow.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 15, GclTheme.tertiary(c)))
        homeArea.addView(importRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply {
            setMargins(dp(16), dp(14), dp(16), 0)
        })

        // ---- 搜索态：四类切换 + 结果 ----
        resultsArea = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        content.addView(resultsArea)

        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        chipsRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(6), dp(16), dp(6))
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
                    if (query.isNotBlank()) doSearch() else { renderResults(); loadHot(k) }
                }
            }
            chipViews.add(chip)
            chipsRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                marginEnd = dp(8)
            })
        }
        hs.addView(chipsRow)
        resultsArea.addView(hs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        paintChips()

        status = GclKit.text(c, "", 13.5f, GclTheme.secondary(c), 400, 3).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(10), dp(20), dp(6))
            visibility = View.GONE
        }
        resultsArea.addView(status)

        listArea = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        resultsArea.addView(listArea)
    }

    private fun paintChips() {
        Kind.values().forEachIndexed { i, k ->
            val on = k == kind
            val tv = chipViews[i]
            tv.text = k.label
            tv.setTextColor(if (on) GclTheme.ON_PRIMARY else GclTheme.label(c))
            tv.background = GclTheme.rounded(if (on) GclTheme.PRIMARY else 0x2E767680, dp(16).toFloat())
            tv.typeface = GclTheme.typeface(if (on) 600 else 500)
        }
    }

    private fun buildCategoryCard(k: Kind): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.cardBg(c, 20f)
            setPadding(dp(16), dp(14), dp(14), dp(14))
            isClickable = true
            setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                kind = k
                paintChips()
                hotLoadedKind = null
                loadHot(k)
                if (query.isNotBlank()) doSearch()
            }
        }
        val topRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(GclKit.setIcon(c, k.iconRes, GclTheme.withAlpha(k.color, 0x33), k.color, 34), LinearLayout.LayoutParams(dp(34), dp(34)))
        topRow.addView(GclKit.text(c, k.label, 18f, GclTheme.label(c), 700).apply { setPadding(dp(10), 0, 0, 0) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 15, GclTheme.tertiary(c)))
        card.addView(topRow)
        card.addView(GclKit.text(c, k.sub, 12.5f, GclTheme.secondary(c), 400, 1).apply { setPadding(dp(44), dp(4), 0, 0) })
        GclTilt.attach(card, 3f)
        return card
    }

    // ---------------- 热门推荐 ----------------

    private fun loadHot(k: Kind) {
        val my = ++hotSeq
        hotLoading = true
        hotError = null
        hotLoadedKind = k
        hotTitle.text = "热门推荐 · ${k.label}"
        renderHot()
        Thread {
            val mrList = ArrayList<RemoteMod>()
            val cfList = ArrayList<RemoteMod>()
            var firstErr: Throwable? = null
            val provider = runCatching { DownloadProviders.getDownloadProvider() }.getOrNull()
            if (provider != null) {
                try {
                    val r = repoFor(k, true).search(provider, "", null, 0, HOT_SIZE, "", RemoteModRepository.SortType.POPULARITY, RemoteModRepository.SortOrder.DESC)
                    r.results.forEach { mrList.add(it) }
                } catch (t: Throwable) {
                    if (firstErr == null) firstErr = t
                }
                try {
                    val r = repoFor(k, false).search(provider, "", null, 0, HOT_SIZE, "", RemoteModRepository.SortType.POPULARITY, RemoteModRepository.SortOrder.DESC)
                    r.results.forEach { cfList.add(it) }
                } catch (t: Throwable) {
                    if (firstErr == null) firstErr = t
                }
            }
            // 双源合并去重：按 slug 去重，轮流取两源（Modrinth、CurseForge 交替），最多 HOT_SIZE 条
            val merged = ArrayList<RemoteMod>()
            val seen = HashSet<String>()
            val n = maxOf(mrList.size, cfList.size)
            for (i in 0 until n) {
                if (merged.size >= HOT_SIZE) break
                if (i < mrList.size) {
                    val m = mrList[i]
                    val key = (m.slug ?: m.title ?: i.toString()).lowercase()
                    if (seen.add(key)) merged.add(m)
                }
                if (merged.size >= HOT_SIZE) break
                if (i < cfList.size) {
                    val m = cfList[i]
                    val key = (m.slug ?: m.title ?: i.toString()).lowercase()
                    if (seen.add(key)) merged.add(m)
                }
            }
            main.post {
                if (my != hotSeq) return@post
                hotLoading = false
                hot = merged
                if (merged.isEmpty() && firstErr != null) hotError = firstErr?.message ?: "网络请求失败"
                renderHot()
            }
        }.start()
    }

    @SuppressLint("SetTextI18n")
    private fun renderHot() {
        if (!::hotRow.isInitialized) return
        hotRow.removeAllViews()
        when {
            hotLoading -> {
                hotStatus.text = "正在拉取 ${kind.label} 热门榜…"
                hotStatus.visibility = View.VISIBLE
            }
            hot.isEmpty() -> {
                hotStatus.text = if (hotError != null) "热门榜加载失败：$hotError（不影响搜索）" else "暂时没有热门${kind.label}"
                hotStatus.visibility = View.VISIBLE
            }
            else -> {
                hotStatus.visibility = View.GONE
            }
        }
        hot.forEachIndexed { i, m ->
            hotRow.addView(buildHotCard(m), LinearLayout.LayoutParams(dp(228), dp(132)).apply {
                if (i > 0) marginStart = dp(10)
            })
        }
        GclGlass.requestRefresh()
    }

    private fun buildHotCard(m: RemoteMod): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.cardBg(c, 20f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { openMod(m, kind) }
        }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(GclKit.modIcon(c, 30))
        head.addView(GclKit.text(c, modTitle(m, kind), 15f, GclTheme.label(c), 700).apply {
            setPadding(dp(8), 0, 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(head)
        val desc = (m.description ?: "").replace('\n', ' ').trim()
        card.addView(GclKit.text(c, desc.ifEmpty { "暂无简介" }, 12f, GclTheme.secondary(c), 400, 2).apply {
            setPadding(0, dp(7), 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val foot = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        foot.addView(GclKit.text(c, if (m.downloadCount > 0) "下载 ${m.downloadCount}" else (m.author ?: ""), 11.5f, GclTheme.tertiary(c), 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        foot.addView(GclKit.text(c, if (isCurse(m)) "CurseForge" else "Modrinth", 10.5f, GclTheme.PRIMARY, 600))
        card.addView(foot)
        GclTilt.attach(card, 3f)
        return card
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
        val searching = query.isNotBlank()
        homeArea.visibility = if (searching) View.GONE else View.VISIBLE
        resultsArea.visibility = if (searching) View.VISIBLE else View.GONE
        if (!searching) {
            if (hotLoadedKind != kind && !hotLoading) loadHot(kind)
            GclGlass.requestRefresh()
            return
        }
        listArea.removeAllViews()
        when {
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

    private fun registryOf(k: Kind): RemoteModRepository.Type = when (k) {
        Kind.MOD -> RemoteModRepository.Type.MOD
        Kind.MODPACK -> RemoteModRepository.Type.MODPACK
        else -> RemoteModRepository.Type.MOD
    }

    private fun modTitle(m: RemoteMod, k: Kind = kind): String {
        val reg = runCatching { AddonProjectInfoRegistry.getByAddonType(registryOf(k)) }.getOrNull()
        val info = runCatching { reg?.getInfoByCurseForgeId(m.slug) }.getOrNull()
        val cn = runCatching { info?.displayName() }.getOrNull()
        return if (!cn.isNullOrBlank() && cn != m.title) cn else (m.title ?: m.slug ?: "未命名")
    }

    @SuppressLint("SetTextI18n")
    private fun buildResultRow(m: RemoteMod): View {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { openMod(m, kind) }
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

    private fun openMod(m: RemoteMod, k: Kind) {
        val repo = repoFor(k, !isCurse(m))
        val dlg = GclDialog.progress(c, "加载版本", "正在获取 ${modTitle(m, k)} 的版本列表…")
        Thread {
            try {
                val list: List<RemoteMod.Version> = m.data.loadVersions(repo).collect(Collectors.toList())
                main.post {
                    dlg.dismiss()
                    showVersions(m, list, k)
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

    private fun showVersions(m: RemoteMod, all: List<RemoteMod.Version>, k: Kind) {
        val inst = currentInstance()
        val list = all.sortedByDescending { runCatching { it.datePublished() }.getOrNull() ?: java.time.Instant.EPOCH }
        if (list.isEmpty()) {
            GclDialog.alert(c, modTitle(m, k), "这个项目没有可下载的版本。")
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
        GclDialog.list(c, "${modTitle(m, k)} · 选择版本", items, 0) { which ->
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

    private fun open(url: String) {
        runCatching { c.startActivity(Intent(c, WebActivity::class.java).putExtra("url", url)) }
            .onFailure { GclRouter.toast("无法打开网页：${it.message}") }
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val HOT_SIZE = 12
    }
}

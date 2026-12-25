package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.ViewModelProvider
import com.mio.cache.VersionCache
import com.mio.util.getLocalizedText
import com.mio.util.hasStringId
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.PatchActivity
import com.tungsten.fcl.activity.RuntimeActivity
import com.tungsten.fcl.game.TexturesLoader
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.ui.version.VersionListViewModel
import com.tungsten.fclcore.auth.Account
import com.tungsten.fclcore.auth.yggdrasil.TextureModel
import com.tungsten.fclcore.download.LibraryAnalyzer
import com.tungsten.fclcore.fakefx.beans.InvalidationListener
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import com.tungsten.fcllibrary.component.view.FCLImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 游戏页（v5 概念 / Apple Games 风格）：
 * 全幅真实 Key Art 的「继续游玩」Hero、横向版本缩略图、编辑精选站点卡、快捷入口。
 * 所有数据来自真实 VersionListViewModel 与 Profiles，不放假统计。
 */
class GclHomeUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var heroImage: ImageView
    private lateinit var heroTitle: TextView
    private lateinit var heroVersion: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroStart: LinearLayout
    private lateinit var heroStartText: TextView
    private lateinit var heroStartIcon: ImageView
    private lateinit var heroManage: View
    private lateinit var heroEyebrow: TextView
    private lateinit var gamesRow: LinearLayout
    private lateinit var gamesEmpty: TextView
    private lateinit var avatar: FCLImageView
    private lateinit var featuredCard: FrameLayout
    private lateinit var quickGroup: LinearLayout
    private lateinit var footer: TextView
    private lateinit var updateBanner: LinearLayout
    private lateinit var updateTitle: TextView
    private lateinit var updateSub: TextView

    private var scope: CoroutineScope? = null
    private var entries: List<VersionCache.Entry> = emptyList()
    private var loading = true
    private var firstReveal = true
    private var accountListener: InvalidationListener? = null

    private val c: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun dpf(v: Float): Float = GclTheme.dp(c, v)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        build()
        bindAccount()
        refreshHero()
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = startObserving()
            override fun onViewDetachedFromWindow(v: View) = stopObserving()
        })
        if (root.isAttachedToWindow) startObserving()
    }

    // ---------- 构建 ----------
    private fun build() {
        scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll)
        // GCL 1.7.5：竖屏 / 刘海屏 / 底部手势条适配（顶部让出状态栏与挖孔，底部让出悬浮 tab 栏）
        GclUi.fitSystemBars(scroll, col, 96)

        // Hero 高度保持 468dp：内部标题/按钮按此高度排布，竖屏下整页可滚动，不缩高度以免文字相撞
        val heroH = dp(468)
        col.addView(buildHero(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heroH))

        // GCL 1.6：新版本提醒横幅（默认隐藏，检测到新版才显示）
        col.addView(buildUpdateBanner())
        refreshUpdateBanner()

        // 我的游戏
        col.addView(sectionHeader(c.getString(R.string.gcl_home_your_games), c.getString(R.string.gcl_home_see_all)) {
            main?.openVersions()
        })
        gamesEmpty = GclUi.text(c, c.getString(R.string.gcl_home_no_version), 14f, GclTheme.secondary(c)).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(8))
            visibility = View.GONE
        }
        col.addView(gamesEmpty)
        val hScroll = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        gamesRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(2), dp(16), dp(6))
        }
        hScroll.addView(gamesRow)
        col.addView(hScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 编辑精选
        val featWrap = FrameLayout(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(20), dp(16), 0)
            }
        }
        featuredCard = buildFeatured()
        featWrap.addView(featuredCard, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214)))
        col.addView(featWrap)

        // 快捷入口
        col.addView(sectionHeader(c.getString(R.string.gcl_home_quick), null, null).apply {
            val lp = (layoutParams as LinearLayout.LayoutParams)
            lp.topMargin = dp(24)
            layoutParams = lp
        })
        quickGroup = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.groupedBg(c, 26f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(8), dp(16), 0)
            }
        }
        addQuickRow(R.drawable.ic_gcl_download, GclTheme.blue(c), c.getString(R.string.gcl_home_downloads), c.getString(R.string.gcl_home_downloads_sub)) {
            main?.openDownloadPanel()
        }
        quickGroup.addView(GclUi.dividerInset(c, 62))
        addQuickRow(R.drawable.ic_gcl_gear, GclTheme.secondary(c), c.getString(R.string.gcl_home_runtime), c.getString(R.string.gcl_home_runtime_sub)) {
            c.startActivity(Intent(c, RuntimeActivity::class.java))
        }
        quickGroup.addView(GclUi.dividerInset(c, 62))
        addQuickRow(R.drawable.ic_gcl_shield, GclTheme.orange(), c.getString(R.string.gcl_home_patch), c.getString(R.string.gcl_home_patch_sub)) {
            c.startActivity(Intent(c, PatchActivity::class.java))
        }
        col.addView(quickGroup)

        footer = GclUi.text(c, c.getString(R.string.gcl_home_footer), 11.5f, GclTheme.tertiary(c)).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(24); bottomMargin = dp(118)
            }
        }
        col.addView(footer)
        col.setPadding(0, 0, 0, dp(6))

        scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            heroImage.translationY = scrollY * 0.32f
            heroTitle.alpha = (1f - scrollY / dpf(170f)).coerceIn(0f, 1f)
        }
    }

    private fun buildUpdateBanner(): LinearLayout {
        updateBanner = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.roundedStroke(GclTheme.withAlpha(GclTheme.blue(c), 0x1F), GclTheme.withAlpha(GclTheme.blue(c), 0x55), dp(1), dp(20).toFloat())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { openUpdateLink() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(14), dp(16), 0)
            }
        }
        val tcol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        updateTitle = GclUi.text(c, "发现 GCL 新版本", 15f, GclTheme.label(c), true)
        updateSub = GclUi.text(c, "", 12.5f, GclTheme.secondary(c))
        tcol.addView(updateTitle)
        tcol.addView(updateSub.apply { setPadding(0, dp(3), 0, 0) })
        updateBanner.addView(tcol)
        updateBanner.addView(GclUi.text(c, "去下载", 13f, GclTheme.blue(c), true).apply { setPadding(dp(10), dp(4), dp(2), dp(4)) })
        return updateBanner
    }

    private fun refreshUpdateBanner() {
        applyUpdateInfo(GclV16.cachedUpdate(c))
        Thread {
            val fresh = runCatching { GclV16.checkUpdate(c) }.getOrNull()
            if (fresh != null) main?.runOnUiThread { applyUpdateInfo(fresh) }
        }.start()
    }

    private fun applyUpdateInfo(info: GclV16.UpdateInfo?) {
        if (!::updateBanner.isInitialized) return
        if (info == null || !info.newer) {
            updateBanner.visibility = View.GONE
            return
        }
        updateBanner.visibility = View.VISIBLE
        updateTitle.text = "发现 GCL 新版本 ${info.latest}"
        updateSub.text = "当前版本 ${GclV16.currentVersion(c)}，点此前往 GitHub Release 下载更新。"
    }

    private fun openUpdateLink() {
        val url = GclV16.cachedUpdate(c)?.url?.takeIf { it.isNotBlank() } ?: "https://github.com/GCLTeam/GCL-MC/releases/latest"
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }

    private fun sectionHeader(title: String, action: String?, onAction: (() -> Unit)?): View {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        row.addView(GclUi.text(c, title, 20f, GclTheme.label(c), true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            gravity = Gravity.CENTER_VERTICAL
        })
        if (action != null && onAction != null) {
            val tv = GclUi.text(c, action, 15f, GclTheme.blue(c)).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(6), dp(4), dp(6))
            }
            GclMotion.tap(tv) { onAction() }
            row.addView(tv)
        }
        return row
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildHero(): FrameLayout {
        val hero = FrameLayout(c).apply {
            clipToOutline = false
            setBackgroundColor(0xFF141416.toInt())
        }
        heroImage = ImageView(c).apply {
            setImageResource(R.drawable.gcl_art_cover)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(468) + dp(140)).apply {
                gravity = Gravity.TOP; topMargin = -dp(70)
            }
        }
        hero.addView(heroImage)
        // 顶部与底部渐变压暗，保证白字可读
        hero.addView(ScrimView(c, true), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)).apply { gravity = Gravity.TOP })
        hero.addView(ScrimView(c, false), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330)).apply { gravity = Gravity.BOTTOM })

        // 顶栏：标题 + 头像
        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), 0)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.TOP }
        }
        heroTitle = GclUi.text(c, c.getString(R.string.gcl_home_title), 34f, Color.WHITE, true).apply {
            letterSpacing = -0.02f
            setShadowLayer(8f, 0f, 1f, 0x66000000)
        }
        top.addView(heroTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        avatar = FCLImageView(c).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            clipToOutline = true
            background = GclTheme.roundedStroke(0x33FFFFFF, 0x66FFFFFF, dp(1), dpf(20f))
            GclMotion.press(this)
            setOnLongClickListener { false }
        }
        GclMotion.tap(avatar) { main?.openAccount() }
        top.addView(avatar)
        hero.addView(top)

        // 底部内容
        val bottom = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(22))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM
            }
        }
        heroEyebrow = GclUi.text(c, c.getString(R.string.gcl_home_now_playing), 13f, 0xCCFFFFFF.toInt(), true)
        heroEyebrow.letterSpacing = 0.02f
        bottom.addView(heroEyebrow)
        heroVersion = TextView(c).apply {
            GclTheme.setText(this, "", 31f, Color.WHITE, 800)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
            setShadowLayer(10f, 0f, 1f, 0x80000000.toInt())
        }
        bottom.addView(heroVersion)
        heroMeta = TextView(c).apply {
            GclTheme.setText(this, "", 13.5f, 0xD9FFFFFF.toInt(), 500)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, dp(16))
        }
        bottom.addView(heroMeta)
        val actions = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heroStart = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GclTheme.pill(Color.WHITE)
            setPadding(dp(20), 0, dp(24), 0)
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(50))
        }
        heroStartIcon = ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_play)
            GclTheme.tintIcon(this, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(dp(17), dp(17))
        }
        heroStart.addView(heroStartIcon)
        heroStartText = GclUi.text(c, c.getString(R.string.gcl_home_continue), 16f, Color.BLACK, true).apply {
            setPadding(dp(8), 0, 0, 0)
        }
        heroStart.addView(heroStartText)
        GclMotion.press(heroStart)
        GclMotion.tap(heroStart) { main?.launchSelectedVersionWithSave() }
        actions.addView(heroStart)
        heroManage = ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_gear)
            GclTheme.tintIcon(this, Color.WHITE)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GclTheme.roundedStroke(0x33FFFFFF, 0x40FFFFFF, dp(1), dpf(25f))
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginStart = dp(10) }
            isClickable = true
        }
        GclMotion.press(heroManage)
        GclMotion.tap(heroManage) { main?.openVersions() }
        actions.addView(heroManage)
        bottom.addView(actions)
        hero.addView(bottom)
        return hero
    }

    private fun buildFeatured(): FrameLayout {
        val card = FrameLayout(c).apply {
            background = GclTheme.rounded(0xFF1C1C1E.toInt(), dpf(26f))
            clipToOutline = true
            isClickable = true
        }
        val img = ImageView(c).apply {
            setImageResource(R.drawable.gcl_art_cherry)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        card.addView(img)
        card.addView(ScrimView(c, false), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(dp(18), dp(14), dp(18), dp(16))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        col.addView(GclUi.text(c, c.getString(R.string.gcl_home_featured_eyebrow).uppercase(), 11.5f, 0xD9FFFFFF.toInt(), true).apply { letterSpacing = 0.08f })
        col.addView(GclUi.text(c, c.getString(R.string.gcl_home_featured_title), 25f, Color.WHITE, true).apply {
            setPadding(0, dp(5), 0, 0); letterSpacing = -0.015f
        })
        col.addView(GclUi.text(c, c.getString(R.string.gcl_home_featured_sub), 13f, 0xCCFFFFFF.toInt()).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(5), dp(90), 0)
        })
        card.addView(col)
        // 右下角白色小胶囊「探索」
        val explore = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = GclTheme.pill(Color.WHITE)
            setPadding(dp(14), dp(8), dp(10), dp(8))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.END; setMargins(0, 0, dp(14), dp(14))
            }
        }
        explore.addView(GclUi.text(c, c.getString(R.string.gcl_home_explore), 13.5f, Color.BLACK, true))
        explore.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginStart = dp(2) }
        })
        card.addView(explore)
        GclMotion.press(card)
        GclMotion.tap(card) { main?.openSites() }
        return card
    }

    private fun addQuickRow(iconRes: Int, tint: Int, title: String, sub: String, onClick: () -> Unit) {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            isClickable = true
        }
        val tile = ImageView(c).apply {
            background = GclTheme.rounded(tint, dpf(8f))
            setImageResource(iconRes)
            GclTheme.tintIcon(this, Color.WHITE)
            val p = dp(6)
            setPadding(p, p, p, p)
        }
        row.addView(tile, LinearLayout.LayoutParams(dp(32), dp(32)))
        val texts = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        texts.addView(GclUi.text(c, title, 16f, GclTheme.label(c), false).apply { typeface = GclTheme.typeface(500) })
        texts.addView(GclUi.text(c, sub, 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(texts)
        row.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, GclTheme.tertiary(c))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15))
        })
        GclMotion.press(row)
        GclMotion.tap(row) { onClick() }
        quickGroup.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    // ---------- 数据 ----------
    private fun bindAccount() {
        val listener = InvalidationListener { refreshAccount() }
        accountListener = listener
        Accounts.selectedAccountProperty().addListener(listener)
        refreshAccount()
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshAccount() {
        val account: Account? = Accounts.getSelectedAccount()
        val size = dp(40)
        avatar.imageProperty().unbind()
        if (account == null) {
            avatar.setImageDrawable(
                TexturesLoader.toAvatar(TexturesLoader.getDefaultSkin(TextureModel.ALEX).image(), size).toDrawable(c.resources)
            )
        } else {
            avatar.imageProperty().bind(TexturesLoader.avatarBinding(account, size))
        }
    }

    private fun startObserving() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        val vm = ViewModelProvider(getActivity()).get(VersionListViewModel::class.java)
        newScope.launch { vm.state.collect { renderVersions(it) } }
        newScope.launch { Profiles.selectedVersion.collect { refreshHero() } }
    }

    private fun stopObserving() {
        scope?.cancel(); scope = null
    }

    private fun refreshHero() {
        val profile = Profiles.getSelectedProfile()
        val version = profile.selectedVersion
        if (version == null) {
            heroVersion.text = c.getString(R.string.gcl_home_no_version)
            heroMeta.text = c.getString(R.string.gcl_home_no_version_sub)
            heroEyebrow.text = c.getString(R.string.gcl_home_ready)
            heroStartText.text = c.getString(R.string.gcl_home_get_version)
            heroStartIcon.setImageResource(R.drawable.ic_gcl_plus)
            heroStart.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                main?.openDownloadPanel()
            }
            return
        }
        heroVersion.text = version
        heroEyebrow.text = c.getString(R.string.gcl_home_now_playing)
        heroStartText.text = c.getString(R.string.gcl_home_continue)
        heroStartIcon.setImageResource(R.drawable.ic_gcl_play)
        GclMotion.tap(heroStart) { main?.launchSelectedVersionWithSave() }
        val setting = runCatching { profile.getVersionSetting(version) }.getOrNull()
        val mem = setting?.maxMemory ?: 0
        heroMeta.text = c.getString(R.string.gcl_home_ready_meta, mem)
        scope?.launch {
            val summary = runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    val game = profile.repository.getGameVersion(version).orElse("")
                    val libs = StringBuilder(game.toString())
                    runCatching {
                        LibraryAnalyzer.analyze(
                            profile.repository.getResolvedPreservingPatchesVersion(version),
                            profile.repository.getGameVersion(version).orElse(null)
                        ).forEach { mark ->
                            val id = mark.libraryId
                            if (id == LibraryAnalyzer.LibraryType.MINECRAFT.patchId) return@forEach
                            val key = "install_installer_" + id.replace("-", "_")
                            if (hasStringId(c, key)) {
                                libs.append(" · ").append(getLocalizedText(c, key))
                                if (mark.libraryVersion != null) {
                                    libs.append(" ").append(mark.libraryVersion.toString().replace("(?i)$id".toRegex(), ""))
                                }
                            }
                        }
                    }
                    libs.toString().trim()
                }
            }.getOrNull()
            if (!summary.isNullOrEmpty() && Profiles.getSelectedProfile().selectedVersion == version) {
                heroMeta.text = c.getString(R.string.gcl_home_selected_meta, summary)
            }
        }
        // 刷新横向缩略图选中态
        renderGames()
    }

    private fun renderVersions(state: VersionListViewModel.UiState) {
        entries = state.entries
        loading = state.loading
        renderGames()
        refreshHero()
        if (firstReveal && !loading) {
            firstReveal = false
            GclMotion.springIn(featuredCard, 70, 18f)
            GclMotion.springIn(quickGroup, 120, 18f)
        }
    }

    private fun renderGames() {
        if (!::gamesRow.isInitialized) return
        gamesRow.removeAllViews()
        val empty = entries.isEmpty()
        gamesEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        if (empty) {
            gamesEmpty.text = c.getString(if (loading) R.string.gcl_home_versions_loading else R.string.gcl_home_no_version)
            return
        }
        val selected = Profiles.getSelectedProfile().selectedVersion
        entries.take(12).forEachIndexed { index, entry ->
            val isSel = entry.id == selected
            val item = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = if (index == 0) dp(4) else dp(8)
                    marginEnd = if (index == entries.size - 1) dp(4) else 0
                }
            }
            val box = FrameLayout(c).apply {
                background = if (isSel) GclTheme.roundedStroke(0xFF2C2C2E.toInt(), GclTheme.blue(c), dp(2), dpf(18f))
                else GclTheme.roundedStroke(0xFF2C2C2E.toInt(), GclTheme.stroke(c), dp(1), dpf(18f))
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(dp(66), dp(66))
            }
            val icon = ImageView(c).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(entry.newIcon())
                clipToOutline = true
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
            }
            box.addView(icon)
            item.addView(box)
            val label = GclUi.text(c, entry.id, 11.5f, if (isSel) GclTheme.label(c) else GclTheme.secondary(c), isSel).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                setPadding(0, dp(6), 0, 0)
            }
            item.addView(label, LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT))
            GclMotion.press(item)
            GclMotion.tap(item) {
                val profile = Profiles.getSelectedProfile()
                if (GclV17.homeCardLaunch(c)) {
                    main?.launchVersionWithSave(entry.id)
                } else {
                    profile.selectedVersion = entry.id
                }
            }
            gamesRow.addView(item)
        }
    }

    /** 账号头像刷新（账号页外部调用） */
    fun refreshSkin(account: Account?) {
        refreshAccount()
    }

    /** 自上而下渐变遮罩：top=true 顶部压暗；否则底部压暗 */
    private class ScrimView(ctx: Context, private val top: Boolean) : View(ctx) {
        private val paint = Paint()
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return
            paint.shader = if (top) {
                LinearGradient(0f, 0f, 0f, h.toFloat(), 0x8C000000.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            } else {
                LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Color.TRANSPARENT, 0x59000000, 0xE6000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            }
        }
        override fun onDraw(canvas: Canvas) {
            paint.setShader(paint.shader)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}

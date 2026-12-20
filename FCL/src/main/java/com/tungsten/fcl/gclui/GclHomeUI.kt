package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.ViewModelProvider
import com.mio.download.DownloadManager
import com.mio.download.DownloadTaskInfo
import com.mio.util.getLocalizedText
import com.mio.util.hasStringId
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.game.TexturesLoader
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.ui.version.VersionListViewModel
import com.tungsten.fcl.ui.version.Versions
import com.tungsten.fclcore.auth.Account
import com.tungsten.fclcore.auth.yggdrasil.TextureModel
import com.tungsten.fclcore.fakefx.beans.InvalidationListener
import com.tungsten.fclcore.download.LibraryAnalyzer
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import com.tungsten.fcllibrary.component.view.FCLImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 首页（V6 深色玻璃）：蓝色渐变主卡（当前版本 + 就绪状态 + 启动按钮）、
 * 「我的版本」最近三条、「正在下载」实时任务，全部由 FCL 自研 view 体系构建。
 */
class GclHomeUI(context: Context, id: Int) : FCLCommonUI(context, id) {

    private lateinit var heroCard: View
    private lateinit var heroVersion: TextView
    private lateinit var heroLoader: TextView
    private lateinit var heroStatusText: TextView
    private lateinit var heroDot: View
    private lateinit var heroStart: View
    private lateinit var heroPlay: ImageView
    private lateinit var heroStartText: TextView
    private lateinit var heroMeta: TextView
    private lateinit var versionsCard: LinearLayout
    private lateinit var downloadsSection: View
    private lateinit var downloadsCard: LinearLayout
    private lateinit var footer: TextView
    private lateinit var avatar: FCLImageView
    private lateinit var titleView: TextView
    private lateinit var allVersions: TextView
    private lateinit var downloadsTitle: TextView
    private lateinit var versionsTitle: TextView

    private var scope: CoroutineScope? = null
    private var rootView: View? = null
    private var accountListener: InvalidationListener? = null

    private val ctx: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity

    override fun onCreate() {
        super.onCreate()
        val v = contentView
        rootView = v
        heroCard = v.findViewById(R.id.hero_card)
        heroVersion = v.findViewById(R.id.hero_version)
        heroLoader = v.findViewById(R.id.hero_loader)
        heroStatusText = v.findViewById(R.id.hero_status_text)
        heroDot = v.findViewById(R.id.hero_dot)
        heroStart = v.findViewById(R.id.hero_start)
        heroPlay = v.findViewById(R.id.hero_play)
        heroStartText = v.findViewById(R.id.hero_start_text)
        heroMeta = v.findViewById(R.id.hero_meta)
        versionsCard = v.findViewById(R.id.home_versions_card)
        downloadsSection = v.findViewById(R.id.home_download_section)
        downloadsCard = v.findViewById(R.id.home_downloads_card)
        footer = v.findViewById(R.id.home_footer)
        avatar = v.findViewById(R.id.home_avatar)
        titleView = v.findViewById(R.id.home_title)
        allVersions = v.findViewById(R.id.home_all_versions)
        downloadsTitle = v.findViewById(R.id.home_downloads_title)
        versionsTitle = v.findViewById(R.id.home_versions_title)

        style()
        bindClicks()
        bindAccount()

        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(p: View) = startObserving()

            override fun onViewDetachedFromWindow(p: View) = stopObserving()
        })
        if (v.isAttachedToWindow) startObserving()
    }

    @SuppressLint("SetTextI18n")
    private fun style() {
        val c = ctx
        val onHero = Color.WHITE
        titleView.setTextColor(GclTheme.label(c))
        heroCard.background = GclTheme.heroGradient(GclTheme.dp(c, 28f))
        heroCard.elevation = 0f
        heroVersion.setTextColor(onHero)
        heroLoader.setTextColor(0xCCFFFFFF.toInt())
        heroStatusText.setTextColor(onHero)
        heroStatusText.text = c.getString(R.string.gcl_home_ready)
        heroDot.background = GclTheme.dot(c, GclTheme.green(), 8)
        (heroCard.findViewById<View>(R.id.hero_status)).background =
            GclTheme.rounded(0x26FFFFFF, GclTheme.dp(c, 16f))
        heroStart.background = GclTheme.launchPill(c)
        heroStartText.setTextColor(GclTheme.blue(c))
        heroStartText.text = c.getString(com.tungsten.fcl.R.string.launch)
        GclTheme.tintIcon(heroPlay, GclTheme.blue(c))
        heroMeta.setTextColor(GclTheme.secondary(c))
        versionsCard.background = GclTheme.cardBg(c, 22f)
        versionsCard.clipToOutline = true
        downloadsCard.background = GclTheme.cardBg(c, 22f)
        versionsTitle.text = c.getString(R.string.gcl_home_my_versions)
        versionsTitle.setTextColor(GclTheme.label(c))
        allVersions.text = c.getString(R.string.gcl_home_view_all)
        allVersions.setTextColor(GclTheme.blue(c))
        downloadsTitle.text = c.getString(R.string.gcl_home_downloading)
        downloadsTitle.setTextColor(GclTheme.label(c))
        footer.setTextColor(GclTheme.secondary(c))
        avatar.clipToOutline = true
        avatar.background = GclTheme.rounded(0xFF2C3444.toInt(), GclTheme.dp(c, 18f))
        (v(R.id.home_account_pill)).background = GclTheme.secondaryPill(c)
        GclTheme.tintIcon(v(R.id.home_add) as ImageView, GclTheme.label(c))
        val quickBg = GclTheme.secondaryPill(c)
        v(R.id.home_quick_runtime).background = quickBg
        v(R.id.home_quick_patch).background = GclTheme.secondaryPill(c)
        GclTheme.tintIcon(v(R.id.home_quick_runtime_icon) as ImageView, GclTheme.blue(c))
        GclTheme.tintIcon(v(R.id.home_quick_patch_icon) as ImageView, GclTheme.blue(c))
        (v(R.id.home_quick_runtime_text) as TextView).setTextColor(GclTheme.label(c))
        (v(R.id.home_quick_patch_text) as TextView).setTextColor(GclTheme.label(c))
    }

    private fun v(id: Int): View = contentView.findViewById(id)

    private fun bindClicks() {
        val activity = main ?: return
        heroStart.setOnClickListener { activity.launchSelectedVersion() }
        heroCard.setOnClickListener { activity.openTab(1) }
        allVersions.setOnClickListener { activity.openTab(1) }
        v(R.id.home_add).setOnClickListener { activity.openTab(1) }
        avatar.setOnClickListener { activity.openTab(2) }
        v(R.id.home_quick_runtime).setOnClickListener {
            activity.startActivity(android.content.Intent(activity, com.tungsten.fcl.activity.RuntimeActivity::class.java))
        }
        v(R.id.home_quick_patch).setOnClickListener {
            activity.startActivity(android.content.Intent(activity, com.tungsten.fcl.activity.PatchActivity::class.java))
        }
    }

    private fun bindAccount() {
        val listener = InvalidationListener { refreshAccount() }
        accountListener = listener
        Accounts.selectedAccountProperty().addListener(listener)
        refreshAccount()
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshAccount() {
        val c = ctx
        val account: Account? = Accounts.getSelectedAccount()
        val size = GclTheme.dp(c, 36)
        avatar.imageProperty().unbind()
        if (account == null) {
            avatar.setImageDrawable(
                TexturesLoader.toAvatar(TexturesLoader.getDefaultSkin(TextureModel.ALEX).image(), size)
                    .toDrawable(c.resources)
            )
        } else {
            avatar.imageProperty().bind(TexturesLoader.avatarBinding(account, size))
        }
    }

    private fun startObserving() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        val activity = getActivity()
        val vm = ViewModelProvider(activity).get(VersionListViewModel::class.java)
        newScope.launch {
            vm.state.collect { renderVersions(it) }
        }
        newScope.launch {
            Profiles.selectedVersion.collect { refreshHero() }
        }
        newScope.launch {
            DownloadManager.tasks.collect { renderDownloads(it) }
        }
    }

    private fun stopObserving() {
        scope?.cancel()
        scope = null
    }

    private fun refreshHero() {
        val c = ctx
        val profile = Profiles.getSelectedProfile()
        val version = profile.selectedVersion
        if (version == null) {
            heroVersion.text = c.getString(R.string.version_no_version)
            heroLoader.text = c.getString(R.string.gcl_home_no_version_hint)
            heroStatusText.text = c.getString(R.string.gcl_home_not_ready)
            heroDot.background = GclTheme.dot(c, 0x88FFFFFF.toInt(), 8)
            heroMeta.text = c.getString(R.string.gcl_home_no_version_hint)
            return
        }
        heroVersion.text = version
        heroStatusText.text = c.getString(R.string.gcl_home_ready)
        heroDot.background = GclTheme.dot(c, GclTheme.green(), 8)
        val setting = runCatching { profile.getVersionSetting(version) }.getOrNull()
        val java = setting?.java ?: "Auto"
        val mem = setting?.maxMemory ?: 0
        heroMeta.text = c.getString(R.string.gcl_home_meta, java, mem)
        scope?.launch {
            val summary = runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    val game = profile.repository.getGameVersion(version).orElse("")
                    val libs = StringBuilder(game.toString())
                    runCatching {
                        com.tungsten.fclcore.download.LibraryAnalyzer.analyze(
                            profile.repository.getResolvedPreservingPatchesVersion(version),
                            profile.repository.getGameVersion(version).orElse(null)
                        ).forEach { mark ->
                            val id = mark.libraryId
                            if (id == LibraryAnalyzer.LibraryType.MINECRAFT.patchId) return@forEach
                            val key = "install_installer_" + id.replace("-", "_")
                            if (hasStringId(this@GclHomeUI.ctx, key)) {
                                libs.append(" · ").append(getLocalizedText(this@GclHomeUI.ctx, key))
                                if (mark.libraryVersion != null) {
                                    libs.append(" ").append(mark.libraryVersion.toString().replace("(?i)$id".toRegex(), ""))
                                }
                            }
                        }
                    }
                    libs.toString()
                }
            }.getOrNull()
            if (summary != null && Profiles.getSelectedProfile().selectedVersion == version) {
                heroLoader.text = summary
            }
        }
    }

    private fun renderVersions(state: VersionListViewModel.UiState) {
        val c = ctx
        versionsCard.removeAllViews()
        val entries = state.entries
        if (entries.isEmpty()) {
            val tv = GclUi.text(
                c, c.getString(if (state.loading) R.string.gcl_home_versions_loading else R.string.gcl_home_versions_empty),
                14f, GclTheme.secondary(c)
            )
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, GclTheme.dp(c, 22), 0, GclTheme.dp(c, 22))
            versionsCard.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            val selected = Profiles.getSelectedProfile().selectedVersion
            val top = entries.take(3)
            top.forEachIndexed { index, entry ->
                if (index > 0) versionsCard.addView(GclUi.dividerInset(c, 64))
                val subtitle = buildString {
                    append(entry.libraries)
                    if (entry.modCount > 0) append(" · Mods:${entry.modCount}")
                }
                val row = GclUi.versionRow(c, entry.id, subtitle, entry.id == selected) {
                    Profiles.getSelectedProfile().selectedVersion = entry.id
                }
                row.setOnLongClickListener {
                    Versions.deleteVersion(c, Profiles.getSelectedProfile(), entry.id)
                    true
                }
                versionsCard.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
        val count = entries.size
        val profile = Profiles.getSelectedProfile()
        val mem = runCatching { profile.versionSetting.maxMemory }.getOrNull() ?: 0
        footer.text = c.getString(R.string.gcl_home_footer, count, mem)
        refreshHero()
    }

    private fun renderDownloads(tasks: List<DownloadTaskInfo>) {
        val c = ctx
        downloadsCard.removeAllViews()
        if (tasks.isEmpty()) {
            downloadsSection.visibility = View.GONE
            return
        }
        downloadsSection.visibility = View.VISIBLE
        tasks.take(4).forEachIndexed { index, info ->
            if (index > 0) downloadsCard.addView(GclUi.dividerInset(c, 64))
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(GclTheme.dp(c, 14), GclTheme.dp(c, 12), GclTheme.dp(c, 14), GclTheme.dp(c, 12))
                setOnClickListener { main?.openDownloadPanel() }
            }
            val tile = ImageView(c).apply {
                setBackground(GclTheme.iconTile(c, GclTheme.teal(), 38, 11f))
                setImageResource(com.tungsten.fcl.R.drawable.ic_gcl_download)
                GclTheme.tintIcon(this, 0xFFFFFFFF.toInt())
                val p = GclTheme.dp(c, 9)
                setPadding(p, p, p, p)
            }
            row.addView(tile, LinearLayout.LayoutParams(GclTheme.dp(c, 38), GclTheme.dp(c, 38)))
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = GclTheme.dp(c, 12)
                }
            }
            col.addView(GclUi.text(c, info.title, 15f, GclTheme.label(c), true))
            val pct = ((runCatching { info.task.progressProperty().get() }.getOrNull() ?: 0.0) * 100).roundToInt().coerceIn(0, 100)
            val sub = GclUi.text(c, "$pct%", 12f, GclTheme.secondary(c)).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 4)
                }
            }
            col.addView(sub)
            val bar = View(c).apply {
                background = GclTheme.rounded(GclTheme.blue(c), GclTheme.dp(c, 2f))
            }
            val track = android.widget.FrameLayout(c).apply {
                background = GclTheme.rounded(0x22FFFFFF, GclTheme.dp(c, 2f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(c, 4)).apply {
                    topMargin = GclTheme.dp(c, 7)
                }
            }
            track.addView(bar, android.widget.FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT))
            col.addView(track)
            track.post {
                val w = (track.width * pct / 100f).toInt()
                bar.layoutParams = android.widget.FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            row.addView(col)
            downloadsCard.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    /** 账号头像刷新（AccountListItem 外部调用走后门） */
    fun refreshSkin(account: Account?) {
        refreshAccount()
    }
}
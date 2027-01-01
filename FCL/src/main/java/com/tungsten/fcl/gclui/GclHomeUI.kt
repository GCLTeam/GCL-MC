package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * 「游戏」Tab（v17 首页）：全宽主视觉轮播（继续游玩 / 最近实例 / 最新快照）＋ 大标题与头像、
 * 「继续游玩」缩略图横排、「新版本」版本分组列表。全部数据取自真实实例与版本清单。
 */
class GclHomeUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var scroll: ScrollView
    private val main = Handler(Looper.getMainLooper())

    private data class Slide(val eyebrow: String, val title: String, val sub: String, val cta: String, val item: GclData.VersionItem, val img: Int)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        buildShell()
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun activity(): MainActivity? = c as? MainActivity

    private fun statusBarH(): Int = runCatching {
        val id = c.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) c.resources.getDimensionPixelSize(id) else dp(24)
    }.getOrDefault(dp(24))

    private fun buildShell() {
        scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            GclRouter.onPageScrolled(label(), y, 0)
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun label(): String = c.getString(R.string.gcl_tab_home)

    /** 兼容旧调用点（账户列表刷新皮肤）：首页使用品牌头像，无需刷新 */

    private fun reload() {
        val app = c.applicationContext
        Thread {
            runCatching { GclData.allVersions(app) }
            main.post {
                if (root.isAttachedToWindow || root.parent != null) render()
            }
        }.start()
        if (GclData.cachedManifest(app).isEmpty()) {
            Thread {
                runCatching { GclData.fetchManifest(app) }
                main.post { if (root.parent != null) render() }
            }.start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun render() {
        if (!::scroll.isInitialized) return
        val oldY = scroll.scrollY
        dotRows.clear()
        // 重建滚动内容
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.removeAllViews()
        scroll.addView(col)

        val installed = GclData.installedItems(c)
        val latest = GclData.latestSnapshot(c)
        val selectedId = runCatching { com.tungsten.fcl.setting.Profiles.getSelectedVersion() }.getOrNull()
        val ordered = ArrayList<GclData.VersionItem>()
        installed.firstOrNull { it.id == selectedId }?.let { ordered.add(it) }
        installed.forEach { if (ordered.none { o -> o.id == it.id }) ordered.add(it) }

        val slides = ArrayList<Slide>()
        val useInstalled = ordered.take(2)
        useInstalled.forEachIndexed { i, item ->
            val saveName = latestSaveName(item.id)
            slides.add(
                Slide(
                    eyebrow = if (i == 0) "继续游玩" else "最近实例",
                    title = saveName ?: item.displayTitle(),
                    sub = buildString {
                        append(item.displayTitle())
                        append(" · ").append(item.loader ?: "无模组")
                        if (item.lastPlayed > 0) append(" · 上次游玩 ").append(GclData.formatLastPlayed(item.lastPlayed))
                    },
                    cta = "继续游戏",
                    item = item,
                    img = if (i == 0) R.drawable.gcl_art_cherry else R.drawable.gcl_art_cover
                )
            )
        }
        latest?.let { item ->
            slides.add(
                Slide(
                    eyebrow = if (item.type == 1) "最新快照" else "最新正式版",
                    title = item.name,
                    sub = buildString {
                        append(item.typeLabel())
                        if (item.installed) append(" · 已安装") else append(" · 尚未安装")
                    },
                    cta = if (item.installed) "继续游戏" else "获取并启动",
                    item = item,
                    // GV1.0 修：原来固定用 hero3（Tricky Trials 1.21 字样图），不匹配 26.x 版本；改按版本号选通用图
                    img = GclData.artFor(item.id)
                )
            )
        }
        if (slides.isEmpty()) {
            slides.add(
                Slide(
                    eyebrow = "开始游玩",
                    title = "Minecraft",
                    sub = "暂无已安装版本，先去「版本」页获取一个",
                    cta = "打开版本",
                    item = GclData.VersionItem("", "Minecraft", 0, "", "", "", emptyList(), false, null, 0, 0, 0, 0, R.drawable.gcl_art_cherry),
                    img = R.drawable.gcl_art_cherry
                )
            )
        }

        // ---------------- 主视觉轮播 ----------------
        val heroH = statusBarH() + dp(436)
        val customBg = runCatching { GclHomeBg.drawable(c) }.getOrNull()
        val hero = FrameLayout(c).apply { setBackgroundColor(0xFF141416.toInt()) }
        val track = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val trackRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        track.addView(trackRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val screenW = c.resources.displayMetrics.widthPixels
        // U-09 修：显示宽度与实际视图宽度可能不一致（云手机/刘海屏），先按实测宽度铺齐每一张，
        // 避免第二张卡片露边、第一张被裁成只剩半截文字
        val slideViews = ArrayList<View>()
        val dotViews = ArrayList<View>()
        slides.forEachIndexed { index, s ->
            val slide = FrameLayout(c)
            val cover = ImageView(c).apply {
                setImageResource(s.img)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            // GV1.0.2：自定义首页大图（6 套官方背景 / 相册选图）优先于轮播自带配图
            customBg?.let { d -> cover.setImageDrawable(d) }
            slide.addView(cover, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            slide.addView(View(c).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x1F000000, 0x00000000, 0xD9000000.toInt()))
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val bot = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), 0, dp(20), dp(22))
            }
            bot.addView(GclKit.text(c, s.eyebrow, 13f, 0xCCFFFFFF.toInt(), 700))
            bot.addView(GclKit.text(c, s.title, 31f, Color.WHITE, 700, 2).apply {
                setPadding(0, dp(4), 0, 0)
                setShadowLayer(8f, 0f, dp(2).toFloat(), 0x8C000000.toInt())
            })
            bot.addView(GclKit.text(c, s.sub, 13.5f, 0xDBFFFFFF.toInt(), 400, 2).apply {
                setPadding(0, dp(5), 0, 0)
                setShadowLayer(6f, 0f, dp(1).toFloat(), 0x80000000.toInt())
            })
            val cta = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GclTheme.ripple(GclTheme.launchPill(c), 0x33000000)
                isClickable = true
                setPadding(dp(19), 0, dp(24), 0)
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    if (s.item.id.isBlank()) GclRouter.toast("暂无可用版本")
                    else GclRouter.openLaunch(s.item)
                }
            }
            cta.addView(GclKit.icon(c, R.drawable.ic_gcl_play, 17, Color.BLACK))
            cta.addView(GclKit.text(c, s.cta, 16f, Color.BLACK, 700).apply {
                setPadding(dp(8), 0, 0, 0)
            })
            bot.addView(cta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(50)).apply { topMargin = dp(16) })
            // 轮播圆点（GV1.0.1 修：每颗圆点放进固定宽度槽位里，激活点加宽不再把整排圆点挤得左右抖动；
            // 整排居中；只有一页时不显示圆点）
            if (slides.size > 1) {
                val dots = LinearLayout(c).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                slides.indices.forEach { i ->
                    val slot = FrameLayout(c)
                    val pill = View(c).apply {
                        background = GclTheme.rounded(if (i == index) Color.WHITE else 0x80FFFFFF.toInt(), dp(3).toFloat())
                    }
                    slot.addView(pill, FrameLayout.LayoutParams(if (i == index) dp(18) else dp(6), dp(6), Gravity.CENTER))
                    dots.addView(slot, LinearLayout.LayoutParams(dp(26), dp(16)))
                    if (i == index) dotViews.add(slot)
                }
                dotViews.clear()
                bot.addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(12)
                    gravity = Gravity.CENTER_HORIZONTAL
                })
                // 保存全部圆点行引用，用于滚动时刷新
                dotRows.add(dots)
            }
            slide.addView(bot, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
            trackRow.addView(slide, LinearLayout.LayoutParams(screenW, ViewGroup.LayoutParams.MATCH_PARENT))
            slideViews.add(slide)
        }
        track.post {
            val w = track.width
            if (w > 0 && w != screenW) {
                slideViews.forEach { v -> v.layoutParams = v.layoutParams.apply { width = w } }
                track.scrollTo(0, 0)
            }
        }
        hero.addView(track, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // 顶部大标题 + 头像
        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(dp(20), statusBarH() + dp(10), dp(20), 0)
            isClickable = false
        }
        top.addView(GclKit.text(c, label(), 34f, Color.WHITE, 700).apply {
            setShadowLayer(12f, 0f, dp(1).toFloat(), 0x99000000.toInt())
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // GV1.0 修：原来右上角头像用的是应用图标（gcl_icon），改成账户头像（账户名首字）
        val accName = runCatching { com.tungsten.fcl.setting.Accounts.getSelectedAccount()?.username }.getOrNull()
        val avatar = GclKit.accountAvatar(c, accName, 40).apply {
            isClickable = true
            setOnClickListener { activity()?.openTab(4) }
        }
        top.addView(avatar, LinearLayout.LayoutParams(dp(40), dp(40)).apply { gravity = Gravity.BOTTOM })
        // GV1.0.2：换首页大图（6 套官方背景 + 相册选图 + 恢复默认）
        val bgBtn = FrameLayout(c).apply {
            background = GclTheme.rounded(0x66000000, dp(18).toFloat())
            isClickable = true
            addView(GclKit.icon(c, R.drawable.ic_gcl_photo, 19, Color.WHITE), FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
            setOnClickListener { it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); pickHomeBg() }
        }
        top.addView(bgBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply {
            gravity = Gravity.BOTTOM
            marginEnd = dp(10)
        })
        hero.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, statusBarH() + dp(62), Gravity.TOP))
        track.setOnScrollChangeListener { _, x, _, _, _ ->
            val w = track.width.takeIf { it > 0 } ?: screenW
            val idx = ((x + w / 2) / w).coerceIn(0, slides.size - 1)
            updateDots(idx)
        }
        col.addView(hero, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heroH))

        // ---------------- 继续游玩 缩略图 ----------------
        col.addView(sectionTitle(c, "版本库") { activity()?.openTab(1) })
        val tmbs = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(2), dp(16), dp(8))
        }
        val thumbItems = ArrayList<GclData.VersionItem>()
        installed.take(5).forEach { thumbItems.add(it) }
        if (thumbItems.size < 5) {
            GclData.cachedManifest(c).filter { it.type == "release" }.forEach { rv ->
                if (thumbItems.size < 5 && thumbItems.none { it.id == rv.id }) thumbItems.add(GclData.itemOf(rv.id, rv))
            }
        }
        // GV1.0.1 修：缩略图与顶部轮播用同一张图（前两张固定 樱花 / 封面），其余从 6 张通用池里
        // 按版本号稳定取且整排去重——一排 5 张不再出现两张相同的樱花图，也不会贴 1.21 专属图
        val heroArts = HashMap<String, Int>()
        ordered.take(2).forEachIndexed { i, v ->
            heroArts[v.id] = if (i == 0) R.drawable.gcl_art_cherry else R.drawable.gcl_art_cover
        }
        val usedArts = HashSet<Int>()
        thumbItems.forEachIndexed { i, item ->
            val art = heroArts[item.id]?.also { usedArts.add(it) } ?: GclData.uniqueArtFor(item.id, usedArts)
            val colItem = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                setOnClickListener { GclRouter.openDetail(item.id) }
            }
            val img = ImageView(c).apply {
                setImageResource(art)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = GclTheme.roundedStroke(GclTheme.card(c), GclTheme.stroke(c), dp(1), dp(16).toFloat())
            }
            colItem.addView(img, LinearLayout.LayoutParams(dp(82), dp(82)))
            colItem.addView(GclKit.text(c, item.displayTitle(), 11.5f, GclTheme.secondary(c)).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(dp(82), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            tmbs.addView(colItem, LinearLayout.LayoutParams(dp(82), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) marginStart = dp(12)
            })
        }
        val tmbScroll = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(tmbs)
        }
        col.addView(tmbScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ---------------- 新版本 ----------------
        col.addView(sectionTitle(c, "新版本") { activity()?.openTab(1) })
        val grp = GclKit.group(c)
        val listItems = ArrayList<GclData.VersionItem>()
        installed.forEach { listItems.add(it) }
        GclData.cachedManifest(c).filter { it.type == "release" }.take(4).forEach { rv ->
            if (listItems.none { it.id == rv.id }) listItems.add(GclData.itemOf(rv.id, rv))
        }
        listItems.take(6).forEachIndexed { i, item ->
            if (i > 0) grp.addView(GclKit.divider(c, 70))
            grp.addView(GclKit.versionRow(c, item, GclData.rowSubtitle(item), onClick = {
                GclRouter.openDetail(item.id)
            }, onGet = {
                if (item.installed) GclRouter.openLaunch(item) else actOpenLaunch(item)
            }))
        }
        if (listItems.isEmpty()) {
            grp.addView(GclKit.text(c, "暂未读取到版本清单，可到「版本」页联网刷新", 15f, GclTheme.secondary(c), 400, 2).apply {
                setPadding(dp(16), dp(18), dp(16), dp(18))
            })
        }
        col.addView(grp)
        val foot = GclKit.text(c, "GCL ${GclData.currentVersionName(c)} · 非官方 Minecraft 启动器", 13f, GclTheme.tertiary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        }
        col.addView(foot)
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(110)))
        scroll.post { scroll.scrollTo(0, oldY) }
        GclGlass.requestRefresh()
    }

    private fun actOpenLaunch(item: GclData.VersionItem) {
        GclRouter.openLaunch(item)
    }

    /** GV1.0.2：首页大图选择（默认 / 官方背景 1–6 / 相册选图 / 恢复默认） */
    private fun pickHomeBg() {
        val items = ArrayList<String>()
        items.add("默认（跟随版本配图）")
        for (i in 1..GclHomeBg.presetRes.size) items.add("官方背景 $i")
        items.add("从相册选图…")
        val cur = GclHomeBg.value(c)
        val sel = when {
            cur.startsWith("preset:") -> (cur.removePrefix("preset:").toIntOrNull() ?: 1).coerceIn(1, 6)
            cur.startsWith("file:") -> 7
            else -> 0
        }
        GclDialog.list(c, "首页顶部大图", items, sel, "取消") { which ->
            when (which) {
                0 -> { GclHomeBg.reset(c); render(); GclRouter.toast("已恢复默认大图") }
                in 1..6 -> { GclHomeBg.set(c, "preset:$which"); render(); GclRouter.toast("已更换为官方背景 $which") }
                7 -> activity()?.pickHeroImage() ?: GclRouter.toast("当前无法打开相册")
            }
        }
    }

    private val dotRows = ArrayList<LinearLayout>()

    private fun updateDots(active: Int) {
        dotRows.forEach { dots ->
            for (i in 0 until dots.childCount) {
                val slot = dots.getChildAt(i) as? ViewGroup ?: continue
                val pill = slot.getChildAt(0) ?: continue
                val on = i == active
                pill.background = GclTheme.rounded(if (on) Color.WHITE else 0x80FFFFFF.toInt(), dp(3).toFloat())
                val lp = pill.layoutParams as? FrameLayout.LayoutParams ?: continue
                lp.width = if (on) dp(18) else dp(6)
                lp.gravity = Gravity.CENTER
                pill.layoutParams = lp
            }
        }
    }

    private fun latestSaveName(id: String): String? = runCatching {
        val dir = com.tungsten.fcl.setting.Profiles.getSelectedProfile()?.repository?.getRunDirectory(id) ?: return null
        val saves = java.io.File(dir, "saves").listFiles()?.filter { it.isDirectory }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        saves.firstOrNull()?.name
    }.getOrNull()

    private fun sectionTitle(ctx: Context, title: String, onAll: (() -> Unit)?): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(10))
        }
        row.addView(GclKit.text(ctx, title, 21f, GclTheme.label(ctx), 700), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (onAll != null) {
            row.addView(GclKit.text(ctx, "全部", 15f, GclTheme.secondary(ctx), 500).apply {
                isClickable = true
                setPadding(dp(8), dp(4), 0, dp(4))
                setOnClickListener { onAll() }
            })
        }
        return row
    }
}
package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.WebActivity
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * 「站点」Tab（v17 站点页）：大标题、副标题、搜索框、分类筛选条、
 * Modrinth 编辑精选大卡与 2 列站点卡。全部为真实可访问站点，经内置 WebActivity 打开。
 */
class GclSitesUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private data class Site(
        val title: String,
        val desc: String,
        val url: String,
        val category: String,
        val iconRes: Int
    )

    private val sites = listOf(
        Site("MC 百科", "中文模组资料库", "https://www.mcmod.cn", "资源", R.drawable.gcl_fav_mcmod),
        Site("BBSMC", "中文玩家社区", "https://bbsmc.net", "社区", R.drawable.gcl_fav_bbsmc),
        Site("Minecraft 官网", "官方资讯", "https://www.minecraft.net/zh-hans", "创作", R.drawable.gcl_fav_minecraft),
        Site("Modrinth", "模组与整合包", "https://modrinth.com", "资源", R.drawable.gcl_fav_modrinth)
    )
    private val categories = listOf("全部", "社区", "创作", "地图", "光影", "资源")

    private lateinit var root: FrameLayout
    private lateinit var listArea: LinearLayout
    private lateinit var chipsRow: LinearLayout
    private lateinit var empty: TextView
    private var category = "全部"
    private var query = ""
    private val chipViews = ArrayList<TextView>()

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        build()
        renderSites()
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun title(): String = c.getString(R.string.gcl_tab_sites)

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

        col.addView(GclKit.text(c, title(), 34f, GclTheme.label(c), 700).apply {
            setPadding(dp(20), dp(14), dp(20), 0)
        })
        col.addView(GclKit.text(c, "精选 Minecraft 创作者、社区、地图、光影与资源站点。", 14f, GclTheme.secondary(c), 400, 2).apply {
            setPadding(dp(20), dp(6), dp(20), 0)
        })

        // 搜索框（深灰填充）
        val (box, _) = GclKit.searchBox(c, "搜索站点", false) { q ->
            query = q.trim().lowercase()
            renderSites()
        }
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
            setMargins(dp(16), dp(12), dp(16), 0)
        })

        // 分类筛选条
        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        chipsRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }
        categories.forEach { cat ->
            val chip = TextView(c).apply {
                text = cat
                textSize = 14f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(dp(14), 0, dp(14), 0)
                isClickable = true
                setOnClickListener {
                    category = cat
                    paintChips()
                    renderSites()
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

        listArea = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listArea)

        empty = GclKit.text(c, "", 14f, GclTheme.secondary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
            visibility = View.GONE
        }
        col.addView(empty)
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(90)))
    }

    private fun paintChips() {
        categories.forEachIndexed { i, cat ->
            val on = cat == category
            val tv = chipViews[i]
            tv.text = cat
            tv.setTextColor(if (on) Color.BLACK else GclTheme.label(c))
            tv.typeface = GclTheme.typeface(if (on) 600 else 500)
            tv.background = GclTheme.rounded(if (on) Color.WHITE else 0x2E767680, dp(16).toFloat())
        }
    }

    @SuppressLint("SetTextI18n")
    private fun renderSites() {
        listArea.removeAllViews()
        val match = sites.filter { (category == "全部" || it.category == category) && (query.isEmpty() || it.title.lowercase().contains(query) || it.desc.lowercase().contains(query)) }
        val featuredShown = (category == "全部" || category == "资源") && (query.isEmpty() || "modrinth".contains(query) || "现代".contains(query))
        var any = featuredShown || match.isNotEmpty()
        if (featuredShown) listArea.addView(buildFeatured())
        if (match.isNotEmpty()) {
            var i = 0
            while (i < match.size) {
                val row = LinearLayout(c).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(16), dp(10), dp(16), 0)
                }
                for (j in 0..1) {
                    val site = match.getOrNull(i + j)
                    if (site != null) {
                        row.addView(buildSiteCard(site), LinearLayout.LayoutParams(0, dp(74), 1f).apply {
                            if (j == 0) marginEnd = dp(5) else marginStart = dp(5)
                        })
                    } else {
                        row.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                    }
                }
                listArea.addView(row)
                i += 2
            }
        }
        empty.text = if (query.isNotEmpty()) "没有找到与「$query」匹配的站点" else "该分类暂无收录站点"
        empty.visibility = if (any) View.GONE else View.VISIBLE
        GclGlass.requestRefresh()
    }

    private fun buildFeatured(): View {
        val card = FrameLayout(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(206)).apply {
                setMargins(dp(16), dp(8), dp(16), dp(2))
            }
            clipToOutline = true
            background = GclTheme.rounded(0xFF1C1C1E.toInt(), dp(26).toFloat())
            isClickable = true
            setOnClickListener { open("https://modrinth.com") }
        }
        card.addView(ImageView(c).apply {
            setImageResource(R.drawable.hero1)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        card.addView(View(c).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x33000000, 0x55000000, 0xD9000000.toInt()))
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val text = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val eyebrow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        eyebrow.addView(View(c).apply { background = GclTheme.dot(c, GclTheme.PRIMARY, 6) }, LinearLayout.LayoutParams(dp(6), dp(6)))
        eyebrow.addView(GclKit.text(c, "编辑精选 · 资源", 12.5f, 0xCCFFFFFF.toInt(), 700).apply { setPadding(dp(6), 0, 0, 0) })
        text.addView(eyebrow)
        text.addView(GclKit.text(c, "Modrinth", 26f, Color.WHITE, 700).apply { setPadding(0, dp(3), 0, 0) })
        text.addView(GclKit.text(c, "现代、开源的模组与整合包平台", 14f, 0xD9FFFFFF.toInt()).apply { setPadding(0, dp(2), 0, 0) })
        val pill = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.roundedStroke(0x33FFFFFF, 0x4DFFFFFF, dp(1), dp(15).toFloat())
            setPadding(dp(12), 0, dp(8), 0)
        }
        pill.addView(GclKit.text(c, "查看站点详情", 13f, Color.WHITE, 600))
        pill.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 13, Color.WHITE).apply { setPadding(dp(2), 0, 0, 0) })
        text.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply { topMargin = dp(10) })
        card.addView(text, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        return card
    }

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
}
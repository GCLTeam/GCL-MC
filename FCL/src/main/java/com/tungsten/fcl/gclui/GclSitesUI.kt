package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.WebActivity
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import java.util.Locale

/**
 * 站点大全（v5 概念）：Apple App Store 式卡片目录，全部为真实可访问站点，
 * 点击经内置 WebActivity 打开；支持关键词与分类筛选。
 */
class GclSitesUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private data class Site(
        val title: String,
        val desc: String,
        val url: String,
        val tags: List<String>,
        val category: String,
        val iconRes: Int?,
        val color: Int,
        val letter: String
    )

    private val sites = listOf(
        Site("爱发电", "连接创作者与玩家的原创内容支持平台，可赞助整合包作者与服务器主。", "https://afdian.com/",
            listOf("创作者", "内容支持", "原创"), "创作者", null, 0xFFFF6B81.toInt(), "爱"),
        Site("BBSMC", "Minecraft 中文社区论坛，分享、交流与讨论的家园。", "https://bbsmc.net/",
            listOf("社区", "论坛", "玩家交流"), "社区", R.drawable.gcl_fav_bbsmc, 0xFF5E5CE6.toInt(), "B"),
        Site("Planet Minecraft", "全球最大的 Minecraft 玩家社区，分享地图、皮肤、模组与更多。", "https://www.planetminecraft.com/",
            listOf("国际", "地图", "皮肤", "模组"), "社区", null, 0xFF64D2FF.toInt(), "P"),
        Site("MinecraftMaps", "海量 Minecraft 地图下载，从生存到创造，应有尽有。", "https://www.minecraftmaps.com/",
            listOf("地图", "存档", "创造"), "地图", null, 0xFF30D158.toInt(), "M"),
        Site("MC百科", "专注 Minecraft 模组资料的中文百科，查合成、玩法与教程。", "https://www.mcmod.cn/",
            listOf("百科", "模组", "教程"), "百科", R.drawable.gcl_fav_mcmod, 0xFF0A84FF.toInt(), "M"),
        Site("Modrinth", "现代、开源的 Minecraft 模组平台，快速、轻量、开发者友好。", "https://modrinth.com/",
            listOf("模组", "整合包", "开源", "国际"), "模组", R.drawable.gcl_fav_modrinth, 0xFF30D158.toInt(), "M"),
        Site("CurseForge", "全球知名的 Minecraft 模组平台，海量模组、整合包与资源。", "https://www.curseforge.com/minecraft",
            listOf("模组", "整合包", "资源", "国际"), "模组", null, 0xFFFF9F0A.toInt(), "C"),
        Site("Minecraft Wiki", "最权威的 Minecraft 百科，游戏机制、方块、物品与更多。", "https://minecraft.wiki/",
            listOf("百科", "教程", "机制"), "百科", R.drawable.gcl_fav_minecraft, 0xFF8E8E93.toInt(), "M"),
        Site("Minecraft 官网", "Minecraft 官方站点：版本资讯、游戏介绍与官方商店。", "https://www.minecraft.net/zh-hans",
            listOf("官方", "资讯", "国际"), "社区", R.drawable.gcl_fav_minecraft, 0xFF30D158.toInt(), "M"),
    )

    private lateinit var root: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var grid: LinearLayout
    private lateinit var featuredWrap: FrameLayout
    private lateinit var empty: TextView
    private lateinit var search: EditText
    private lateinit var chipsRow: LinearLayout
    private val categories = listOf("全部", "创作者", "社区", "地图", "模组", "百科")
    private var currentCategory = 0
    private var query = ""
    private var revealed = false

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun dpf(v: Float): Float = GclTheme.dp(c, v)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        buildHeaderAndBody()
        render()
    }

    private fun buildHeaderAndBody() {
        scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 大标题 + 副标题
        col.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_sites_title), 34f, GclTheme.label(c), 800)
            setPadding(dp(20), dp(18), dp(20), 0)
        })
        col.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_sites_sub), 14f, GclTheme.secondary(c), 400)
            setPadding(dp(20), dp(8), dp(20), 0)
            maxLines = 2
        })

        // 搜索框
        val field = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.roundedStroke(GclTheme.grouped(c), GclTheme.stroke(c), dp(1), dpf(24f))
            setPadding(dp(14), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply {
                setMargins(dp(16), dp(16), dp(16), 0)
            }
        }
        field.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_search)
            GclTheme.tintIcon(this, GclTheme.secondary(c))
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        })
        search = EditText(c).apply {
            hint = c.getString(R.string.gcl_sites_search_hint)
            setHintTextColor(GclTheme.tertiary(c))
            setTextColor(GclTheme.label(c))
            textSize = 15f
            background = null
            isSingleLine = true
            includeFontPadding = false
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(8) }
        }
        GclUi.searchIme(search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim().orEmpty()
                render()
            }
        })
        field.addView(search)
        col.addView(field)

        // 分类胶囊
        val chipScroll = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        chipsRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        chipScroll.addView(chipsRow)
        col.addView(chipScroll)
        renderChips()

        // 精选大卡容器
        featuredWrap = FrameLayout(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(16), dp(16), 0)
            }
        }
        col.addView(featuredWrap)

        // 网格
        grid = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(11), dp(12), dp(11), 0)
            }
        }
        col.addView(grid)

        empty = GclUi.text(c, c.getString(R.string.gcl_sites_empty), 14f, GclTheme.secondary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(48), 0, dp(120))
            visibility = View.GONE
        }
        col.addView(empty)
        col.addView(View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(118)) })
    }

    private fun renderChips() {
        chipsRow.removeAllViews()
        categories.forEachIndexed { index, name ->
            val selected = index == currentCategory
            val chip = TextView(c).apply {
                GclTheme.setText(this, name, 13.5f, if (selected) Color.WHITE else GclTheme.secondary(c), if (selected) 600 else 500)
                background = if (selected) GclTheme.pill(GclTheme.blue(c)) else GclTheme.pill(GclTheme.grouped(c))
                setPadding(dp(14), dp(8), dp(14), dp(8))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
            }
            GclMotion.press(chip)
            GclMotion.tap(chip) {
                currentCategory = index
                renderChips()
                render()
            }
            chipsRow.addView(chip)
        }
    }

    private fun matches(site: Site): Boolean {
        val catOk = currentCategory == 0 || site.category == categories[currentCategory]
        if (!catOk) return false
        if (query.isEmpty()) return true
        val q = query.lowercase(Locale.getDefault())
        return site.title.lowercase(Locale.getDefault()).contains(q) ||
            site.desc.lowercase(Locale.getDefault()).contains(q) ||
            site.tags.any { it.lowercase(Locale.getDefault()).contains(q) }
    }

    @SuppressLint("SetTextI18n")
    private fun render() {
        if (!::grid.isInitialized) return
        val list = sites.filter { matches(it) }
        featuredWrap.removeAllViews()
        val showFeatured = currentCategory == 0 && query.isEmpty()
        featuredWrap.visibility = if (showFeatured) View.VISIBLE else View.GONE
        if (showFeatured) {
            val card = buildFeaturedCard(sites.first())
            featuredWrap.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(168)))
            if (!revealed) GclMotion.springIn(card, 30, 16f)
        }
        grid.removeAllViews()
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        if (list.isEmpty()) return
        val visible = if (showFeatured) list.drop(1) else list
        var i = 0
        var rowIndex = 0
        while (i < visible.size) {
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val left = buildSiteCard(visible[i])
            row.addView(left, LinearLayout.LayoutParams(0, dp(170), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
            if (i + 1 < visible.size) {
                val right = buildSiteCard(visible[i + 1])
                row.addView(right, LinearLayout.LayoutParams(0, dp(170), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
            } else {
                row.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
            }
            if (!revealed) {
                GclMotion.springIn(left, 60L + rowIndex * 45L, 16f, 0.97f)
                if (i + 1 < visible.size) GclMotion.springIn(row.getChildAt(1), 60L + rowIndex * 45L + 30L, 16f, 0.97f)
            }
            grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            i += 2; rowIndex++
        }
        revealed = true
    }

    private fun iconView(site: Site, sizeDp: Int): FrameLayout {
        val box = FrameLayout(c).apply {
            background = GclTheme.rounded(site.color, dpf(sizeDp * 0.24f))
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
        if (site.iconRes != null) {
            box.addView(ImageView(c).apply {
                setImageResource(site.iconRes)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(4), dp(4), dp(4), dp(4))
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            })
        } else {
            box.addView(TextView(c).apply {
                text = site.letter
                setTextColor(Color.WHITE)
                textSize = (sizeDp * 0.44f).toFloat()
                typeface = GclTheme.typeface(800)
                includeFontPadding = false
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            })
        }
        return box
    }

    private fun tagPill(text: String): TextView = TextView(c).apply {
        GclTheme.setText(this, text, 10.5f, GclTheme.secondary(c), 500)
        background = GclTheme.pill(GclTheme.withAlpha(GclTheme.secondary(c), 26))
        setPadding(dp(7), dp(3), dp(7), dp(3))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(5); topMargin = dp(5)
        }
    }

    private fun buildFeaturedCard(site: Site): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.roundedStroke(GclTheme.grouped(c), GclTheme.stroke(c), dp(1), dpf(26f))
            clipToOutline = true
            setPadding(dp(16), dp(16), dp(14), dp(16))
            isClickable = true
        }
        card.addView(iconView(site, 58))
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14); marginEnd = dp(8)
            }
        }
        col.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_sites_editor), 10.5f, GclTheme.blue(c), 700)
            letterSpacing = 0.08f
        })
        col.addView(TextView(c).apply {
            GclTheme.setText(this, site.title, 20f, GclTheme.label(c), 700)
            setPadding(0, dp(4), 0, 0)
        })
        col.addView(TextView(c).apply {
            GclTheme.setText(this, site.desc, 12.5f, GclTheme.secondary(c), 400)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        })
        // 因卡片高度固定，精选卡内只放一行标签
        val tags = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        site.tags.take(3).forEach { tags.addView(tagPill(it)) }
        col.addView(tags)
        card.addView(col)
        card.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_arrow_up_right)
            GclTheme.tintIcon(this, Color.WHITE)
            background = GclTheme.pill(GclTheme.blue(c))
            val p = dp(10)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        })
        GclMotion.press(card)
        GclMotion.tap(card) { open(site) }
        return card
    }

    private fun buildSiteCard(site: Site): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.roundedStroke(GclTheme.grouped(c), GclTheme.stroke(c), dp(1), dpf(22f))
            clipToOutline = true
            setPadding(dp(13), dp(13), dp(13), dp(11))
            isClickable = true
        }
        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iconBox = iconView(site, 40)
        top.addView(iconBox)
        top.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_arrow_up_right)
            GclTheme.tintIcon(this, GclTheme.secondary(c))
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(6) }
        })
        card.addView(top)
        card.addView(TextView(c).apply {
            GclTheme.setText(this, site.title, 15.5f, GclTheme.label(c), 700)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(10), 0, 0)
        })
        card.addView(TextView(c).apply {
            GclTheme.setText(this, site.desc, 11.5f, GclTheme.secondary(c), 400)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        val tags = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        site.tags.take(2).forEach { tags.addView(tagPill(it)) }
        card.addView(tags)
        GclMotion.press(card)
        GclMotion.tap(card) { open(site) }
        return card
    }

    private fun open(site: Site) {
        val intent = Intent(c, WebActivity::class.java).apply {
            putExtra("url", site.url)
        }
        c.startActivity(intent)
    }
}

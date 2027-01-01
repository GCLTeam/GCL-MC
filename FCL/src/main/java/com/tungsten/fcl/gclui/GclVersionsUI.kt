package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

private fun dpi(context: Context, v: Float): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

/**
 * 「版本」Tab（v17 版本页）：大标题＋新建实例圆钮、副标题、玻璃搜索框、
 * 四段分段控件（正式版 / 快照 / 经典版 / 整合包）与版本分组列表。
 * 已安装实例来自 Profiles 仓库，其余来自 Mojang 清单缓存（后台联网刷新）。
 */
class GclVersionsUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var listWrap: LinearLayout
    private var seg: GclSegmented? = null
    private val main = Handler(Looper.getMainLooper())
    private var filter = 0
    private var query = ""
    private var all: List<GclData.VersionItem> = emptyList()

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        build()
        reload(false)
    }

    override fun onResume() {
        super.onResume()
        reload(false)
    }

    private val c: Context get() = getContext()
    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun build() {
        scroll = ScrollView(c).apply {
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

        // 大标题 + 新建实例圆钮
        val titleRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), 0)
        }
        titleRow.addView(GclKit.text(c, title(), 34f, GclTheme.label(c), 700), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val plus = GclGlassIconButton(c).apply {
            setIcon(R.drawable.ic_gcl_plus, GclTheme.label(c))
            setOnClickListener {
                // GV1.0.1：加号改开「全版本列表」（在那里搜索并进入新版安装页），不再进旧 FCL 下载页
                GclRouter.openVanilla()
            }
        }
        titleRow.addView(plus, LinearLayout.LayoutParams(dp(36), dp(36)))
        col.addView(titleRow)
        col.addView(GclKit.text(c, "选择 Minecraft 版本，直接安装或创建独立实例。", 14f, GclTheme.secondary(c), 400, 2).apply {
            setPadding(dp(20), dp(6), dp(20), 0)
        })

        // 玻璃搜索框
        val (box, _) = GclKit.searchBox(c, "搜索版本、快照或整合包", true) { q ->
            query = q.trim().lowercase()
            renderList()
        }
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply {
            setMargins(dp(16), dp(12), dp(16), 0)
        })

        // 分段控件
        val seg = GclSegmented(c, arrayOf("正式版", "快照", "经典版", "整合包"), 0) { i ->
            filter = i
            renderList()
        }
        this.seg = seg
        col.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)).apply {
            setMargins(dp(16), dp(12), dp(16), dp(8))
        })

        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(90)))
    }

    private fun title(): String = c.getString(R.string.gcl_tab_versions)

    /** 兼容旧调用点（AddProfileDialog / ProfileListAdapter）：新增实例后刷新版本列表 */
    fun refreshProfile() {
        reload(true)
    }

    private fun reload(fetch: Boolean) {
        val app = c.applicationContext
        Thread {
            // U-08 修：先从磁盘刷新版本仓库（新装的版本刚落地时内存清单还没它），再读已安装列表
            runCatching { Profiles.getSelectedProfile()?.repository?.refreshVersions() }
            val cached = runCatching { GclData.cachedManifest(app) }.getOrDefault(emptyList())
            val initial = runCatching { GclData.allVersions(app) }.getOrDefault(emptyList())
            main.post { all = initial; renderList() }
            if (fetch || cached.isEmpty()) {
                runCatching { GclData.fetchManifest(app) }
                val fresh = runCatching { GclData.allVersions(app) }.getOrDefault(initial)
                main.post { all = fresh; renderList() }
            }
        }.start()
    }

    @SuppressLint("SetTextI18n")
    private fun renderList() {
        if (!::listWrap.isInitialized) return
        listWrap.removeAllViews()
        val items = all.filter { it.type == filter }.filter {
            query.isEmpty() || it.id.lowercase().contains(query) || it.name.lowercase().contains(query) || it.displayTitle().lowercase().contains(query)
        }.sortedWith(compareByDescending<GclData.VersionItem> { it.installed }.thenByDescending { it.date })
        if (items.isEmpty()) {
            listWrap.addView(GclKit.text(c, if (query.isEmpty()) "该分类暂无版本" else "没有找到与「$query」匹配的版本", 14f, GclTheme.secondary(c)).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(30), dp(16), dp(30))
            })
            GclGlass.requestRefresh()
            return
        }
        val grp = GclKit.group(c)
        items.forEachIndexed { i, item ->
            if (i > 0) grp.addView(GclKit.divider(c, 70))
            grp.addView(GclKit.versionRow(c, item, GclData.rowSubtitle(item), onClick = {
                GclRouter.openDetail(item.id)
            }, onGet = {
                GclRouter.openLaunch(item)
            }))
        }
        listWrap.addView(grp)
        val count = GclKit.text(c, "共 ${items.size} 个版本 · ${GclData.TYPE_LABEL.getOrElse(filter) { "" }}", 13f, GclTheme.secondary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        listWrap.addView(count)
        GclGlass.requestRefresh()
    }
}

/** v17 分段控件（.seg）：半透明轨道 + 白色滑块，四段等宽 */
class GclSegmented @JvmOverloads constructor(
    context: Context,
    private val labels: Array<String>,
    initial: Int = 0,
    private val onChange: ((Int) -> Unit)? = null
) : FrameLayout(context) {

    private var selected = initial
    private val thumb: View
    private val texts = ArrayList<TextView>()

    init {
        background = GclTheme.rounded(GclTheme.fill(context), dpi(context, 10f).toFloat())
        clipToOutline = true
        setPadding(dpi(context, 2f), dpi(context, 2f), dpi(context, 2f), dpi(context, 2f))
        // GV1.0 修：原来给滑块加了 elevation，Android 按 Z 轴绘制会把后加的文字层整个盖住，
        // 深色下选中段只剩一个没有字的白块。滑块在文字层之下（先 addView），不要 elevation。
        thumb = View(context).apply {
            background = GclTheme.rounded(0xFFFFFFFF.toInt(), dpi(context, 8f).toFloat())
        }
        addView(thumb, LayoutParams(0, LayoutParams.MATCH_PARENT))
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        labels.forEachIndexed { i, s ->
            val tv = TextView(context).apply {
                text = s
                textSize = 14f
                gravity = Gravity.CENTER
                includeFontPadding = false
                isClickable = true
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    select(i, true)
                }
            }
            texts.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        addView(row)
        paint()
    }

    fun select(index: Int, notify: Boolean) {
        if (index == selected) return
        selected = index
        paint()
        if (notify) onChange?.invoke(index)
    }

    private fun paint() {
        texts.forEachIndexed { i, tv ->
            val on = i == selected
            tv.setTextColor(if (on) Color.BLACK else GclTheme.secondary(context))
            tv.typeface = GclTheme.typeface(if (on) 600 else 500)
        }
        val t = thumb
        val w = (width - paddingLeft - paddingRight) / labels.size.toFloat()
        val lp = t.layoutParams as LayoutParams
        lp.width = w.toInt()
        lp.leftMargin = paddingLeft + (w * selected).toInt()
        t.layoutParams = lp
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        paint()
    }
}
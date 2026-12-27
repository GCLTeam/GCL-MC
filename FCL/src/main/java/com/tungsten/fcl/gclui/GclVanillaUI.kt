package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.mio.util.openLink
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.gclui.GclV16.RemoteVer
import com.tungsten.fcl.ui.UIManager
import com.tungsten.fcl.ui.download.version.VersionInstallInfoPage
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import com.tungsten.fcllibrary.component.ui.FCLPage
import java.util.concurrent.Executors

/**
 * GCL 1.6.0「全版本列表」页（仿 PCL）：Mojang 全量版本清单（正式 / 快照 / 远古），
 * 搜索筛选、缓存离线可看；未安装的条目走安装页，已在本地的条目直接显示「启动」并立即启动；另设 Horizon 外部项目卡片。
 */
class GclVanillaUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var listCol: LinearLayout
    private lateinit var search: EditText
    private lateinit var countText: TextView
    private lateinit var filterRow: LinearLayout
    private var all: List<RemoteVer> = emptyList()
    private var filter = "all"
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val c: Context get() = getContext()
    private val act: MainActivity? get() = getActivity() as? MainActivity
    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        val scroll = ScrollView(c).apply {
            isFillViewport = true; clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), 0)
        }
        top.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            scaleX = -1f
            GclTheme.tintIcon(this, GclTheme.secondary(c))
            setOnClickListener { if (!GclRouter.pop()) act?.backToPreviousTab() }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        })
        top.addView(GclUi.text(c, "全版本", 32f, GclTheme.label(c), true))
        col.addView(top)
        col.addView(GclUi.text(c, "《我的世界》全量版本清单：正式版、快照版、远古版；点条目进入安装页。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0); maxLines = 2
        })

        // 搜索框
        search = EditText(c).apply {
            hint = "搜索版本号，如 1.20.1"
            GclUi.searchIme(this)
            setSingleLine(true)
            textSize = 15f
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GclTheme.roundedStroke(GclTheme.card(c), GclTheme.stroke(c), dp(1), dp(14).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(12), dp(16), dp(4))
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = render()
            })
        }
        col.addView(search)

        // 类型筛选
        filterRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(8), dp(16), dp(0))
        }
        col.addView(filterRow)
        renderFilters()

        countText = GclUi.text(c, "正在读取版本清单…", 12f, GclTheme.tertiary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), dp(2)); maxLines = 2
        }
        col.addView(countText)

        // Horizon 外部项目卡片
        val horizon = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.groupedBg(c, 18f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { runCatching { openLink(c, "https://playhorizon.dev/") } }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(8), dp(16), dp(2))
            }
        }
        horizon.addView(GclUi.text(c, "Horizon（外部项目）", 15.5f, GclTheme.label(c), true))
        horizon.addView(GclUi.text(c, "Minecraft 的 Rust 重写版，独立于 Java 版：此处仅作展示与跳转，不由 GCL 下载或启动。", 12f, GclTheme.secondary(c)).apply {
            setPadding(0, dp(4), 0, 0); maxLines = 2
        })
        col.addView(horizon)

        listCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(120))
        }
        col.addView(listCol)

        // 先读缓存，再联网刷新
        val cached = GclV16.cachedManifest(c)
        if (cached != null) {
            all = cached
            render()
        }
        executor.execute {
            val fresh = GclV16.fetchManifest(c)
            main.post {
                if (fresh != null) {
                    all = fresh
                    render()
                    Toast.makeText(c, "版本清单已更新（${fresh.size} 个版本）", Toast.LENGTH_SHORT).show()
                } else if (all.isEmpty()) {
                    countText.text = "离线且无缓存：联网后再试一次。"
                }
            }
        }
    }

    private fun renderFilters() {
        filterRow.removeAllViews()
        val items = listOf("all" to "全部", "release" to "正式", "snapshot" to "快照", "old" to "远古")
        for ((key, label) in items) {
            val sel = filter == key
            val tv = TextView(c).apply {
                text = label; textSize = 13f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) Color.WHITE else GclTheme.label(c))
                includeFontPadding = false
                background = GclTheme.rounded(if (sel) GclTheme.blue(c) else GclTheme.cardHi(c), dp(15).toFloat())
                setPadding(dp(14), dp(7), dp(14), dp(7))
                setOnClickListener {
                    filter = key
                    renderFilters()
                    render()
                }
            }
            filterRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
    }

    private fun typeLabel(type: String): String = when (type) {
        "release" -> "正式版"
        "snapshot" -> "快照"
        "old_beta" -> "远古 β"
        "old_alpha" -> "远古 α"
        else -> type
    }

    private fun render() {
        if (!::listCol.isInitialized) return
        listCol.removeAllViews()
        if (all.isEmpty()) {
            countText.text = "正在读取版本清单…"
            return
        }
        val q = search.text?.toString()?.trim()?.lowercase().orEmpty()
        val filtered = all.filter { v ->
            val okType = when (filter) {
                "all" -> true
                "release" -> v.type == "release"
                "snapshot" -> v.type == "snapshot"
                "old" -> v.type.startsWith("old")
                else -> true
            }
            okType && (q.isEmpty() || v.id.lowercase().contains(q))
        }
        val show = filtered.take(200)
        countText.text = "共 ${all.size} 个版本，筛选后 ${filtered.size} 个" + if (filtered.size > show.size) "（仅显示前 200 条，输入关键词缩小范围）" else ""
        val installed = runCatching {
            com.tungsten.fcl.setting.Profiles.getSelectedProfile()?.repository?.getVersions()?.toList()?.toSet() ?: emptySet<String>()
        }.getOrDefault(emptySet())
        for (v in show) {
            val hasLocal = installed.contains(v.id)
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = GclTheme.groupedBg(c, 16f)
                setPadding(dp(14), dp(10), dp(12), dp(10))
                isClickable = true
                setOnClickListener { if (hasLocal) launchLocal(v) else openInstall(v) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            val tcol = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            tcol.addView(GclUi.text(c, v.id, 15f, GclTheme.label(c), true))
            tcol.addView(GclUi.text(c, typeLabel(v.type) + " · " + v.releaseTime.take(10), 12f, GclTheme.secondary(c)).apply {
                setPadding(0, dp(3), 0, 0)
            })
            row.addView(tcol)
            row.addView(GclUi.text(c, if (hasLocal) "启动" else "安装", 13f, GclTheme.blue(c), true).apply { setPadding(dp(10), dp(6), dp(2), dp(6)) })
            listCol.addView(row)
        }
    }

    private fun launchLocal(v: RemoteVer) {
        val m = act
        if (m == null) { openInstall(v); return }
        Toast.makeText(c, "正在启动 ${v.id}", Toast.LENGTH_SHORT).show()
        runCatching { m.launchVersionById(v.id) }.onFailure {
            Toast.makeText(c, "启动失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openInstall(v: RemoteVer) {
        // GV1.0.1：改走新版深色安装页推入层，不再进旧 FCL 安装页
        if (GclRouter.openInstall(v.id)) return
        runCatching {
            val page = VersionInstallInfoPage(c, FCLPage.PAGE_ID_TEMP, v.id)
            UIManager.instance.downloadUI.showTempPage(page)
        }.onFailure {
            Toast.makeText(c, "打不开安装页：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }


}
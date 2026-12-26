package com.tungsten.fcl.gclui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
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
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.gclui.GclV16.Loader
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * GCL 1.6.0「版本与模组」页：
 * 1. 本地版本：自定义显示别名、一键选用为当前版本、自动识别 Forge / Fabric / Quilt / NeoForge；
 * 2. 模组工程生成：填名称 / 版本号 / 介绍，选加载器，生成示例源码＋构建脚本（已有则覆盖）。
 */
class GclExtrasUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var versionList: LinearLayout
    private lateinit var aliasState: TextView

    private val c: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity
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
            setOnClickListener { if (!GclRouter.pop()) main?.backToPreviousTab() }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        })
        top.addView(GclUi.text(c, "版本与模组", 32f, GclTheme.label(c), true))
        col.addView(top)
        col.addView(GclUi.text(c, "给本地版本起别名、选用版本；按四个加载器生成自定义模组工程。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0); maxLines = 2
        })

        col.addView(sectionTitle("本地版本与加载器"))
        aliasState = GclUi.text(c, "", 12f, GclTheme.tertiary(c)).apply {
            setPadding(dp(20), dp(2), dp(20), dp(4)); maxLines = 3
        }
        col.addView(aliasState)
        versionList = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), 0)
        }
        col.addView(versionList)

        col.addView(sectionTitle("模组工程生成"))
        col.addView(GclUi.text(c, "示例源码＋构建脚本，名称、版本号、介绍由你填，已有同名工程直接覆盖。", 12.5f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(2), dp(20), dp(8)); maxLines = 2
        })
        col.addView(btn("新建模组工程", GclTheme.green()) { openModDialog() }.apply {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(16), dp(0), dp(16), dp(24)); layoutParams = lp
        })

        col.addView(View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(112)) })
        refreshVersions()
    }

    private fun sectionTitle(t: String) = GclUi.text(c, t, 13f, GclTheme.secondary(c), true).apply {
        setPadding(dp(32), dp(22), dp(20), dp(6))
    }

    private fun btn(label: String, color: Int, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = label; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.rounded(color, dp(16).toFloat())
            setPadding(dp(16), dp(13), dp(16), dp(13))
            setOnClickListener { onClick() }
        }

    private fun refreshVersions() {
        versionList.removeAllViews()
        val profile = Profiles.getSelectedProfile()
        val versions = runCatching { profile?.repository?.getVersions()?.toList() ?: emptyList() }.getOrDefault(emptyList())
        aliasState.text = "已选版本：${profile?.selectedVersion ?: "未选择"}　共 ${versions.size} 个本地版本"
        if (versions.isEmpty()) {
            versionList.addView(GclUi.text(c, "没有找到本地版本，请先下载或导入一个版本。", 14f, GclTheme.secondary(c)).apply { setPadding(dp(4), dp(10), 0, dp(10)) })
            return
        }
        for (v in versions) {
            val id = v.id
            val alias = GclV17.alias(c, id)
            val loader = GclV17.loaderKey(c, id)
            val selected = profile?.selectedVersion == id
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                background = GclTheme.groupedBg(c, 18f)
                setPadding(dp(14), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            val line1 = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line1.addView(GclUi.text(c, alias ?: id, 15.5f, GclTheme.label(c), true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val tag = loader ?: "原版"
            line1.addView(GclUi.text(c, tag, 12f, if (loader != null) GclTheme.blue(c) else GclTheme.secondary(c), true))
            row.addView(line1)
            val sub = buildString {
                if (alias != null) append("原名：$id · ")
                append(if (selected) "当前选中" else "未选用")
            }
            row.addView(GclUi.text(c, sub, 12f, if (selected) GclTheme.green() else GclTheme.secondary(c)).apply {
                setPadding(0, dp(4), 0, dp(8))
            })
            val ops = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
            ops.addView(smallBtn("重命名", GclTheme.blue(c)) { openAliasDialog(id, alias) })
            ops.addView(smallBtn("设为当前", GclTheme.green()) {
                runCatching { profile?.selectedVersion = id }
                refreshVersions()
                Toast.makeText(c, "已选用：${alias ?: id}", Toast.LENGTH_SHORT).show()
            })
            row.addView(ops)
            versionList.addView(row)
        }
    }

    private fun smallBtn(label: String, color: Int, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = label; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(color); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.roundedStroke(GclTheme.withAlpha(color, 0x22), GclTheme.withAlpha(color, 0x66), dp(1), dp(13).toFloat())
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) }
        }

    private fun openAliasDialog(versionId: String, current: String?) {
        val input = EditText(c).apply {
            setText(current ?: "")
            hint = "输入显示别名（留空可清除）"
            setSingleLine(true)
        }
        val wrap = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(0))
        }
        wrap.addView(GclUi.text(c, "版本 $versionId 的显示别名", 13f, GclTheme.secondary(c)).apply { setPadding(0, 0, 0, dp(8)) })
        wrap.addView(input)
        AlertDialog.Builder(c).setView(wrap)
            .setPositiveButton("保存") { _, _ ->
                GclV17.setAlias(c, versionId, input.text.toString())
                refreshVersions()
            }
            .setNeutralButton("清除别名") { _, _ ->
                GclV17.setAlias(c, versionId, null)
                refreshVersions()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun openModDialog() {
        val nameEt = EditText(c).apply { hint = "模组名称（如：我的第一个模组）"; setSingleLine(true) }
        val idEt = EditText(c).apply { hint = "模组 ID（小写字母/数字/下划线）"; setSingleLine(true) }
        val verEt = EditText(c).apply { hint = "版本号（如 1.0.0）"; setSingleLine(true) }
        val descEt = EditText(c).apply { hint = "模组介绍"; setSingleLine(true) }
        val wrap = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(0))
        }
        var loader = Loader.FABRIC
        val chips = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        val chipViews = mutableListOf<TextView>()
        fun renderChips() {
            chipViews.forEachIndexed { i, tv ->
                val sel = Loader.values()[i] == loader
                tv.setTextColor(if (sel) Color.WHITE else GclTheme.label(c))
                tv.background = GclTheme.rounded(if (sel) GclTheme.blue(c) else GclTheme.cardHi(c), dp(15).toFloat())
            }
        }
        for (l in Loader.values()) {
            val tv = TextView(c).apply {
                text = l.title; textSize = 13f; includeFontPadding = false; gravity = Gravity.CENTER
                setPadding(dp(10), dp(7), dp(10), dp(7))
                setOnClickListener { loader = l; renderChips() }
            }
            chipViews.add(tv)
            chips.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        }
        renderChips()
        wrap.addView(GclUi.text(c, "加载器", 13f, GclTheme.secondary(c)).apply { setPadding(0, 0, 0, dp(6)) })
        wrap.addView(chips)
        wrap.addView(GclUi.text(c, "名称", 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(12), 0, dp(2)) })
        wrap.addView(nameEt)
        wrap.addView(GclUi.text(c, "ID", 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(10), 0, dp(2)) })
        wrap.addView(idEt)
        wrap.addView(GclUi.text(c, "版本号", 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(10), 0, dp(2)) })
        wrap.addView(verEt)
        wrap.addView(GclUi.text(c, "介绍", 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(10), 0, dp(2)) })
        wrap.addView(descEt)
        AlertDialog.Builder(c).setView(wrap)
            .setPositiveButton("生成") { _, _ ->
                val name = nameEt.text.toString().trim().ifBlank { "GCL 自定义模组" }
                val id = idEt.text.toString().trim()
                val ver = verEt.text.toString().trim().ifBlank { "1.0.0" }
                val desc = descEt.text.toString().trim().ifBlank { "由 GCL 生成的示例模组" }
                val dir = GclV16.generateMod(c, loader, name, id, ver, desc)
                Toast.makeText(c, "已生成${loader.title}工程：${dir.absolutePath}（已有同名工程已覆盖）", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
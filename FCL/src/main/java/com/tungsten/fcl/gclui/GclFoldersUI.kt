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
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * GCL 1.7.0「文件夹管理」页：
 * 列出 GCL 配置目录与游戏目录下的顶层项，逐项标注 可改 / 有风险 / 勿动 与原因；
 * 支持给文件/文件夹写备注（备注在前、原名在括号）与改名（原名记入备注）。
 * 「勿动」项任何编辑前先弹红色警告并二次确认。
 */
class GclFoldersUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private var query: String = ""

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
            setOnClickListener { if (!GclRouter.pop()) main?.openSettingsV17() }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        })
        top.addView(GclUi.text(c, "文件夹管理", 32f, GclTheme.label(c), true))
        col.addView(top)
        col.addView(GclUi.text(c, "可改：随便动；有风险：改前先备份；勿动：动了会坏。备注写在名字前，括号里是原名。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
        })
        summary = GclUi.text(c, "", 12f, GclTheme.tertiary(c)).apply { setPadding(dp(20), dp(8), dp(20), dp(0)) }
        col.addView(summary)

        val search = EditText(c).apply {
            hint = "筛选文件名或备注"
            GclUi.searchIme(this)
            setSingleLine(true)
            textSize = 14f
            background = GclTheme.rounded(GclTheme.cardHi(c), dp(12).toFloat())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString()?.trim().orEmpty()
                    render()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        col.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(14), dp(16), 0)
        })

        list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(6), dp(16), dp(24)) }
        col.addView(list)
        render()
    }

    private fun render() {
        list.removeAllViews()
        val entries = GclV17.folderEntries(c).filter { e ->
            query.isEmpty() || e.displayName().contains(query, true) || e.file.absolutePath.contains(query, true)
        }
        val safe = entries.count { it.risk == GclV17.Risk.SAFE }
        val risky = entries.count { it.risk == GclV17.Risk.RISKY }
        val danger = entries.count { it.risk == GclV17.Risk.DANGER }
        summary.text = "共 ${entries.size} 项 · 可改 $safe · 有风险 $risky · 勿动 $danger"
        if (entries.isEmpty()) {
            list.addView(GclUi.text(c, "没有匹配的文件夹。", 14f, GclTheme.secondary(c)).apply { setPadding(0, dp(14), 0, dp(14)) })
            return
        }
        for (e in entries) {
            val card = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                background = GclTheme.groupedBg(c, 18f)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            val line = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(ImageView(c).apply {
                setImageResource(if (e.file.isDirectory) R.drawable.ic_gcl_versions else R.drawable.ic_gcl_gear)
                GclTheme.tintIcon(this, GclTheme.secondary(c))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) }
            })
            line.addView(GclUi.text(c, e.displayName(), 15.5f, GclTheme.label(c), true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val color = when (e.risk) {
                GclV17.Risk.SAFE -> 0xFF34C759.toInt()
                GclV17.Risk.RISKY -> 0xFFFF9F0A.toInt()
                GclV17.Risk.DANGER -> 0xFFFF3B30.toInt()
            }
            line.addView(GclUi.text(c, e.risk.title, 12f, Color.WHITE, true).apply {
                background = GclTheme.rounded(color, dp(10).toFloat())
                setPadding(dp(9), dp(4), dp(9), dp(4))
            })
            card.addView(line)
            val sizeText = if (e.file.isFile) "${e.sizeBytes} B" else "${e.fileCount} 个文件 · ${e.sizeBytes / 1024} KB"
            card.addView(GclUi.text(c, "${e.risk.reason} · $sizeText", 11.5f, GclTheme.secondary(c)).apply {
                setPadding(0, dp(6), 0, 0); maxLines = 3
            })
            card.addView(GclUi.text(c, e.file.absolutePath, 10.5f, GclTheme.tertiary(c)).apply {
                setPadding(0, dp(4), 0, 0); maxLines = 2
            })
            GclMotion.press(card)
            card.setOnClickListener { if (e.risk == GclV17.Risk.DANGER) confirmDanger(e) { openEdit(e) } else openEdit(e) }
            list.addView(card)
        }
    }

    private fun confirmDanger(e: GclV17.FolderEntry, onOk: () -> Unit) {
        AlertDialog.Builder(c)
            .setTitle("⚠ 勿动目录")
            .setMessage("${e.file.name} 属于「勿动」项：${e.risk.reason}\n\n确定仍要编辑这个名字吗？")
            .setPositiveButton("我确定，继续") { _, _ -> onOk() }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun openEdit(e: GclV17.FolderEntry) {
        val noteEt = EditText(c).apply {
            hint = "备注（如：我的生存存档）"
            setText(e.note ?: "")
            setSingleLine(true)
        }
        val nameEt = EditText(c).apply {
            hint = "新名称（留空则不改名）"
            setSingleLine(true)
        }
        val wrap = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(0))
        }
        wrap.addView(GclUi.text(c, "原名：${e.originalName}", 13f, GclTheme.secondary(c)).apply { setPadding(0, 0, 0, dp(8)) })
        wrap.addView(noteEt)
        wrap.addView(GclUi.text(c, "改名（原名会自动记在备注里，如「${noteEt.text.ifEmpty { "备注" }}（${e.originalName}）」）", 12f, GclTheme.secondary(c)).apply {
            setPadding(0, dp(12), 0, dp(4))
        })
        wrap.addView(nameEt)
        AlertDialog.Builder(c)
            .setTitle(e.displayName())
            .setView(wrap)
            .setPositiveButton("保存") { _, _ ->
                val note = noteEt.text.toString().trim()
                val newName = nameEt.text.toString().trim()
                if (newName.isNotEmpty() && newName != e.file.name) {
                    val renamed = GclV17.renameWithNote(c, e.file, newName, note.ifEmpty { null })
                    if (renamed == null) Toast.makeText(c, "改名失败：目标已存在或不可重命名", Toast.LENGTH_LONG).show()
                } else {
                    GclV17.setNote(c, e.file, note.ifEmpty { null })
                }
                render()
            }
            .setNeutralButton("清除备注") { _, _ ->
                GclV17.setNote(c, e.file, null)
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
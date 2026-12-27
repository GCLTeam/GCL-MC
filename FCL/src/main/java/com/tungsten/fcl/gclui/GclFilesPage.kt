package com.tungsten.fcl.gclui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 通用「目录内容」推入页（GV1.0 B2）：给资源包 / 光影 / 日志与崩溃报告这类真实目录用。
 * 只读列出文件夹与文件（名称、大小/修改时间、条目数），空目录或目录不存在给出明确说明。
 * 点击条目只提示路径，不做删改，避免误触。
 */
class GclFilesPage(
    activity: MainActivity,
    private val titleText: String,
    private val backText: String?,
    private val dirProvider: () -> File?
) : GclPushPage(activity) {

    private lateinit var col: LinearLayout
    private lateinit var listWrap: LinearLayout
    private var meta: TextView? = null

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        // GV1.0 修：frameWithHeader 会往 col 末尾追加「状态栏+顶栏」占位高度；
        // 旧写法先 addView(meta) 再加占位，路径文字被塞到顶栏底下与标题叠字。
        // 现在先搭骨架（占位在最前），路径与列表再依次接在占位之后。
        val v = frameWithHeader(titleText, backText, col)
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(10), dp(20), 0)
        }
        col.addView(meta)
        col.addView(listWrap)
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(44)))
        refresh()
        return v
    }

    private fun refresh() {
        listWrap.removeAllViews()
        val dir = runCatching { dirProvider() }.getOrNull()
        if (dir == null) {
            meta?.text = "无法定位目录"
            listWrap.addView(hint("当前没有选中的实例，无法定位${titleText}目录。"))
            GclGlass.requestRefresh()
            return
        }
        val entries = dir.listFiles()?.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
        ).orEmpty()
        meta?.text = "${dir.absolutePath}\n共 ${entries.size} 项"
        if (entries.isEmpty()) {
            val msg = if (dir.exists()) "这里还没有内容。" else "目录尚未创建：\n${dir.absolutePath}\n启动一次游戏或放入对应文件后会出现。"
            listWrap.addView(hint(msg))
            GclGlass.requestRefresh()
            return
        }
        val grp = GclKit.group(c, 18).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        entries.forEachIndexed { i, f ->
            if (i > 0) grp.addView(GclKit.divider(c, 58))
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(58)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                isClickable = true
                setOnClickListener {
                    if (f.isDirectory) {
                        GclRouter.toast("文件夹：${f.name}")
                    } else if (f.name.endsWith(".log", true)) {
                        showLog(f)
                    } else {
                        GclRouter.toast("${f.name} · ${f.length() / 1024} KB")
                    }
                }
            }
            row.addView(
                GclKit.icon(c, if (f.isDirectory) R.drawable.ic_gcl_folder else R.drawable.ic_gcl_doc, 22, GclTheme.secondary(c)),
                LinearLayout.LayoutParams(dp(28), dp(28))
            )
            val tx = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            tx.addView(GclKit.text(c, f.name, 15.5f, GclTheme.label(c), 500))
            val sub = if (f.isDirectory) {
                "${f.listFiles()?.size ?: 0} 项 · ${fmt.format(Date(f.lastModified()))}"
            } else {
                "${f.length() / 1024} KB · ${fmt.format(Date(f.lastModified()))}"
            }
            tx.addView(GclKit.text(c, sub, 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
            row.addView(tx)
            grp.addView(row)
        }
        listWrap.addView(grp)
        GclGlass.requestRefresh()
    }

    /** GV1.0 修：日志文件可点开看末尾内容（只读，最多取最后 12000 字） */
    private fun showLog(f: File) {
        val text = runCatching {
            val s = f.readText()
            if (s.length > 12000) "…（仅显示末尾 12000 字）\n" + s.takeLast(12000) else s
        }.getOrNull()
        android.app.AlertDialog.Builder(c)
            .setTitle(f.name)
            .setMessage(text?.ifBlank { "（空文件）" } ?: "读取失败")
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun hint(msg: String): View = GclKit.group(c, 18).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(10), dp(16), 0)
        }
        addView(GclKit.text(c, msg, 15f, GclTheme.secondary(c), 400, 5).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(26), dp(20), dp(26))
            setLineSpacing(dp(3).toFloat(), 1f)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
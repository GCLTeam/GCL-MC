package com.tungsten.fcl.gclui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Profiles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * GV1.0.24「世界存档」推入页：列出指定实例运行目录下 saves/ 里的真实世界存档
 * （level.dat 存在视为有效世界，与「我的」页世界计数口径一致）。
 * 路径经 FCLGameRepository.getRunDirectory(versionId) 解析，自动遵循版本隔离开关。
 * 只读展示，点一行进入该世界目录的只读文件页；不改动或删除任何存档文件。
 */
class GclWorldSavesPage(
    activity: MainActivity,
    private val versionId: String,
    private val versionName: String
) : GclPushPage(activity) {

    private lateinit var col: LinearLayout
    private lateinit var listWrap: LinearLayout
    private var meta: TextView? = null

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val v = frameWithHeader("世界存档", versionName, col)
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(10), dp(20), 0)
        }
        col.addView(meta)
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap)
        col.addView(GclKit.footnote(c, "数据来自本实例 saves 目录（随版本隔离设置生效）。点世界可查看其文件夹内容，仅只读浏览。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(44)))
        refresh()
        return v
    }

    private fun savesDir(): File? = runCatching {
        Profiles.getSelectedProfile()?.repository?.getRunDirectory(versionId)?.let { File(it, "saves") }
    }.getOrNull()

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

    private fun refresh() {
        listWrap.removeAllViews()
        val dir = savesDir()
        if (dir == null) {
            meta?.text = "无法定位存档目录"
            listWrap.addView(hint("当前没有选中的实例，无法定位世界存档目录。\n请先在「游戏」页选择一个实例。"))
            GclGlass.requestRefresh()
            return
        }
        val worlds = dir.listFiles { f -> f.isDirectory && File(f, "level.dat").exists() }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        meta?.text = "${dir.absolutePath}\n实例 $versionName · 共 ${worlds.size} 个世界"
        if (worlds.isEmpty()) {
            val msg = if (dir.exists()) {
                "这个实例还没有世界存档。\n进游戏创建一个世界后，会显示在这里。"
            } else {
                "存档目录尚未创建：\n${dir.absolutePath}\n用这个实例进游戏创建一个世界后会出现。"
            }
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
        worlds.forEachIndexed { i, w ->
            if (i > 0) grp.addView(GclKit.divider(c, 58))
            val lastPlayed = File(w, "level.dat").lastModified().takeIf { it > 0L } ?: w.lastModified()
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(58)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                isClickable = true
                setOnClickListener {
                    GclRouter.push(GclFilesPage(activity, w.name, versionName, { w }))
                }
            }
            row.addView(
                GclKit.icon(c, R.drawable.ic_gcl_folder, 22, GclTheme.secondary(c)),
                LinearLayout.LayoutParams(dp(28), dp(28))
            )
            val tx = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            tx.addView(GclKit.text(c, w.name, 15.5f, GclTheme.label(c), 500))
            val count = w.listFiles()?.size ?: 0
            tx.addView(GclKit.text(c, "${count} 项 · 最近游玩 ${fmt.format(Date(lastPlayed))}", 12.5f, GclTheme.secondary(c)).apply {
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(tx)
            row.addView(GclKit.icon(c, R.drawable.ic_gcl_chevron, 18, GclTheme.tertiary(c)))
            grp.addView(row)
        }
        listWrap.addView(grp)
        GclGlass.requestRefresh()
    }
}

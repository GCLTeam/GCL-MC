package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Profiles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 模组管理推入页（v17 #modsPage）：直接读取当前实例 mods 目录的真实 .jar。
 * 开关即真实禁用 / 启用：禁用把文件改名为 *.jar.disabled（FCL 下次启动不加载），启用改回 *.jar。
 */
class GclModsPage(activity: MainActivity, private val versionId: String, private val backText: String) : GclPushPage(activity) {
    private lateinit var col: LinearLayout
    private lateinit var listWrap: LinearLayout
    private var meta: TextView? = null

    private data class ModFile(val file: File, val name: String, val enabled: Boolean, val sizeKb: Long, val time: Long)

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(8), dp(20), 0)
        }
        col.addView(meta)
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap)
        col.addView(GclKit.footnote(c, "从「站点」下载的模组会出现在这里；关闭开关后下次启动不再加载。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        refresh()
        return frameWithHeader("模组", backText, col)
    }

    private fun modsDir(): File? = runCatching {
        Profiles.getSelectedProfile()?.repository?.getRunDirectory(versionId)?.let { File(it, "mods") }
    }.getOrNull()

    private fun readMods(): List<ModFile> {
        val dir = modsDir() ?: return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return files.filter { it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true)) }
            .map { f ->
                val disabled = f.name.endsWith(".disabled", true)
                val base = if (disabled) f.name.removeSuffix(".disabled") else f.name
                ModFile(f, base.removeSuffix(".jar"), !disabled, f.length() / 1024, f.lastModified())
            }
            .sortedWith(compareByDescending<ModFile> { it.enabled }.thenBy { it.name.lowercase() })
    }

    private fun refresh() {
        val mods = readMods()
        listWrap.removeAllViews()
        val on = mods.count { it.enabled }
        meta?.text = "共 ${mods.size} 个模组 · 已启用 $on 个 · 实例 $backText"
        if (mods.isEmpty()) {
            val g = GclKit.group(c, 18).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(10), dp(16), 0)
                }
            }
            g.addView(GclKit.text(c, "这个实例还没有模组。\n可在「站点」打开 Modrinth 下载，或到下载页安装整合包。", 15f, GclTheme.secondary(c), 400, 3).apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(26), dp(20), dp(26))
                setLineSpacing(dp(3).toFloat(), 1f)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            listWrap.addView(g)
            return
        }
        val grp = GclKit.group(c, 18).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        mods.forEachIndexed { i, m ->
            if (i > 0) grp.addView(GclKit.divider(c, 72))
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(64)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            row.addView(GclKit.modIcon(c, 44))
            val tx = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            tx.addView(GclKit.text(c, m.name, 15.5f, if (m.enabled) GclTheme.label(c) else GclTheme.secondary(c), 500))
            tx.addView(GclKit.text(c, "${m.sizeKb} KB · ${if (m.enabled) "已启用" else "已禁用"}", 12.5f, if (m.enabled) GclTheme.PRIMARY else GclTheme.tertiary(c)).apply {
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(tx)
            val sw = GclSwitch(c).apply {
                setChecked(m.enabled, animate = false, notify = false)
                onChanged = { checked -> toggle(m, checked) }
            }
            row.addView(sw, LinearLayout.LayoutParams(dp(51), dp(31)))
            row.setOnClickListener { sw.toggle() }
            grp.addView(row)
        }
        listWrap.addView(grp)
        GclGlass.requestRefresh()
    }

    private fun toggle(m: ModFile, enable: Boolean) {
        val dir = m.file.parentFile ?: return
        val target = File(dir, if (enable) m.file.name.removeSuffix(".disabled") else m.file.name + ".disabled")
        val ok = runCatching { m.file.renameTo(target) }.getOrDefault(false)
        if (ok) {
            GclRouter.toast((if (enable) "已启用 " else "已禁用 ") + m.name)
        } else {
            GclRouter.toast("操作失败：无法重命名 ${m.file.name}")
        }
        refresh()
    }
}
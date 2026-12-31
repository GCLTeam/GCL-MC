package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.graphics.Color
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
 * 模组管理推入页（v17 #modsPage）：直接读取当前实例 mods 目录的真实 .jar。
 * 开关即真实禁用 / 启用：禁用把文件改名为 *.jar.disabled（FCL 下次启动不加载），启用改回 *.jar。
 */
class GclModsPage(activity: MainActivity, private val versionId: String, private val backText: String) : GclPushPage(activity) {
    private lateinit var col: LinearLayout
    private lateinit var listWrap: LinearLayout
    private var meta: TextView? = null
    private var query = ""

    private data class ModFile(val file: File, val name: String, val enabled: Boolean, val sizeKb: Long, val time: Long)

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        // GV1.0.1 模组页升级：顶部搜索框，按模组名过滤
        val (search, _) = GclKit.searchBox(c, "搜索模组", false) { q ->
            query = q.trim().lowercase()
            refresh()
        }
        col.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
            setMargins(dp(16), dp(10), dp(16), 0)
        })
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(8), dp(20), 0)
        }
        col.addView(meta)
        // 打开所在目录（GCL 内置文件浏览页）
        val dirRow = GclKit.row(c, "打开 mods 目录", modsDir()?.absolutePath ?: "未找到当前实例的 mods 目录", iconRes = R.drawable.ic_gcl_folder, iconBg = GclTheme.blue(c)) {
            val dir = modsDir()
            if (dir == null || !dir.exists()) {
                GclRouter.toast("mods 目录还不存在，下载一个模组后会自动创建")
            } else {
                GclRouter.push(GclFilesPage(activity, "mods", backText, { dir }))
            }
        }
        col.addView(dirRow)
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap)
        col.addView(GclKit.footnote(c, "在「站点」下载中心安装的模组会出现在这里；开关关闭后下次启动不再加载；长按一行可删除该模组。", 12))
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
        if (!::listWrap.isInitialized) return
        val all = readMods()
        val mods = if (query.isEmpty()) all else all.filter { it.name.lowercase().contains(query) }
        listWrap.removeAllViews()
        val on = all.count { it.enabled }
        meta?.text = if (query.isEmpty()) "共 ${all.size} 个模组 · 已启用 $on 个 · 实例 $backText"
            else "匹配 ${mods.size} / 共 ${all.size} 个模组 · 已启用 $on 个 · 实例 $backText"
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
            row.setOnLongClickListener {
                confirmDelete(m)
                true
            }
            grp.addView(row)
        }
        listWrap.addView(grp)
        GclGlass.requestRefresh()
    }

    /** 长按删除：二次确认后删除该模组文件（含 .disabled 后缀原样删） */
    private fun confirmDelete(m: ModFile) {
        GclDialog.confirm(c, "删除模组", "确定删除「${m.name}」？删除后无法恢复。", ok = "删除") {
            val ok = runCatching { m.file.delete() }.getOrDefault(false)
            GclRouter.toast(if (ok) "已删除 ${m.name}" else "删除失败：${m.file.name}")
            refresh()
        }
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
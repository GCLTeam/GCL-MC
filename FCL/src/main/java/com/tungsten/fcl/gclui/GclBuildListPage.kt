package com.tungsten.fcl.gclui

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fclauncher.utils.FCLPath
import java.io.File

/**
 * 建筑列表推入页（「我的」页入口）。
 * - 管理本机建筑/结构文件：扫描 gcl/buildings 目录（.schem/.schematic/.litematic/.nbt/.mcstructure/.zip），
 *   显示分类、大小，可点开删除；「导入建筑/结构文件」调用系统文件选择器复制到库目录。
 * - 「在线建筑库」：预留联网下载入口（库地址未配置时给出说明，不假装有数据）。
 */
class GclBuildListPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    companion object {
        private val EXTS = listOf(".schem", ".schematic", ".litematic", ".nbt", ".mcstructure", ".zip")
        fun libDir(): File = File(FCLPath.FILES_DIR, "gcl/buildings").apply { mkdirs() }
    }

    private data class Item(val file: File, val name: String, val cat: String, val size: String)

    private fun scan(): List<Item> {
        val dir = libDir()
        val out = ArrayList<Item>()
        dir.walkTopDown().filter { it.isFile && EXTS.any { e -> it.name.endsWith(e, true) } }.forEach { f ->
            val rel = f.relativeTo(dir).path.replace('\\', '/')
            val cat = if (rel.contains('/')) rel.substringBefore('/') else "普通结构"
            out.add(Item(f, f.nameWithoutExtension, cat, sizeText(f.length())))
        }
        return out.sortedBy { it.name.lowercase() }
    }

    private fun sizeText(b: Long): String = when {
        b >= 1048576 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1024 -> String.format("%.1f KB", b / 1024.0)
        else -> "$b B"
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val items = scan()

        col.addView(GclKit.text(c, "本机建筑与结构文件 · 共 ${items.size} 项", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(6), dp(20), dp(4))
        })
        col.addView(GclKit.footnote(c, "库目录：${libDir().absolutePath}。支持 .schem / .schematic / .litematic / .nbt / .mcstructure / .zip，按子文件夹名分类。", 2))

        // 导入与在线库
        val g0 = GclKit.group(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        g0.addView(GclKit.row(c, "导入建筑/结构文件", "从手机存储选择文件，复制进建筑库", R.drawable.ic_gcl_folder, GclTheme.iconBg(), android.graphics.Color.WHITE, minHeightDp = 60) {
            importFiles()
        })
        g0.addView(GclKit.divider(c, 58))
        g0.addView(GclKit.row(c, "在线建筑库", "联网挑选建筑并下载到当前存档", R.drawable.ic_gcl_globe, GclTheme.iconBg(), android.graphics.Color.WHITE, minHeightDp = 60) {
            GclDialog.alert(c, "在线建筑库", "在线建筑库地址尚未配置，当前只支持本机建筑/结构文件管理。\n配置库地址后这里会列出可下载的建筑，并支持一键放进当前存档。")
        })
        col.addView(g0)

        // 列表
        col.addView(GclKit.text(c, "建筑列表", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(22), dp(20), dp(7))
        })
        val g = GclKit.group(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), 0, dp(16), 0)
            }
        }
        if (items.isEmpty()) {
            g.addView(GclKit.text(c, "建筑库还是空的。点上方「导入建筑/结构文件」把 .schem / .litematic / .mcstructure 等文件加进来。", 15f, GclTheme.secondary(c), 400, 3).apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
            })
        } else {
            items.forEachIndexed { i, it ->
                if (i > 0) g.addView(GclKit.divider(c, 58))
                val item = it
                val rowView = GclKit.row(c, item.name, "${item.cat} · ${item.size}", R.drawable.ic_gcl_cube, GclTheme.iconBg(), android.graphics.Color.WHITE, chevron = true, minHeightDp = 60, onClick = {
                    GclDialog.confirm(c, item.name, "分类：${item.cat}\n大小：${item.size}\n位置：${item.file.absolutePath}\n\n删除后不可恢复，确定删除这个建筑文件吗？", ok = "删除", cancel = "关闭", onOk = {
                        runCatching { item.file.delete() }
                        GclRouter.toast("已删除「${item.name}」")
                        GclRouter.clearPush()
                        GclRouter.push(GclBuildListPage(activity))
                    })
                })
                g.addView(rowView)
            }
        }
        col.addView(g)
        col.addView(GclKit.footnote(c, "删除只改建筑库文件，不动游戏存档；名字相同的文件会按导入时自动改名保留。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("建筑列表", "返回", col)
    }

    private fun importFiles() {
        val act = MainActivity.getInstance() ?: return
        act.fileLauncher.launchSingleSelection(null, ArrayList(EXTS)) { files ->
            if (files.isNullOrEmpty()) return@launchSingleSelection
            val picked = files[0]
            Thread {
                val msg = runCatching {
                    val dir = libDir()
                    val src = picked.toFile(act, File(FCLPath.CACHE_DIR))
                    var name = src.name.ifBlank { "building_${System.currentTimeMillis()}.schem" }
                    if (EXTS.none { name.endsWith(it, true) }) name += ".schem"
                    var dst = File(dir, name)
                    var n = 1
                    while (dst.exists()) { dst = File(dir, "${dst.nameWithoutExtension}_$n.${dst.extension.ifBlank { "schem" }}"); n++ }
                    src.inputStream().use { input -> dst.outputStream().use { output -> input.copyTo(output) } }
                    "已导入「${dst.name}」（${sizeText(dst.length())}）"
                }.getOrElse { "导入失败：${it.message ?: it.javaClass.simpleName}" }
                act.runOnUiThread {
                    GclRouter.toast(msg)
                    GclRouter.clearPush()
                    GclRouter.push(GclBuildListPage(act))
                }
            }.start()
        }
    }
}

package com.tungsten.fcl.gclui

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fclauncher.utils.FCLPath
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONObject

/**
 * 建筑列表推入页（「我的」页入口）。
 * - 管理本机建筑/结构文件：扫描 gcl/buildings 目录（.schem/.schematic/.litematic/.nbt/.mcstructure/.zip），
 *   按一级子目录名分类，显示大小，可点开删除；「导入建筑/结构文件」调用系统文件选择器复制到库目录。
 * - 「在线建筑库」：读官网托管的 GCL 开源结构库（GclOnlineBuildingsPage），地址规则见 GclBuildingLib。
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
        g0.addView(GclKit.row(c, "在线建筑库", "开源结构库：下载 .schem / .litematic 到本机建筑库", R.drawable.ic_gcl_globe, GclTheme.iconBg(), android.graphics.Color.WHITE, minHeightDp = 60) {
            GclRouter.push(GclOnlineBuildingsPage(activity))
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


/**
 * 在线建筑库：读取 GCL 官网托管的开源结构库 index.json（只收录允许再分发的开源仓库条目），
 * 点条目确认后下载到本机建筑库目录（按分类建子文件夹）并校验 SHA-256。
 * 索引与结构文件的直连 / 镜像地址统一由 GclBuildingLib 生成。
 */
class GclOnlineBuildingsPage(activity: MainActivity, private val entries: List<OnlineEntry>? = null, private val errorMsg: String? = null) : GclPushPage(activity) {

    data class OnlineEntry(
        val id: String, val title: String, val category: String, val file: String,
        val ext: String, val size: Long, val sha256: String, val license: String, val source: String
    )

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    companion object {
        /** 正在下载的条目 id：同一条目重复点按不重复起线程，避免互相覆盖或写出 _1 副本。 */
        private val inFlight: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

        fun fetchText(url: String, timeoutMs: Int = 12000): String {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs; readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "GCL-Launcher")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally { conn.disconnect() }
        }

        fun fetchBytes(url: String, timeoutMs: Int = 20000): ByteArray {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs; readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "GCL-Launcher")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return conn.inputStream.use { it.readBytes() }
            } finally { conn.disconnect() }
        }

        private fun sha256Hex(b: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

        private fun parseIndex(text: String): List<OnlineEntry> {
            val arr = JSONObject(text).optJSONArray("items") ?: return emptyList()
            val out = ArrayList<OnlineEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(OnlineEntry(
                    id = o.optString("id"), title = o.optString("title").ifBlank { o.optString("name") },
                    category = o.optString("category"), file = o.optString("file"),
                    ext = o.optString("ext"), size = o.optLong("size"),
                    sha256 = o.optString("sha256"), license = o.optString("license"), source = o.optString("source")
                ))
            }
            return out
        }
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(GclKit.text(c, "GCL 开源结构库 · ${entries?.size ?: 0} 项", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(32), dp(6), dp(20), dp(4))
        })
        col.addView(GclKit.footnote(c, "条目来自允许再分发的开源仓库（Schem-at/Nucleation · MIT；OpenBagTwo/Schematics · AGPL-3.0）；下载到本机建筑库前自动核对 SHA-256，不符拒绝写入。", 2))
        if (errorMsg != null) {
            col.addView(GclKit.text(c, "读取在线库失败：$errorMsg", 15f, GclTheme.secondary(c), 400, 4).apply {
                setPadding(dp(20), dp(20), dp(20), dp(6))
            })
            val ge = GclKit.group(c).apply {
                layoutParams = LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(10), dp(16), 0)
                }
            }
            ge.addView(GclKit.row(c, "重新加载", "再次从官网与镜像拉取开源结构库索引", R.drawable.ic_gcl_globe, GclTheme.iconBg(), android.graphics.Color.WHITE, minHeightDp = 60) {
                GclRouter.clearPush()
                GclRouter.push(GclOnlineBuildingsPage(activity))
            })
            col.addView(ge)
        }
        if (entries == null) {
            col.addView(GclKit.text(c, "正在拉取在线建筑库…", 15f, GclTheme.secondary(c), 400, 2).apply {
                setPadding(dp(20), dp(20), dp(20), dp(6))
            })
            Thread {
                // 索引也走直连 + 镜像：官网 Pages 偶发 5xx 或不可达时换 raw / 加速镜像 / jsDelivr
                var list: Result<List<OnlineEntry>>? = null
                var lastErr: Throwable? = null
                for (u in GclBuildingLib.indexUrls()) {
                    val r = runCatching { parseIndex(fetchText(u)) }
                    val ok = r.getOrNull()
                    if (r.isSuccess && !ok.isNullOrEmpty()) { list = r; break }
                    lastErr = r.exceptionOrNull() ?: IllegalStateException("索引为空")
                }
                val res: Result<List<OnlineEntry>> = list ?: Result.failure(lastErr ?: IllegalStateException("网络不可用"))
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    GclRouter.clearPush()
                    GclRouter.push(if (res.isSuccess) GclOnlineBuildingsPage(activity, res.getOrDefault(emptyList()))
                        else GclOnlineBuildingsPage(activity, emptyList(), res.exceptionOrNull()?.message ?: "网络不可用"))
                }
            }.start()
        } else if (entries.isNotEmpty()) {
            val g = GclKit.group(c).apply {
                layoutParams = LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(10), dp(16), 0)
                }
            }
            entries.forEachIndexed { i, e ->
                if (i > 0) g.addView(GclKit.divider(c, 58))
                val kb = if (e.size >= 1024) String.format("%.1f KB", e.size / 1024.0) else "${e.size} B"
                val entry = e
                val rowView = GclKit.row(c, entry.title.ifBlank { entry.id }, "${entry.category} · $kb · ${entry.license}", R.drawable.ic_gcl_cube, GclTheme.iconBg(), android.graphics.Color.WHITE, chevron = true, minHeightDp = 60, onClick = {
                    GclDialog.confirm(c, entry.title, "分类：${entry.category}\n文件：${entry.file}\n大小：$kb\n许可：${entry.license}\n来源：${entry.source}\n\n下载到本机建筑库（SHA-256 校验）？", ok = "下载", cancel = "取消", onOk = {
                        downloadEntry(entry)
                    })
                })
                g.addView(rowView)
            }
            col.addView(g)
        }
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("在线建筑库", "返回", col)
    }

    private fun downloadEntry(e: OnlineEntry) {
        if (!inFlight.add(e.id)) {
            GclRouter.toast("「${e.title}」正在下载中，请稍候")
            return
        }
        GclRouter.toast("开始下载「${e.title}」")
        Thread {
            val msg = runCatching {
                var bytes: ByteArray? = null
                var lastErr: String? = null
                for (u in GclBuildingLib.fileUrls(e.file)) {
                    val r = runCatching { fetchBytes(u) }
                    if (r.isSuccess) { bytes = r.getOrThrow(); break }
                    lastErr = r.exceptionOrNull()?.message
                }
                val data = bytes ?: throw IllegalStateException("直连与镜像均失败：${lastErr ?: "无响应"}")
                if (e.sha256.isNotBlank() && !sha256Hex(data).equals(e.sha256, true)) throw IllegalStateException("SHA-256 校验不符，已拒绝写入")
                // 按分类建子文件夹：与结构包 zip 内目录一致，建筑列表按子文件夹名分类；同名只在同分类内加 _1 后缀
                val cat = GclBuildingLib.categoryDir(e.category)
                val dir = File(GclBuildListPage.libDir(), cat).apply { mkdirs() }
                var dst = File(dir, File(e.file).name)
                var n = 1
                while (dst.exists()) { dst = File(dir, "${dst.nameWithoutExtension}_$n.${dst.extension.ifBlank { "schem" }}"); n++ }
                FileOutputStream(dst).use { it.write(data) }
                "已下载「${dst.name}」（${data.size} B）到建筑库/$cat"
            }.getOrElse { "下载失败：${it.message ?: it.javaClass.simpleName}" }
            inFlight.remove(e.id)
            activity.runOnUiThread {
                GclRouter.toast(msg)
            }
        }.start()
    }
}

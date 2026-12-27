package com.tungsten.fcl.gclui

import android.content.Context
import com.tungsten.fcl.R
import com.tungsten.fcl.setting.Profile
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fclcore.download.LibraryAnalyzer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * v17 界面的真实数据层：版本、加载器、Java/内存、模组/存档/资源包/光影计数、账户。
 * 全部来自 GCL 现有仓库（Profiles / FCLGameRepository / VersionSetting / Accounts），
 * 不含演示统计；读取失败时按空值显示，不抛异常。
 */
object GclData {
    val TYPE_LABEL = arrayOf("正式版", "快照", "经典版", "整合包")

    data class VersionItem(
        val id: String,
        val name: String,
        val type: Int,
        val date: String,
        val sub: String,
        val meta: String,
        val chips: List<String>,
        val installed: Boolean,
        val loader: String?,
        val mods: Int,
        val saves: Int,
        val packs: Int,
        val shaders: Int,
        val imgRes: Int,
        val alias: String? = null,
        val lastPlayed: Long = 0L
    ) {
        fun displayTitle(): String = if (type == 3) name else "Minecraft $name"
        fun typeLabel(): String = TYPE_LABEL.getOrElse(type) { "正式版" }
    }

    private val loaderCache = ConcurrentHashMap<String, String?>()
    private val statsCache = ConcurrentHashMap<String, IntArray>()
    private var manifestMemory: List<GclV16.RemoteVer> = emptyList()
    /**
     * GV1.0 修：主页/列表配图原来把「Tricky Trials」「1.21 UPDATE」这种带版本字样的 1.21 专属图
     * 混进通用池，按 id.hashCode 取模，结果 26.4.1 的卡片会随机贴上 1.21 的图、同屏还会重复。
     * 现在分成：通用池（无版本字样）＋ 只给 1.21.x 用的专属池；按版本号稳定选图。
     */
    private val artPool = intArrayOf(
        R.drawable.hero1, R.drawable.hero2, R.drawable.hero5, R.drawable.hero6,
        R.drawable.gcl_art_cherry, R.drawable.gcl_art_cover
    )
    private val art121 = intArrayOf(R.drawable.hero3, R.drawable.hero4)

    fun artFor(id: String, ordinal: Int = 0): Int {
        val stable = Math.floorMod(id.hashCode(), 97)
        if (id.startsWith("1.21")) {
            val series = id.substringAfter("1.21").takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            return art121[Math.floorMod(stable + ordinal + series, art121.size)]
        }
        return artPool[Math.floorMod(stable + ordinal, artPool.size)]
    }

    /** 同屏多张配图时尽量不撞图：已用过的图往下一个候选挪，最多挪 8 次 */
    fun uniqueArtFor(id: String, used: MutableSet<Int>): Int {
        var k = 0
        var r = artFor(id, 0)
        while (!used.add(r) && k < 8) {
            k++
            r = artFor(id, k)
        }
        return r
    }

    fun currentVersionName(ctx: Context): String = runCatching { GclV16.currentVersion(ctx) }.getOrNull() ?: "1.8.0"

    /** 读取（或内存缓存）Mojang 版本清单；不联网 */
    fun cachedManifest(ctx: Context): List<GclV16.RemoteVer> {
        if (manifestMemory.isNotEmpty()) return manifestMemory
        manifestMemory = runCatching { GclV16.cachedManifest(ctx) ?: emptyList() }.getOrDefault(emptyList())
        return manifestMemory
    }

    /** 联网刷新清单（IO 线程调用） */
    fun fetchManifest(ctx: Context): List<GclV16.RemoteVer>? {
        val fresh = runCatching { GclV16.fetchManifest(ctx) }.getOrNull()
        if (!fresh.isNullOrEmpty()) manifestMemory = fresh
        return fresh
    }

    fun refreshManifest(ctx: Context) {
        manifestMemory = runCatching { GclV16.cachedManifest(ctx) ?: emptyList() }.getOrDefault(emptyList())
        loaderCache.clear()
        statsCache.clear()
    }

    fun installedIds(): List<String> = runCatching {
        Profiles.getSelectedProfile()?.repository?.getVersions()?.map { it.id } ?: emptyList()
    }.getOrDefault(emptyList())

    fun typeOf(id: String, remoteType: String?): Int = when {
        remoteType == "release" -> 0
        remoteType == "snapshot" -> 1
        remoteType != null -> 2
        Regex("^\\d{2}w\\d{2}[a-z]$").matches(id) -> 1
        Regex("^[a-c]\\d\\.\\d+").containsMatchIn(id) || id.startsWith("rd-") || id.contains("inf-") -> 2
        else -> 0
    }

    fun loaderOf(profile: Profile?, id: String): String? {
        if (profile == null) return null
        val key = profile.name + "/" + id
        // 期 F 云手机实测崩溃修：ConcurrentHashMap 不允许 null 值——原先对「原版（无加载器）」put null 直接 NPE。
        // 约定：缓存里的空串表示「已算过，无加载器」，读出时还原成 null。
        val cached = loaderCache[key]
        if (cached != null) return cached.ifEmpty { null }
        val result = runCatching {
            val repo = profile.repository
            val game = repo.getGameVersion(id).orElse(null)
            val marks = LibraryAnalyzer.analyze(repo.getResolvedPreservingPatchesVersion(id), game)
            val sb = StringBuilder()
            marks.forEach { mark ->
                val lid = runCatching { mark.libraryId }.getOrNull().orEmpty()
                if (lid.isEmpty() || lid == LibraryAnalyzer.LibraryType.MINECRAFT.patchId) return@forEach
                val pretty = when {
                    lid.contains("neo", true) -> "NeoForge"
                    lid.contains("forge", true) -> "Forge"
                    lid.contains("quilt", true) -> "Quilt"
                    lid.contains("fabric", true) -> "Fabric"
                    lid.contains("optifine", true) -> "OptiFine"
                    lid.contains("lite", true) -> "LiteLoader"
                    else -> lid
                }
                if (sb.isNotEmpty()) sb.append(" + ")
                sb.append(pretty)
                val ver = runCatching { mark.libraryVersion?.toString() }.getOrNull()
                if (!ver.isNullOrBlank() && ver != "null") {
                    val cleaned = ver.replace(Regex("(?i)$pretty"), "").trim()
                    if (cleaned.isNotEmpty()) sb.append(" ").append(cleaned.take(16))
                }
            }
            sb.toString().ifEmpty { null }
        }.getOrNull()
        loaderCache[key] = result ?: ""
        return result
    }

    private fun stats(profile: Profile?, id: String): IntArray {
        val key = (profile?.name ?: "") + "/" + id
        statsCache[key]?.let { return it }
        val arr = IntArray(4)
        runCatching {
            val dir = profile?.repository?.getRunDirectory(id) ?: return@runCatching
            arr[0] = File(dir, "mods").listFiles()?.count { it.isFile && it.name.endsWith(".jar", true) } ?: 0
            arr[1] = File(dir, "saves").listFiles()?.count { it.isDirectory } ?: 0
            arr[2] = File(dir, "resourcepacks").listFiles()?.count { it.exists() } ?: 0
            arr[3] = File(dir, "shaderpacks").listFiles()?.count { it.exists() } ?: 0
        }
        statsCache[key] = arr
        return arr
    }

    fun itemOf(id: String, remote: GclV16.RemoteVer? = null): VersionItem {
        val profile = Profiles.getSelectedProfile()
        val installed = installedIds().contains(id)
        val type = typeOf(id, remote?.type)
        val loader = if (installed) loaderOf(profile, id) else null
        val vs = runCatching { profile?.getVersionSetting(id) }.getOrNull()
        val java = vs?.java ?: "Auto"
        val mem = vs?.maxMemory ?: 0
        val st = if (installed) stats(profile, id) else IntArray(4)
        val date = remote?.releaseTime?.take(10) ?: ""
        val alias = runCatching { lastCtx?.let { GclV17.alias(it, id) } }.getOrNull()
        val loaderPart = loader ?: "原版"
        val javaPart = if (java == "Auto" || java.isBlank()) "Java 自动" else "Java $java"
        val memPart = if (mem > 0) "$mem MB" else ""
        val meta = listOf(loaderPart, javaPart, memPart).filter { it.isNotEmpty() }.joinToString(" · ")
        val chips = buildList {
            add(if (type == 1) "快照" else loaderPart)
            add(javaPart)
            if (memPart.isNotEmpty()) add(memPart)
            if (st[0] > 0) add("${st[0]} 个模组")
        }
        val lastPlayed = runCatching { lastCtx?.let { GclV17.lastPlayed(it, id) } }.getOrNull() ?: 0L
        val img = artFor(id)
        return VersionItem(
            id = id, name = id, type = type, date = date, sub = "", meta = meta, chips = chips,
            installed = installed, loader = loader, mods = st[0], saves = st[1], packs = st[2], shaders = st[3],
            imgRes = img, alias = alias, lastPlayed = lastPlayed
        )
    }

    /** 给版本行生成副标题：类型 · 日期 · 加载器 */
    fun rowSubtitle(item: VersionItem): String {
        val parts = ArrayList<String>()
        parts.add(item.typeLabel())
        if (item.date.isNotBlank()) parts.add(item.date)
        item.loader?.let { parts.add(it) }
        if (!item.installed && item.type == 3) parts.add("未安装")
        return parts.joinToString(" · ")
    }

    /** 当前上下文（由 MainActivity 在启动时注入，供无 Context 的接口取别名/上次游玩） */
    @Volatile
    var lastCtx: Context? = null

    /** 全部可展示版本：已安装实例在前，其余来自清单缓存（正式版在前） */
    fun allVersions(ctx: Context): List<VersionItem> {
        lastCtx = ctx.applicationContext
        val manifest = cachedManifest(ctx)
        val installed = installedIds()
        val seen = LinkedHashSet<String>()
        val out = ArrayList<VersionItem>()
        installed.forEach { id ->
            if (seen.add(id)) out.add(itemOf(id, manifest.firstOrNull { it.id == id }))
        }
        manifest.filter { it.type == "release" }.take(12).forEach { rv ->
            if (seen.add(rv.id)) out.add(itemOf(rv.id, rv))
        }
        manifest.filter { it.type == "snapshot" }.take(14).forEach { rv ->
            if (seen.add(rv.id)) out.add(itemOf(rv.id, rv))
        }
        manifest.filter { it.type != "release" && it.type != "snapshot" }.take(10).forEach { rv ->
            if (seen.add(rv.id)) out.add(itemOf(rv.id, rv))
        }
        // 整合包：除默认两个配置外的其他配置（用户导入的整合包实例）
        runCatching {
            val defaults = listOf(R.string.profile_shared, R.string.profile_private)
                .mapNotNull { runCatching { ctx.getString(it) }.getOrNull() }.toSet()
            Profiles.profiles.filter { it.name !in defaults }.forEach { pf ->
                val vid = pf.selectedVersion ?: pf.repository.getVersions()?.firstOrNull()?.id
                if (!vid.isNullOrBlank() && seen.add("pack:" + pf.name)) {
                    val base = itemOf(vid, manifest.firstOrNull { it.id == vid })
                    out.add(base.copy(id = vid, name = pf.name, type = 3, loader = base.loader))
                }
            }
        }
        return out
    }

    fun installedItems(ctx: Context): List<VersionItem> = runCatching {
        val manifest = cachedManifest(ctx)
        installedIds().map { itemOf(it, manifest.firstOrNull { rv -> rv.id == it }) }
    }.getOrDefault(emptyList())

    fun find(ctx: Context, id: String): VersionItem? = allVersions(ctx).firstOrNull { it.id == id }

    /** 供首页「最新快照」卡片使用：清单中第一条快照（没有则第一条未安装正式版） */
    fun latestSnapshot(ctx: Context): VersionItem? {
        val manifest = cachedManifest(ctx)
        val snap = manifest.firstOrNull { it.type == "snapshot" }
        if (snap != null) return itemOf(snap.id, snap)
        val rel = manifest.firstOrNull { it.type == "release" && !installedIds().contains(it.id) }
        return rel?.let { itemOf(it.id, it) }
    }

    fun formatLastPlayed(ts: Long): String {
        if (ts <= 0L) return "—"
        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
    }
}
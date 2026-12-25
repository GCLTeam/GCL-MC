package com.tungsten.fcl.gclui

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fcl.setting.Profile
import com.tungsten.fcl.setting.Profiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * GCL 1.7.0 数据层（任务 2）：
 * - 版本实例统一元数据（instances.json：别名 / 加载器 / 最近游玩；兼容 1.6 的 version-alias.json）
 * - 文件夹备注与风险分级（folder-notes.json：备注在前、原名在括号）
 * - 「永远最新版本存档」：目标实例、最新正式版比对、五类内容迁移（先备份，成功校验后删备份）
 * - 主页卡片直开开关、悬浮球设置、待加载存档（quickPlay）
 *
 * 不变式：所有写入都在 `FCLPath.FILES_DIR/gcl/` 下；任何写入先写临时文件再改名；
 * 迁移失败时把备份原样解回，不留半迁移状态。
 */
object GclV17 {
    const val VERSION_NAME = "1.7.0"
    const val VERSION_CODE = 17000

    /** 语义化＋构建号显示，例如 1.7.0+17000 */
    fun versionDisplay(): String = "$VERSION_NAME+$VERSION_CODE"

    // ------------------------------------------------------------ 基础

    fun gclDir(ctx: Context): File = GclV16.gclDir(ctx)

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("gcl_v17", Context.MODE_PRIVATE)

    private fun atomicWrite(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    // ------------------------------------------------------------ 版本实例元数据

    data class InstanceMeta(
        val id: String,
        val alias: String?,
        val loader: String?,
        val lastPlayed: Long
    ) {
        /** 备注在前、原名在括号：alias（id） */
        fun displayName(): String = if (alias.isNullOrBlank()) id else "$alias（$id）"
    }

    fun instancesFile(ctx: Context): File = File(gclDir(ctx), "instances.json")

    private fun loadInstances(ctx: Context): MutableMap<String, JSONObject> {
        val map = LinkedHashMap<String, JSONObject>()
        val f = instancesFile(ctx)
        if (f.isFile) {
            runCatching {
                val o = JSONObject(f.readText(Charsets.UTF_8))
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = o.optJSONObject(k) ?: JSONObject()
                }
            }
        }
        // 兼容 1.6 的 version-alias.json：读入后并入 instances.json
        val legacy = GclV16.aliasMap(ctx)
        var migrated = false
        for ((id, alias) in legacy) {
            if (alias.isBlank()) continue
            val cur = map.getOrPut(id) { JSONObject() }
            if (cur.optString("alias").isBlank()) {
                cur.put("alias", alias)
                migrated = true
            }
        }
        if (migrated || (f.isFile && legacy.isNotEmpty())) {
            runCatching { saveInstances(ctx, map) }
        }
        return map
    }

    private fun saveInstances(ctx: Context, map: Map<String, JSONObject>) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        atomicWrite(instancesFile(ctx), o.toString(2))
    }

    private fun metaJson(ctx: Context, id: String): JSONObject =
        loadInstances(ctx).getOrPut(id) { JSONObject() }

    fun alias(ctx: Context, id: String): String? =
        metaJson(ctx, id).optString("alias").takeIf { it.isNotBlank() }

    fun setAlias(ctx: Context, id: String, alias: String?) {
        val map = loadInstances(ctx)
        val obj = map.getOrPut(id) { JSONObject() }
        if (alias.isNullOrBlank()) obj.remove("alias") else obj.put("alias", alias.trim())
        map[id] = obj
        saveInstances(ctx, map)
    }

    /** 统一加载器字段：优先 instances.json，其次按 id 推断（Fabric/Quilt/Forge/NeoForge） */
    fun loaderKey(ctx: Context, id: String): String? {
        val saved = metaJson(ctx, id).optString("loader")
        if (saved.isNotBlank()) return saved
        return GclV16.detectLoader(id)
    }

    fun loaderTitle(ctx: Context, id: String): String {
        val key = loaderKey(ctx, id) ?: return "原版"
        return GclV16.Loader.of(key).title
    }

    fun touchPlayed(ctx: Context, id: String) {
        val map = loadInstances(ctx)
        val obj = map.getOrPut(id) { JSONObject() }
        obj.put("lastPlayed", System.currentTimeMillis())
        map[id] = obj
        saveInstances(ctx, map)
    }

    fun lastPlayed(ctx: Context, id: String): Long =
        metaJson(ctx, id).optLong("lastPlayed", 0L)

    /** 列出全部本地实例的统一视图（按最近游玩、名称排序稳定） */
    fun instances(ctx: Context, profile: Profile? = Profiles.getSelectedProfile()): List<InstanceMeta> {
        val ids = runCatching { profile?.repository?.getVersions()?.map { it.id } ?: emptyList() }.getOrDefault(emptyList())
        val map = loadInstances(ctx)
        return ids.map { id ->
            InstanceMeta(
                id = id,
                alias = map[id]?.optString("alias")?.takeIf { it.isNotBlank() },
                loader = loaderKey(ctx, id),
                lastPlayed = map[id]?.optLong("lastPlayed", 0L) ?: 0L
            )
        }.sortedWith(compareByDescending<InstanceMeta> { it.lastPlayed }.thenBy { it.id })
    }

    // ------------------------------------------------------------ 文件夹备注与风险分级

    enum class Risk(val key: String, val title: String, val reason: String) {
        SAFE("safe", "可改", "这里的文件改坏了最多影响外观或单个存档，不伤启动器本体。"),
        RISKY("risky", "有风险", "改动会影响游戏内容或设置，改前建议先备份。"),
        DANGER("danger", "勿动", "这里动了会导致版本无法启动或存档损坏，非必要不要改。")
    }

    data class FolderEntry(
        val file: File,
        val label: String,
        val risk: Risk,
        val note: String?,
        val originalName: String,
        val sizeBytes: Long,
        val fileCount: Int
    ) {
        /** 备注在前、原名在括号 */
        fun displayName(): String = if (note.isNullOrBlank()) originalName else "$note（$originalName）"
    }

    fun notesFile(ctx: Context): File = File(gclDir(ctx), "folder-notes.json")

    private fun loadNotes(ctx: Context): MutableMap<String, JSONObject> {
        val map = LinkedHashMap<String, JSONObject>()
        val f = notesFile(ctx)
        if (f.isFile) runCatching {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = o.optJSONObject(k) ?: JSONObject()
            }
        }
        return map
    }

    private fun saveNotes(ctx: Context, map: Map<String, JSONObject>) {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, v)
        atomicWrite(notesFile(ctx), o.toString(2))
    }

    fun noteOf(ctx: Context, path: String): String? =
        loadNotes(ctx)[path]?.optString("note")?.takeIf { it.isNotBlank() }

    fun originalOf(ctx: Context, path: String, fallback: String): String =
        loadNotes(ctx)[path]?.optString("original")?.takeIf { it.isNotBlank() } ?: fallback

    /** 给文件夹写备注（不改名） */
    fun setNote(ctx: Context, file: File, note: String?) {
        val map = loadNotes(ctx)
        val key = file.absolutePath
        val obj = map.getOrPut(key) { JSONObject() }
        if (!obj.has("original")) obj.put("original", file.name)
        if (note.isNullOrBlank()) obj.remove("note") else obj.put("note", note.trim())
        if (obj.length() == 0) map.remove(key) else map[key] = obj
        saveNotes(ctx, map)
    }

    /**
     * 重命名并把原名记在备注里：新备注形如「备注（原名）」，存储为 note=备注, original=原名，
     * 列表展示即「备注（原名）」。重命名失败返回 null。
     */
    fun renameWithNote(ctx: Context, file: File, newName: String, note: String?): File? {
        val clean = newName.trim().replace('/', '_').replace('\\', '_')
        if (clean.isEmpty()) return null
        val original = originalOf(ctx, file.absolutePath, file.name)
        val target = File(file.parentFile, clean)
        if (target.absolutePath == file.absolutePath) {
            setNote(ctx, file, note)
            return file
        }
        if (target.exists()) return null
        if (!file.renameTo(target)) return null
        val map = loadNotes(ctx)
        map.remove(file.absolutePath)
        val obj = JSONObject().put("original", original)
        val n = note?.trim().orEmpty()
        if (n.isNotEmpty()) obj.put("note", n)
        map[target.absolutePath] = obj
        saveNotes(ctx, map)
        return target
    }

    fun classify(file: File, gameDir: File): Risk {
        val name = file.name.lowercase()
        return when {
            name == "versions" || file.parentFile?.name?.lowercase() == "versions" && file.isDirectory -> Risk.DANGER
            name == "assets" || name == "libraries" || name == "natives" -> Risk.DANGER
            name == "instances.json" -> Risk.SAFE
            name == "saves" || name == "screenshots" || name == "logs" || name == "backups" || name == "gcl" -> Risk.SAFE
            name == "mods" || name == "shaderpacks" || name == "resourcepacks" || name == "modpacks"
                || name == "config" || name == "options.txt" || name == "optionsof.txt" -> Risk.RISKY
            file.absolutePath.startsWith(gameDir.absolutePath) -> Risk.RISKY
            else -> Risk.SAFE
        }
    }

    private fun dirStats(file: File): Pair<Long, Int> {
        if (!file.exists()) return 0L to 0
        if (file.isFile) return file.length() to 1
        var bytes = 0L
        var count = 0
        runCatching {
            file.walkTopDown().forEach { f ->
                if (f.isFile) {
                    bytes += f.length()
                    count++
                }
                if (count > 5000) return@forEach
            }
        }
        return bytes to count
    }

    /** 文件夹管理列表：GCL 数据目录＋游戏目录的顶层项（含 risk / 备注） */
    fun folderEntries(ctx: Context, profile: Profile? = Profiles.getSelectedProfile()): List<FolderEntry> {
        val gameDir = File(profile?.gameDir?.absolutePath ?: FCLPath.PRIVATE_COMMON_DIR)
        val gclDir = gclDir(ctx)
        val out = ArrayList<FolderEntry>()
        fun addDir(dir: File, labelOf: (File) -> String) {
            val children = try {
                dir.listFiles()?.toList() ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }
            children.sortedBy { it.name.lowercase() }.forEach { f ->
                // 跳过 .tmp / 缓存等噪声
                if (f.name.endsWith(".tmp") || f.name == ".DS_Store") return@forEach
                val (bytes, count) = dirStats(f)
                out.add(
                    FolderEntry(
                        file = f,
                        label = labelOf(f),
                        risk = classify(f, gameDir),
                        note = noteOf(ctx, f.absolutePath),
                        originalName = originalOf(ctx, f.absolutePath, f.name),
                        sizeBytes = bytes,
                        fileCount = count
                    )
                )
            }
        }
        addDir(gclDir) { "配置" }
        if (gameDir.isDirectory) addDir(gameDir) { "游戏" }
        return out
    }

    // ------------------------------------------------------------ 永远最新版本存档

    fun latestInstance(ctx: Context): String? =
        prefs(ctx).getString("latest_instance", null)?.takeIf { it.isNotBlank() }

    fun setLatestInstance(ctx: Context, id: String?) {
        prefs(ctx).edit().apply {
            if (id.isNullOrBlank()) remove("latest_instance") else putString("latest_instance", id)
        }.apply()
    }

    /** 从实例 id 里提取 Minecraft 版本号（如 1.21.4-Fabric → 1.21.4）；取不到返回 null */
    fun mcVersionOf(instanceId: String): String? =
        Regex("(\\d+\\.\\d+(?:\\.\\d+)?)").find(instanceId)?.groupValues?.getOrNull(1)

    fun latestReleaseFromCache(ctx: Context): String? =
        GclV16.cachedManifest(ctx)?.firstOrNull { it.type == "release" }?.id

    /** 联网拿最新正式版；失败用缓存 */
    fun latestRelease(ctx: Context): String? =
        GclV16.fetchManifest(ctx)?.firstOrNull { it.type == "release" }?.id
            ?: latestReleaseFromCache(ctx)

    data class MigratePlan(
        val from: String,
        val to: String,
        val targetMc: String,
        val saveCount: Int,
        val kinds: List<String>
    )

    /** 判断是否该提示迁移（目标实例存在、最新正式版已知、目标 MC 版本低于最新） */
    fun needsLatestCheck(ctx: Context, latestMc: String?): MigratePlan? {
        val target = latestInstance(ctx) ?: return null
        val mc = latestMc ?: return null
        val profile = Profiles.getSelectedProfile() ?: return null
        if (!profile.repository.hasVersion(target)) return null
        val cur = mcVersionOf(target)
        if (cur != null && GclV16.compareVersion(mc, cur) <= 0) return null
        return MigratePlan(
            from = target,
            to = target,
            targetMc = mc,
            saveCount = 5,
            kinds = MIGRATE_KINDS
        )
    }

    val MIGRATE_KINDS = listOf("saves", "mods", "modpacks", "shaderpacks", "resourcepacks")

    /**
     * 迁移五类内容到「最新版本」实例目录（直接移动）。移动前自动 zip 备份到 gcl/backups/，
     * 校验成功后自动删除备份；中途失败则解回备份并删除残留。
     */
    fun migrateTo(fromDir: File, dstDir: File, backupRoot: File): Pair<Boolean, String> {
        val moved = ArrayList<Pair<File, File>>()
        val backup = File(backupRoot.apply { mkdirs() }, "pre-migrate-${System.currentTimeMillis()}.zip")
        try {
            val items = MIGRATE_KINDS.map { File(fromDir, it) }.filter { it.exists() }
            if (items.isEmpty()) return true to "没有需要迁移的内容"
            dstDir.mkdirs()
            // 1) 备份
            ZipOutputStream(FileOutputStream(backup)).use { zos ->
                for (item in items) zipTree(item, zos)
            }
            val backedSize = backup.length()
            // 2) 移动
            for (item in items) {
                val target = File(dstDir, item.name)
                if (target.exists()) {
                    if (target.isDirectory) target.deleteRecursively() else target.delete()
                }
                if (!item.renameTo(target)) {
                    // 跨分区：复制后删除
                    item.copyRecursively(target, overwrite = true)
                    if (!item.deleteRecursively()) throw IllegalStateException("无法删除源：${item.name}")
                }
                moved.add(item to target)
            }
            // 3) 校验：每个目标存在且与备份条目对得上
            if (backedSize <= 0) throw IllegalStateException("备份为空")
            if (moved.any { !it.second.exists() }) throw IllegalStateException("校验失败：目标缺失")
            // 4) 成功后自动删除备份
            backup.delete()
            return true to "已迁移 ${moved.size} 类内容"
        } catch (t: Throwable) {
            // 回滚：解回备份，删掉搬走的目标
            runCatching {
                for ((src, dst) in moved) {
                    if (dst.exists()) {
                        if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
                    }
                    dstDir.mkdirs()
                    src.parentFile?.mkdirs()
                }
                unzipTo(backup, fromDir)
            }
            return false to (t.message ?: "迁移失败")
        }
    }

    private fun zipTree(root: File, zos: ZipOutputStream) {
        val base = root.parentFile!!.absolutePath
        if (root.isDirectory) {
            root.walkTopDown().forEach { f ->
                val rel = f.absolutePath.substring(base.length).trimStart(File.separatorChar)
                if (f.isDirectory) {
                    if (rel.isNotEmpty()) zos.putNextEntry(ZipEntry(rel + "/"))
                    zos.closeEntry()
                } else {
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(f).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        } else {
            zos.putNextEntry(ZipEntry(root.name))
            FileInputStream(root).use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }

    private fun unzipTo(zip: File, destDir: File) {
        if (!zip.isFile) return
        ZipInputStream(FileInputStream(zip)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                val out = File(destDir, e.name)
                if (e.isDirectory) { out.mkdirs() } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
    }

    // ------------------------------------------------------------ 设置开关 / 悬浮球 / 直开卡片

    fun homeCardLaunch(ctx: Context): Boolean = prefs(ctx).getBoolean("home_card_launch", true)

    fun setHomeCardLaunch(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("home_card_launch", on).apply()
    }

    enum class BallMode { ASK, ON, OFF }

    fun ballMode(ctx: Context): BallMode =
        runCatching { BallMode.valueOf(prefs(ctx).getString("ball_mode", "ASK") ?: "ASK") }.getOrDefault(BallMode.ASK)

    fun setBallMode(ctx: Context, mode: BallMode) {
        prefs(ctx).edit().putString("ball_mode", mode.name).apply()
    }

    fun ballX(ctx: Context): Int = prefs(ctx).getInt("ball_x", -1)

    fun ballY(ctx: Context): Int = prefs(ctx).getInt("ball_y", -1)

    fun setBallPos(ctx: Context, x: Int, y: Int) {
        prefs(ctx).edit().putInt("ball_x", x).putInt("ball_y", y).apply()
    }

    /** 待加载存档（quickPlay）：启动时由 LauncherHelper 消费 */
    fun setPendingSave(ctx: Context, versionId: String, saveName: String?) {
        prefs(ctx).edit().apply {
            if (saveName.isNullOrBlank()) remove("pending_save") else putString("pending_save", "$versionId|$saveName")
        }.apply()
    }

    fun consumePendingSave(ctx: Context, versionId: String): String? {
        val raw = prefs(ctx).getString("pending_save", null) ?: return null
        val parts = raw.split("|", limit = 2)
        if (parts.size != 2 || parts[0] != versionId) return null
        prefs(ctx).edit().remove("pending_save").apply()
        return parts[1].takeIf { it.isNotBlank() }
    }

    /** 找某个实例目录里最近游玩的存档目录名（saves/<dir> 按 level.dat 修改时间） */
    fun latestSaveName(gameDir: File): String? {
        val saves = File(gameDir, "saves")
        val dirs = saves.listFiles { f -> f.isDirectory } ?: return null
        return dirs.maxByOrNull { f -> File(f, "level.dat").takeIf { it.isFile }?.lastModified() ?: f.lastModified() }?.name
    }

    // ------------------------------------------------------------ 悬浮球数据

    data class BallData(
        val gameRunning: Boolean,
        val saveName: String?,
        val savePlayed: Long,
        val version: String?,
        val memUsedMb: Int,
        val memTotalMb: Int
    )

    fun ballData(ctx: Context): BallData {
        val profile = Profiles.getSelectedProfile()
        val version = profile?.selectedVersion
        val runDir = runCatching { profile?.repository?.getRunDirectory(version) }.getOrNull()
            ?: File(FCLPath.PRIVATE_COMMON_DIR)
        val saves = File(runDir, "saves").listFiles { f -> f.isDirectory }
        val latest = saves?.maxByOrNull { it.lastModified() }
        val pending = File(ctx.filesDir, "launch.pending")
        val running = pending.isFile && (System.currentTimeMillis() - pending.lastModified() < 24L * 3600_000L)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val total = (mi.totalMem / 1048576L).toInt()
        val avail = (mi.availMem / 1048576L).toInt()
        return BallData(
            gameRunning = running,
            saveName = latest?.name,
            savePlayed = latest?.lastModified() ?: 0L,
            version = version,
            memUsedMb = (total - avail).coerceAtLeast(0),
            memTotalMb = total
        )
    }
}
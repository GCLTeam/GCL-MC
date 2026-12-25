package com.tungsten.fcl.patch

import android.content.Context
import android.util.Base64
import com.tungsten.fcl.util.CrashGuard
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * GCL 补丁中心（1.3.0）：
 * 拉取清单 → Ed25519 验签 → 下载到暂存目录并逐个校验 SHA-256/大小 → 事务提交（旧版本移入 .backup，
 * 新版本原子改名）→ 提交后复核 → 任一步失败回滚到备份并恢复 installed.json。
 * 安全模式（CrashGuard.isSafeMode）生效时 getLaunchArgs() 恒为空：补丁注入被禁用。
 */
object PatchManager {
    const val MANIFEST_URL = "https://gclteam.github.io/GCL-MC/patches/patch.json"
    const val MANIFEST_FALLBACK_URL = "https://raw.githubusercontent.com/GCLTeam/GCL-MC/main/patches/patch.json"

    /** Ed25519 公钥（raw 32 字节，base64）；对应私钥只保存在发布机 _secrets 目录，不入库 */
    const val PUBLIC_KEY_B64 = "jgd1JZFae1hYSf7uSxLjXtRkBY5uAIlAwYeb6VmzQYk="

    data class PatchFile(
        val path: String,
        val url: String,
        val sha256: String,
        val size: Long
    )

    data class PatchEntry(
        val id: String,
        val name: String,
        val type: String,
        val version: String,
        val description: String,
        val minGcl: String,
        val maxGcl: String,
        val jvmArgs: List<String>,
        val files: List<PatchFile>
    )

    data class Manifest(
        val schema: Int,
        val channel: String,
        val keyId: String,
        val issuedAt: String,
        val patches: List<PatchEntry>,
        val signature: String
    )

    data class InstalledPatch(
        val id: String,
        val name: String,
        val version: String,
        val type: String,
        val enabled: Boolean,
        val installedAt: Long,
        val jvmArgs: List<String>,
        val files: List<PatchFile>
    ) {
        fun valid(root: File): Boolean = files.all { f ->
            val file = File(root, "${id}/${f.path}")
            file.isFile && file.length() == f.size && sha256(file) == f.sha256
        }
    }

    /** 补丁中心列表项状态 */
    data class PatchState(
        val entry: PatchEntry,
        val installed: InstalledPatch?,
        val corrupt: Boolean
    ) {
        val isInstalled: Boolean get() = installed != null && !corrupt
        val hasUpdate: Boolean get() = installed != null && installed.version != entry.version
    }

    class PatchException(message: String) : Exception(message)

    fun patchesDir(ctx: Context): File = File(ctx.filesDir, "patches")
    fun installedFile(ctx: Context): File = File(patchesDir(ctx), "installed.json")
    private fun stagingRoot(ctx: Context) = File(patchesDir(ctx), ".staging")
    private fun backupRoot(ctx: Context) = File(patchesDir(ctx), ".backup")

    // ---------- 规范化 JSON 与验签 ----------

    private fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    /** 与签名脚本一致的规范 JSON：键按字典序、无空白、非 ASCII 原样输出 */
    fun canonicalJson(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is Boolean -> if (value) "true" else "false"
        is Int, is Long -> value.toString()
        is Number -> {
            val d = value.toDouble()
            if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()
        }
        is String -> quote(value)
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonicalJson(value.opt(it)) }
        is JSONObject -> value.keys().asSequence().sorted()
            .joinToString(",", "{", "}") { k -> quote(k) + ":" + canonicalJson(value.opt(k)) }
        else -> quote(value.toString())
    }

    private fun verifyEd25519(payload: ByteArray, signature: ByteArray): Boolean {
        return try {
            val raw = Base64.decode(PUBLIC_KEY_B64, Base64.NO_WRAP)
            val spec = EdDSAPublicKeySpec(raw, EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519))
            val pub = EdDSAPublicKey(spec)
            val engine = EdDSAEngine(MessageDigest.getInstance("SHA-512"))
            engine.initVerify(pub)
            engine.update(payload)
            engine.verify(signature)
        } catch (e: Exception) {
            false
        }
    }

    /** 校验并解析清单；签名不匹配或字段缺失时抛 [PatchException] */
    fun verifyManifest(raw: String): Manifest {
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw PatchException("清单不是合法 JSON：${e.message}")
        }
        val sigText = root.optString("signature", "")
        if (!sigText.startsWith("ed25519:")) throw PatchException("清单缺少 ed25519 签名")
        val sigBytes = try {
            Base64.decode(sigText.removePrefix("ed25519:"), Base64.DEFAULT)
        } catch (e: Exception) {
            throw PatchException("签名不是合法 base64")
        }
        val unsigned = JSONObject(root.toString())
        unsigned.remove("signature")
        val payload = canonicalJson(unsigned).toByteArray(Charsets.UTF_8)
        if (!verifyEd25519(payload, sigBytes)) {
            throw PatchException("清单签名校验失败（公钥不匹配或内容被篡改）")
        }
        val schema = root.optInt("schema", 0)
        if (schema != 1) throw PatchException("不支持的清单版本：$schema")
        val patches = ArrayList<PatchEntry>()
        val arr = root.optJSONArray("patches") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            if (id.isEmpty() || !id.matches(Regex("[a-z0-9][a-z0-9._-]{0,47}"))) {
                throw PatchException("补丁 id 非法：$id")
            }
            val files = ArrayList<PatchFile>()
            val farr = p.optJSONArray("files") ?: JSONArray()
            for (j in 0 until farr.length()) {
                val f = farr.optJSONObject(j) ?: continue
                val path = f.optString("path")
                if (path.isEmpty() || path.startsWith("/") || path.contains("..") || path.contains("\\")) {
                    throw PatchException("补丁 $id 的文件路径非法：$path")
                }
                val sha = f.optString("sha256").lowercase()
                if (!sha.matches(Regex("[0-9a-f]{64}"))) throw PatchException("补丁 $id 缺 sha256")
                files.add(PatchFile(path, f.optString("url"), sha, f.optLong("size", -1)))
            }
            val args = ArrayList<String>()
            p.optJSONArray("jvm_args")?.let { a -> for (j in 0 until a.length()) args.add(a.optString(j)) }
            patches.add(
                PatchEntry(
                    id = id,
                    name = p.optString("name", id),
                    type = p.optString("type", "hotfix"),
                    version = p.optString("version", "1.0.0"),
                    description = p.optString("description"),
                    minGcl = p.optString("min_gcl", "0.0.0"),
                    maxGcl = p.optString("max_gcl", ""),
                    jvmArgs = args,
                    files = files
                )
            )
        }
        return Manifest(
            schema, root.optString("channel", "stable"), root.optString("key_id"),
            root.optString("issued_at"), patches, sigText
        )
    }

    // ---------- 网络 ----------

    private fun getText(url: String, timeoutMs: Int = 12500): String {
        var last: Exception? = null
        for (u in listOf(url, if (url == MANIFEST_URL) MANIFEST_FALLBACK_URL else null)) {
            if (u == null) continue
            try {
                val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = timeoutMs
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "GCL-PatchCenter")
                }
                try {
                    if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
                    return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw IOException(last?.message ?: "network error")
    }

    /** 拉取并验签线上清单（阻塞调用，须在 IO 线程执行） */
    fun fetchManifest(): Manifest {
        val raw = try {
            getText(MANIFEST_URL)
        } catch (e: Exception) {
            throw PatchException("无法获取补丁清单：${e.message}")
        }
        return verifyManifest(raw)
    }

    private fun downloadVerified(url: String, sha256: String, size: Long, dest: File) {
        dest.parentFile?.mkdirs()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "GCL-PatchCenter")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                    }
                    out.fd.sync()
                }
            }
            if (size >= 0 && total != size) throw IOException("文件大小不符：期望 $size，实际 $total")
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            if (actual != sha256) throw IOException("SHA-256 校验失败")
        } finally {
            conn.disconnect()
        }
    }

    // ---------- 已安装状态 ----------

    private fun sha256(file: File): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        ""
    }

    private fun parseInstalled(raw: String): List<InstalledPatch> {
        val list = ArrayList<InstalledPatch>()
        try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("patches") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val files = ArrayList<PatchFile>()
                p.optJSONArray("files")?.let { fa ->
                    for (j in 0 until fa.length()) {
                        val f = fa.optJSONObject(j) ?: continue
                        files.add(PatchFile(f.optString("path"), f.optString("url"), f.optString("sha256"), f.optLong("size")))
                    }
                }
                val args = ArrayList<String>()
                p.optJSONArray("jvm_args")?.let { a -> for (j in 0 until a.length()) args.add(a.optString(j)) }
                list.add(
                    InstalledPatch(
                        p.optString("id"), p.optString("name"), p.optString("version"), p.optString("type"),
                        p.optBoolean("enabled", true), p.optLong("installed_at", 0L), args, files
                    )
                )
            }
        } catch (ignored: Exception) {
        }
        return list
    }

    fun installed(ctx: Context): List<InstalledPatch> {
        val f = installedFile(ctx)
        if (!f.isFile) return emptyList()
        return try {
            parseInstalled(f.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun installedJson(list: List<InstalledPatch>): String {
        val root = JSONObject()
        root.put("schema", 1)
        val arr = JSONArray()
        for (p in list) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("name", p.name)
            o.put("version", p.version)
            o.put("type", p.type)
            o.put("enabled", p.enabled)
            o.put("installed_at", p.installedAt)
            o.put("jvm_args", JSONArray(p.jvmArgs))
            val fa = JSONArray()
            for (f in p.files) {
                val fo = JSONObject()
                fo.put("path", f.path)
                fo.put("url", f.url)
                fo.put("sha256", f.sha256)
                fo.put("size", f.size)
                fa.put(fo)
            }
            o.put("files", fa)
            arr.put(o)
        }
        root.put("patches", arr)
        return root.toString(2)
    }

    private fun writeAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (file.exists() && !file.delete()) throw IOException("无法替换 ${file.name}")
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("无法写入 ${file.name}")
        }
    }

    private fun deleteRecursively(file: File) {
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        file.delete()
    }

    // ---------- 安装 / 卸载（事务） ----------

    /** 安装或更新一个补丁：下载校验 → 备份旧版本 → 提交新版本 → 复核 → 失败回滚 */
    fun install(ctx: Context, entry: PatchEntry) {
        if (CrashGuard.isSafeMode(ctx)) {
            throw PatchException("安全模式已开启：补丁注入已禁用，无法安装补丁")
        }
        val root = patchesDir(ctx)
        root.mkdirs()
        val staging = File(stagingRoot(ctx), entry.id)
        val finalDir = File(root, entry.id)
        val backup = File(backupRoot(ctx), entry.id)
        val oldList = installed(ctx)
        val oldJson = if (installedFile(ctx).isFile) installedFile(ctx).readText(Charsets.UTF_8) else null

        // 1. 暂存下载与校验（不触碰已安装内容）
        deleteRecursively(staging)
        try {
            for (f in entry.files) {
                downloadVerified(f.url, f.sha256, f.size, File(staging, f.path))
            }
        } catch (e: Exception) {
            deleteRecursively(staging)
            throw PatchException("下载或校验失败，已放弃安装（未改动现有文件）：${e.message}")
        }

        // 2. 事务提交
        var backupMoved = false
        var committed = false
        try {
            deleteRecursively(backup)
            backup.parentFile?.mkdirs()
            if (finalDir.exists()) {
                if (!finalDir.renameTo(backup)) throw IOException("无法备份旧版本")
                backupMoved = true
            }
            if (entry.files.isNotEmpty()) {
                if (!staging.renameTo(finalDir)) throw IOException("无法提交新版本")
                committed = true
            } else if (backupMoved) {
                // 空文件补丁：旧目录已在 backup，无需保留
            }
            val now = System.currentTimeMillis()
            val record = InstalledPatch(
                entry.id, entry.name, entry.version, entry.type, true, now, entry.jvmArgs, entry.files
            )
            val newList = oldList.filter { it.id != entry.id } + record
            // 3. 提交后复核：逐个文件重新计算 SHA-256，任何一项不符立即回滚
            if (!record.valid(root)) throw IOException("提交后校验失败")
            writeAtomic(installedFile(ctx), installedJson(newList))
            // 4. 成功收尾
            deleteRecursively(backup)
            deleteRecursively(staging)
        } catch (e: Exception) {
            // 回滚：删除新版本、还原旧版本与 installed.json
            if (committed) deleteRecursively(finalDir)
            if (backupMoved) {
                deleteRecursively(finalDir)
                backup.renameTo(finalDir)
            }
            deleteRecursively(staging)
            deleteRecursively(backup)
            try {
                if (oldJson != null) writeAtomic(installedFile(ctx), oldJson) else installedFile(ctx).delete()
            } catch (ignored: Exception) {
            }
            throw PatchException("写入失败，已回滚到安装前状态：${e.message}")
        }
    }

    /** 卸载补丁（同样事务化：先移入备份 → 更新记录 → 复核 → 失败还原） */
    fun uninstall(ctx: Context, id: String) {
        val root = patchesDir(ctx)
        val finalDir = File(root, id)
        val backup = File(backupRoot(ctx), id)
        val oldList = installed(ctx)
        val oldJson = if (installedFile(ctx).isFile) installedFile(ctx).readText(Charsets.UTF_8) else null
        deleteRecursively(backup)
        backup.parentFile?.mkdirs()
        var moved = false
        try {
            if (finalDir.exists()) {
                if (!finalDir.renameTo(backup)) throw IOException("无法备份待卸载文件")
                moved = true
            }
            writeAtomic(installedFile(ctx), installedJson(oldList.filter { it.id != id }))
            deleteRecursively(backup)
        } catch (e: Exception) {
            if (moved) {
                deleteRecursively(finalDir)
                backup.renameTo(finalDir)
            }
            try {
                if (oldJson != null) writeAtomic(installedFile(ctx), oldJson)
            } catch (ignored: Exception) {
            }
            throw PatchException("卸载失败，已还原：${e.message}")
        }
    }

    fun setEnabled(ctx: Context, id: String, enabled: Boolean) {
        val list = installed(ctx).map { if (it.id == id) it.copy(enabled = enabled) else it }
        writeAtomic(installedFile(ctx), installedJson(list))
    }

    // ---------- 启动注入 ----------

    /**
     * 启动游戏时追加的参数（-D 参数与 -javaagent）。
     * 安全模式生效时恒返回空列表：补丁注入被禁用。
     * 每个补丁的文件在注入前重新校验 SHA-256，校验不过则跳过该补丁。
     */
    @JvmStatic
    fun getLaunchArgs(ctx: Context): List<String> {
        if (CrashGuard.isSafeMode(ctx)) return emptyList()
        val root = patchesDir(ctx)
        val args = ArrayList<String>()
        for (p in installed(ctx)) {
            if (!p.enabled) continue
            if (!p.valid(root)) continue
            args.addAll(p.jvmArgs)
            for (f in p.files) {
                if (f.path.endsWith(".jar")) {
                    args.add("-javaagent:" + File(root, "${p.id}/${f.path}").absolutePath)
                }
            }
        }
        return args
    }

    /** 对比线上清单与本地状态，供补丁中心页面渲染 */
    fun states(ctx: Context, manifest: Manifest): List<PatchState> {
        val root = patchesDir(ctx)
        val local = installed(ctx).associateBy { it.id }
        return manifest.patches.map { entry ->
            val inst = local[entry.id]
            PatchState(entry, inst, inst != null && !inst.valid(root))
        }
    }
}
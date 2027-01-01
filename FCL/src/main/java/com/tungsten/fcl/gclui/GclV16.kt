package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.tungsten.fcl.R
import com.tungsten.fclauncher.utils.FCLPath
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * GCL 1.6.0 新增能力的本地存储与数据工具（全部落在 GCL 配置目录，不污染游戏目录）：
 * - 外观贴图库（皮肤 / 图腾 / 披风 / 鞘翅 / 潜影盒）
 * - 版本别名
 * - 模组工程生成
 * - 更新检测与版本清单缓存
 */
object GclV16 {
    /** 外观类别：key、中文名、导出尺寸（宽×高）、是否走资源包 */
    enum class LookType(val key: String, val title: String, val w: Int, val h: Int, val packPath: String?) {
        SKIN("skin", "皮肤", 64, 64, null),
        TOTEM("totem", "图腾", 16, 16, "assets/minecraft/textures/item/totem_of_undying.png"),
        CAPE("cape", "披风", 64, 32, null),
        ELYTRA("elytra", "鞘翅", 64, 32, "assets/minecraft/textures/entity/elytra.png"),
        SHULKER("shulker", "潜影盒", 64, 64, "assets/minecraft/textures/entity/shulker/shulker_purple.png");

        companion object {
            fun of(key: String?): LookType = values().firstOrNull { it.key == key } ?: SKIN
        }
    }

    enum class Loader(val key: String, val title: String, val id: String) {
        FABRIC("fabric", "Fabric", "fabric"),
        QUILT("quilt", "Quilt", "quilt"),
        FORGE("forge", "Forge", "forge"),
        NEOFORGE("neoforge", "NeoForge", "neoforge");

        companion object {
            fun of(key: String?): Loader = values().firstOrNull { it.key == key } ?: FABRIC
        }
    }

    data class RemoteVer(val id: String, val type: String, val releaseTime: String)

    data class UpdateInfo(val latest: String, val url: String, val notes: String, val newer: Boolean, val apkUrl: String = "", val apkName: String = "", val apkSize: Long = 0L)

    private const val UPDATE_API = "https://api.github.com/repos/GCLTeam/GCL-MC/releases/latest"
    const val RELEASES_LATEST = "https://github.com/GCLTeam/GCL-MC/releases/latest"
    private const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    private const val MANIFEST_FALLBACK = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"

    fun gclDir(ctx: Context): File = File(FCLPath.FILES_DIR, "gcl").apply { mkdirs() }

    // ---------------------------------------------------------------- 外观贴图

    fun lookDir(ctx: Context, type: LookType): File =
        File(gclDir(ctx), "look/${type.key}").apply { mkdirs() }

    /** 当前选中的贴图文件名（prefs 中记录，例如 "skin_active"） */
    private fun activePref(ctx: Context): android.content.SharedPreferences =
        ctx.applicationContext.getSharedPreferences("gcl_look", Context.MODE_PRIVATE)

    fun activeName(ctx: Context, type: LookType): String? = activePref(ctx).getString(type.key, null)

    fun setActive(ctx: Context, type: LookType, name: String?) {
        activePref(ctx).edit().apply {
            if (name == null) remove(type.key) else putString(type.key, name)
        }.apply()
    }

    fun listLook(ctx: Context, type: LookType): List<File> =
        lookDir(ctx, type).listFiles { f -> f.isFile && f.name.endsWith(".png", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun saveLookBitmap(ctx: Context, type: LookType, name: String, bmp: Bitmap): File {
        val file = File(lookDir(ctx, type), if (name.endsWith(".png", true)) name else "$name.png")
        val scaled = if (bmp.width == type.w && bmp.height == type.h) bmp
        else Bitmap.createScaledBitmap(bmp, type.w, type.h, false)
        FileOutputStream(file).use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 100, out) }
        if (scaled !== bmp) scaled.recycle()
        return file
    }

    fun saveLookFile(ctx: Context, type: LookType, name: String, bytes: ByteArray): File {
        val file = File(lookDir(ctx, type), if (name.endsWith(".png", true)) name else "$name.png")
        file.writeBytes(bytes)
        return file
    }

    fun loadBitmap(file: File): Bitmap? = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()

    /**
     * 用「当前选中」的贴图生成资源包 zip（图腾 / 鞘翅 / 潜影盒），放到指定 .minecraft 目录的 resourcepacks/ 下。
     * 皮肤与披风由账号皮肤体系承载，不进资源包；未选中的类别跳过。
     */
    fun buildLookPack(ctx: Context, gameDir: File): Pair<File, List<String>> {
        val packDir = File(gameDir, "resourcepacks").apply { mkdirs() }
        val target = File(packDir, "GCL-Look.zip")
        val packed = mutableListOf<String>()
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            zos.putNextEntry(ZipEntry("pack.mcmeta"))
            val meta = JSONObject().put(
                "pack",
                JSONObject().put("pack_format", 34).put("description", "GCL 外观贴图资源包（由 GCL 用户自绘/导入贴图生成）")
            )
            zos.write(meta.toString().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            for (type in LookType.values()) {
                val path = type.packPath ?: continue
                val active = activeName(ctx, type) ?: continue
                val src = File(lookDir(ctx, type), active)
                if (!src.isFile) continue
                zos.putNextEntry(ZipEntry(path))
                zos.write(src.readBytes())
                zos.closeEntry()
                packed.add(type.title)
            }
        }
        if (packed.isEmpty()) {
            target.delete()
            return Pair(File(packDir, ""), packed)
        }
        return Pair(target, packed)
    }

    // ---------------------------------------------------------------- 版本别名

    fun aliasFile(ctx: Context): File = File(gclDir(ctx), "version-alias.json")

    fun aliasMap(ctx: Context): MutableMap<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            if (aliasFile(ctx).isFile) {
                val obj = JSONObject(aliasFile(ctx).readText(Charsets.UTF_8))
                obj.keys().forEach { k -> map[k] = obj.optString(k, "") }
            }
        }
        return map
    }

    fun alias(ctx: Context, versionId: String): String? =
        aliasMap(ctx)[versionId]?.takeIf { it.isNotBlank() }

    fun setAlias(ctx: Context, versionId: String, alias: String?) {
        val map = aliasMap(ctx)
        if (alias.isNullOrBlank()) map.remove(versionId) else map[versionId] = alias.trim()
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        aliasFile(ctx).writeText(obj.toString(2), Charsets.UTF_8)
    }

    /** 按版本 id / json 中的加载器特征识别四个模组加载器 */
    fun detectLoader(versionId: String): String? {
        val s = versionId.lowercase()
        return when {
            s.contains("neoforge") -> "NeoForge"
            s.contains("forge") -> "Forge"
            s.contains("quilt") -> "Quilt"
            s.contains("fabric") -> "Fabric"
            else -> null
        }
    }

    // ---------------------------------------------------------------- 模组工程生成

    /**
     * 生成示例模组源码＋构建脚本（不联网），已存在则整体覆盖。
     * 目录：<gcl>/modgen/<modid>/，返回工程目录。
     */
    fun generateMod(ctx: Context, loader: Loader, modName: String, modIdRaw: String, version: String, desc: String): File {
        val modId = modIdRaw.lowercase().replace(Regex("[^a-z0-9_]"), "_").ifBlank { "gcl_custom_mod" }
        val dir = File(gclDir(ctx), "modgen/$modId")
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        val safeDesc = desc.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")
        val safeName = modName.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")
        when (loader) {
            Loader.FABRIC, Loader.QUILT -> writeFabricLike(dir, loader, modId, safeName, version, safeDesc)
            Loader.FORGE -> writeForgeLike(dir, false, modId, safeName, version, safeDesc)
            Loader.NEOFORGE -> writeForgeLike(dir, true, modId, safeName, version, safeDesc)
        }
        File(dir, "build.sh").apply {
            writeText(
                "#!/usr/bin/env sh\n# GCL 自动生成的构建脚本：在装有 JDK 17 的电脑上执行，产物在 build/libs/\ncd \"\$(dirname \"\$0\")\" && ./gradlew build\n",
                Charsets.UTF_8
            )
        }
        File(dir, "build.bat").writeText(
            "@echo off\r\nrem GCL 自动生成的构建脚本：在装有 JDK 17 的电脑上双击执行，产物在 build\\libs\\\r\ncd /d %~dp0\r\ngradlew.bat build\r\n",
            Charsets.UTF_8
        )
        writeModCi(dir, modId)
        return dir
    }

    private fun writeFabricLike(dir: File, loader: Loader, modId: String, name: String, version: String, desc: String) {
        val srcDir = File(dir, "src/main/java/com/gcl/$modId").apply { mkdirs() }
        val resDir = File(dir, "src/main/resources").apply { mkdirs() }
        val loaderId = if (loader == Loader.QUILT) "quilt_loader" else "fabricloader"
        // fabric.mod.json（Quilt 兼容 fabric.mod.json；Quilt 额外写 quilt.mod.json）
        File(resDir, "fabric.mod.json").writeText(
            """
            {
              "schemaVersion": 1,
              "id": "$modId",
              "version": "$version",
              "name": "$name",
              "description": "$desc",
              "environment": "*",
              "entrypoints": { "main": ["com.gcl.$modId.${modId.toCamel()}Mod"] },
              "depends": { "$loaderId": "*" }
            }
            """.trimIndent(), Charsets.UTF_8
        )
        if (loader == Loader.QUILT) {
            File(resDir, "quilt.mod.json").writeText(
                """
                {
                  "schema_version": 1,
                  "quilt_loader": {
                    "group": "com.gcl",
                    "id": "$modId",
                    "version": "$version",
                    "metadata": { "name": "$name", "description": "$desc" },
                    "entrypoints": { "init": "com.gcl.$modId.${modId.toCamel()}Mod" }
                  }
                }
                """.trimIndent(), Charsets.UTF_8
            )
        }
        File(srcDir, "${modId.toCamel()}Mod.java").writeText(
            """
            package com.gcl.$modId;

            /** $name — 由 GCL 生成的基础模组入口。 */
            public class ${modId.toCamel()}Mod {
                public static final String MOD_ID = "$modId";
                public static final String MOD_NAME = "$name";
                public static final String MOD_VERSION = "$version";

                public void onInitialize() {
                    System.out.println("[" + MOD_NAME + "] v" + MOD_VERSION + " loaded");
                }
            }
            """.trimIndent(), Charsets.UTF_8
        )
        File(dir, "settings.gradle").writeText(
            "pluginManagement { repositories { mavenCentral(); maven { url 'https://maven.fabricmc.net/' } } }\nrootProject.name = '$modId'\n",
            Charsets.UTF_8
        )
        File(dir, "build.gradle").writeText(
            if (loader == Loader.QUILT) {
                """
                plugins { id 'org.quiltmc.loom' version '1.7-SNAPSHOT' }
                group = 'com.gcl'
                version = '$version'
                repositories { mavenCentral(); maven { url 'https://maven.quiltmc.org/repository/release/' } }
                dependencies { minecraft 'com.mojang:minecraft:1.20.1' }
                """.trimIndent()
            } else {
                """
                plugins { id 'fabric-loom' version '1.7-SNAPSHOT' }
                group = 'com.gcl'
                version = '$version'
                repositories { mavenCentral() }
                dependencies { minecraft 'com.mojang:minecraft:1.20.1' }
                """.trimIndent()
            }, Charsets.UTF_8
        )
        File(dir, "gradle.properties").writeText(
            "org.gradle.jvmargs=-Xmx2G\nmod_id=$modId\nmod_name=$name\nmod_version=$version\n",
            Charsets.UTF_8
        )
    }

    private fun writeForgeLike(dir: File, neo: Boolean, modId: String, name: String, version: String, desc: String) {
        val srcDir = File(dir, "src/main/java/com/gcl/$modId").apply { mkdirs() }
        val resDir = File(dir, "src/main/resources/META-INF").apply { mkdirs() }
        val loaderRange = if (neo) "[20.4,)" else "[47,)"
        val modsToml = if (neo) {
            """
            modLoader="javafml"
            loaderVersion="$loaderRange"
            license="GPL-3.0-or-later"

            [[mods]]
            modId="$modId"
            version="$version"
            displayName="$name"
            description="$desc"
            """.trimIndent()
        } else {
            """
            modLoader="javafml"
            loaderVersion="$loaderRange"
            license="GPL-3.0-or-later"

            [[mods]]
            modId="$modId"
            version="$version"
            displayName="$name"
            description="$desc"
            """.trimIndent()
        }
        File(resDir, "mods.toml").writeText(modsToml, Charsets.UTF_8)
        File(srcDir, "${modId.toCamel()}Mod.java").writeText(
            """
            package com.gcl.$modId;

            /** $name — 由 GCL 生成的基础模组入口（${if (neo) "NeoForge" else "Forge"}）。 */
            public class ${modId.toCamel()}Mod {
                public static final String MOD_ID = "$modId";
                public static final String MOD_NAME = "$name";
                public static final String MOD_VERSION = "$version";

                public ${modId.toCamel()}Mod() {
                    System.out.println("[" + MOD_NAME + "] v" + MOD_VERSION + " loaded");
                }
            }
            """.trimIndent(), Charsets.UTF_8
        )
        File(dir, "settings.gradle").writeText("rootProject.name = '$modId'\n", Charsets.UTF_8)
        if (neo) {
            File(dir, "build.gradle").writeText(
                """
                plugins { id 'net.neoforged.gradle.userdev' version '7.0.145' }
                group = 'com.gcl'
                version = '$version'
                repositories { mavenCentral() }
                dependencies { implementation 'net.neoforged:neoforge:21.1.1' }
                """.trimIndent(), Charsets.UTF_8
            )
        } else {
            File(dir, "build.gradle").writeText(
                """
                plugins { id 'net.minecraftforge.gradle' version '[6.0,6.2)' }
                group = 'com.gcl'
                version = '$version'
                repositories { mavenCentral() }
                minecraft { mappings channel: 'official' }
                dependencies { minecraft 'net.minecraftforge:forge:1.20.1-47.2.0' }
                """.trimIndent(), Charsets.UTF_8
            )
        }
        File(dir, "gradle.properties").writeText("org.gradle.jvmargs=-Xmx2G\nmod_id=$modId\nmod_version=$version\n", Charsets.UTF_8)
    }

    private fun String.toCamel(): String =
        split("_").filter { it.isNotEmpty() }.joinToString("") { it.replaceFirstChar { c -> c.uppercase() } }
            .ifBlank { "GclMod" }

    // ---------------------------------------------------------------- 更新检测

    fun currentVersion(ctx: Context): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0.0.0"
    }.getOrDefault("0.0.0")

    fun updateCacheFile(ctx: Context): File = File(gclDir(ctx), "update-check.json")

    /** 比较语义化版本：a > b 返回正数 */
    fun compareVersion(a: String, b: String): Int = GclUpdateRules.compareVersion(a, b)

    /** 读缓存结果（每次启动先用缓存显示），联网后再刷新 */
    fun cachedUpdate(ctx: Context): UpdateInfo? = runCatching {
        val f = updateCacheFile(ctx)
        if (!f.isFile) return null
        val o = JSONObject(f.readText(Charsets.UTF_8))
        val latest = o.optString("latest")
        val cur = currentVersion(ctx)
        val cachedName = o.optString("apkName")
        val abis = android.os.Build.SUPPORTED_ABIS?.toList() ?: emptyList()
        val abiOk = cachedName.isNotBlank() && GclUpdateRules.pickApkIndex(listOf(cachedName), abis) >= 0
        if (latest.isNullOrBlank() || !GclUpdateRules.isGclTag(latest)) null else UpdateInfo(latest, o.optString("url"), o.optString("notes"), GclUpdateRules.shouldPromptUpdate(latest, cur), if (abiOk) o.optString("apk") else "", cachedName, o.optLong("apkSize"))
    }.getOrNull()

    /** 联网检查 GitHub Releases 最新版本（阻塞，需在 IO 线程调用） */
    fun checkUpdate(ctx: Context): UpdateInfo? {
        val body = httpGet(UPDATE_API, 6000) ?: return null
        val o = JSONObject(body)
        val rawTag = o.optString("tag_name").trim()
        // GV1.0.24：只认 gv* 标签为安卓正式更新，桌面版 v1.8.2 等其它 tag 不再误触发安卓更新提示
        if (!GclUpdateRules.isGclTag(rawTag)) return null
        val tag = rawTag.trimStart('v', 'V')
        val url = o.optString("html_url")
        val notes = o.optString("body").take(400)
        if (tag.isBlank()) return null
        var apkUrl = ""; var apkName = ""; var apkSize = 0L
        runCatching {
            val assets = o.optJSONArray("assets")
            if (assets != null) {
                val apks = ArrayList<JSONObject>()
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", true)) apks.add(a)
                }
                val abis = android.os.Build.SUPPORTED_ABIS?.toList() ?: emptyList()
        val names = (0 until apks.length()).map { apks.getJSONObject(it).optString("name") }
                val idx = GclUpdateRules.pickApkIndex(names, abis)
                if (idx >= 0) {
                    val pick = apks.getJSONObject(idx)
                    apkUrl = pick.optString("browser_download_url"); apkName = pick.optString("name"); apkSize = pick.optLong("size")
                }
            }
        }
        val info = UpdateInfo(tag, url, notes, GclUpdateRules.shouldPromptUpdate(tag, currentVersion(ctx)), apkUrl, apkName, apkSize)
        runCatching {
            updateCacheFile(ctx).writeText(
                JSONObject().put("latest", tag).put("url", url).put("notes", notes)
                    .put("apk", apkUrl).put("apkName", apkName).put("apkSize", apkSize).toString(), Charsets.UTF_8
            )
        }
        return info
    }

    /**
     * GCL 1.7.5：手动「检查更新」的界面入口（旧 FCL UpdateChecker 已停用）。
     * 联网检查 GCL 自己的 GitHub Releases，弹窗告知结果；有新版本可直接跳到发布页。
     */
    fun checkUpdateUi(ctx: Context, silentIfLatest: Boolean = false) {
        Thread {
            val info = runCatching { checkUpdate(ctx) }.getOrNull()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching {
                    if (info == null) {
                        GclDialog.alert(ctx, "检查更新", "无法连接到 GitHub Releases，请检查网络后重试。")
                        return@post
                    }
                    if (info.newer) {
                        val sizeText = if (info.apkSize > 0) "安装包 ${String.format("%.1f", info.apkSize / 1048576.0)} MB。" else ""
                        GclDialog.confirm(ctx, "发现 GCL 新版本 ${info.latest}",
                            "当前版本 ${currentVersion(ctx)}。\n\n" +
                                (if (info.notes.isNotBlank()) info.notes.take(240) + "\n\n" else "") +
                                sizeText + "直接下载并在本机安装，不再跳浏览器。",
                            ok = if (info.apkUrl.isNotBlank()) "立即更新" else "去下载", cancel = "以后再说") {
                            if (info.apkUrl.isNotBlank()) downloadAndInstall(ctx, info) else openLatestRelease(ctx, info.url)
                        }
                    } else if (!silentIfLatest) {
                        GclDialog.alert(ctx, "检查更新", "当前已是最新版本 ${currentVersion(ctx)}。")
                    }
                }
            }
        }.start()
    }

    /** 应用内下载更新 APK 并调起系统安装器（不再跳 GitHub 网页） */
    fun downloadAndInstall(ctx: Context, info: UpdateInfo) {
        if (info.apkUrl.isBlank()) {
            openLatestRelease(ctx, info.url)
            return
        }
        val app = ctx.applicationContext
        val out = File(File(FCLPath.CACHE_DIR).apply { mkdirs() }, info.apkName.ifBlank { "GCL-update-${info.latest}.apk" })
        val ui = android.os.Handler(android.os.Looper.getMainLooper())
        var prog: GclDialog.Progress? = null
        ui.post { prog = GclDialog.progress(ctx, "正在下载更新 ${info.latest}", "正在连接…") }
        Thread {
            val err = runCatching {
                // 直连 GitHub 优先，失败或 10 秒无进展则换镜像再试
                val urls = listOf(info.apkUrl, "https://ghproxy.net/" + info.apkUrl, "https://gh-proxy.com/" + info.apkUrl)
                var lastErr: Throwable? = null
                for (u in urls) {
                    try {
                        val conn = (URL(u).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 10000; readTimeout = 20000; instanceFollowRedirects = true
                        }
                        conn.connect()
                        if (conn.responseCode !in 200..299) throw java.io.IOException("HTTP ${conn.responseCode}")
                        val total = conn.contentLengthLong
                        conn.inputStream.use { input ->
                            out.outputStream().use { output ->
                                val buf = ByteArray(64 * 1024); var done = 0L; var lastPct = -1
                                while (true) {
                                    val n = input.read(buf); if (n < 0) break
                                    output.write(buf, 0, n); done += n
                                    if (total > 0) {
                                        val pct = (done * 100 / total).toInt()
                                        if (pct != lastPct) {
                                            lastPct = pct
                                            ui.post {
                                                prog?.setProgress(pct)
                                                prog?.setMessage("$pct%  ${"%.1f".format(done / 1048576.0)} / ${"%.1f".format(total / 1048576.0)} MB")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (!GclUpdateRules.isExpectedApkSize(out.length(), info.apkSize)) {
                            throw java.io.IOException("安装包大小不符（已下载 ${out.length()} 字节，官方 ${info.apkSize} 字节）")
                        }
                        val head = ByteArray(4)
                        val headOk = out.inputStream().use { it.read(head) == 4 && GclUpdateRules.isZipApkHeader(head) }
                        if (!headOk) throw java.io.IOException("安装包文件头校验未通过（非有效 APK）")
                        lastErr = null
                        break
                    } catch (e: Throwable) {
                        lastErr = e
                        runCatching { out.delete() }
                    }
                }
                if (lastErr != null) throw lastErr
            }.exceptionOrNull()
            ui.post {
                prog?.dismiss()
                if (err != null) {
                    runCatching { out.delete() }
                    GclDialog.confirm(ctx, "更新下载失败", "下载安装包失败：${err.message ?: err.javaClass.simpleName}\n可以改用浏览器打开发布页手动下载。", ok = "打开网页", cancel = "关闭") {
                        openLatestRelease(ctx, info.url)
                    }
                } else {
                    installApk(ctx, out)
                }
            }
        }.start()
    }

    /** 调起系统安装器安装已下载的 APK */
    fun installApk(ctx: Context, apk: File) {
        runCatching {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getString(R.string.file_browser_provider), apk)
            intent.setDataAndType(uri, "application/vnd.android.package-archive")
            ctx.startActivity(intent)
        }.onFailure {
            GclDialog.alert(ctx, "安装失败", "无法调起系统安装器：${it.message}\n安装包已保存到 ${apk.absolutePath}")
        }
    }

    /** 打开 GCL 发布页（默认最新 Release，可传具体地址） */
    fun openLatestRelease(ctx: Context, url: String? = null) {
        runCatching {
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url?.takeIf { it.isNotBlank() } ?: RELEASES_LATEST))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // ---------------------------------------------------------------- 版本清单

    fun manifestCache(ctx: Context): File = File(gclDir(ctx), "vanilla-manifest.json")

    /** 拉取 Mojang 版本清单并缓存（阻塞，需在 IO 线程调用） */
    fun fetchManifest(ctx: Context): List<RemoteVer>? {
        val body = httpGet(MANIFEST_URL, 8000) ?: httpGet(MANIFEST_FALLBACK, 8000) ?: return null
        runCatching { manifestCache(ctx).writeText(body, Charsets.UTF_8) }
        return parseManifest(body)
    }

    fun cachedManifest(ctx: Context): List<RemoteVer>? = runCatching {
        val f = manifestCache(ctx)
        if (f.isFile) parseManifest(f.readText(Charsets.UTF_8)) else null
    }.getOrNull()

    private fun parseManifest(body: String): List<RemoteVer>? = runCatching {
        val arr: JSONArray = JSONObject(body).getJSONArray("versions")
        val list = ArrayList<RemoteVer>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(RemoteVer(o.getString("id"), o.optString("type", "release"), o.optString("releaseTime", "")))
        }
        list
    }.getOrNull()

    private fun httpGet(url: String, timeoutMs: Int): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("User-Agent", "GCL-Android")
            setRequestProperty("Accept", "application/json, */*")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    // ---------- 回炉补做 1：模组工程推 GitHub 自动出 jar ----------
    fun writeModCi(dir: File, modId: String) {
        val wf = File(dir, ".github/workflows/build-mod.yml").apply { parentFile?.mkdirs() }
        wf.writeText(
            "name: Build Mod Jar\n\n" +
            "on:\n  push:\n  workflow_dispatch:\n\n" +
            "jobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n" +
            "      - uses: actions/checkout@v4\n" +
            "      - uses: actions/setup-java@v4\n        with:\n          distribution: temurin\n          java-version: \"17\"\n" +
            "      - name: Build\n        run: gradle build --no-daemon\n" +
            "      - uses: actions/upload-artifact@v4\n        with:\n          name: " + modId + "-jar\n          path: build/libs/*.jar\n",
            Charsets.UTF_8
        )
        File(dir, "README-JAR.md").writeText(
            "# 出 jar 的两种方式\n\n" +
            "1. 把整个目录推到 GitHub 仓库，Actions 会自动构建，在运行记录里下载 " + modId + "-jar（解压即得 jar）。\n" +
            "2. 或在装有 JDK 17 的电脑上执行 build.sh / build.bat，产物在 build/libs/。\n",
            Charsets.UTF_8
        )
    }

    // ---------- 回炉补做 2：皮肤站登录并上传皮肤（Blessing Skin 兼容接口） ----------
    private fun httpText(conn: HttpURLConnection): String =
        (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

    fun uploadSkinToStation(baseUrl: String, email: String, password: String, playerName: String, file: File): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty() || email.isEmpty() || password.isEmpty() || playerName.isEmpty()) return "请填写皮肤站地址、账号、密码与角色名"
        if (!file.exists()) return "找不到贴图文件"
        val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
        // 1. 取 access_token
        val token: String
        val tokenErr: String
        run {
            var tk = ""; var er = ""
            runCatching {
                val conn = URL("$base/oauth/token").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"; conn.doOutput = true
                conn.connectTimeout = 15000; conn.readTimeout = 20000
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "GCL-Android")
                val body = "grant_type=password&username=${enc(email)}&password=${enc(password)}&client_id=blessing_skin_client&scope=${enc("User.Read Player.ReadWrite")}"
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val text = httpText(conn); conn.disconnect()
                val j = JSONObject(text)
                if (j.optString("access_token").isNotEmpty()) tk = j.optString("access_token")
                else er = j.optString("error_description").ifEmpty { j.optString("message").ifEmpty { "HTTP 登录失败" } }
            }.onFailure { er = it.message ?: "网络错误" }
            token = tk; tokenErr = er
        }
        if (token.isEmpty()) return "登录失败：$tokenErr"
        // 2. 找角色 pid
        var pid = -1
        runCatching {
            val conn = URL("$base/api/players?name=${enc(playerName)}").openConnection() as HttpURLConnection
            conn.connectTimeout = 15000; conn.readTimeout = 20000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "GCL-Android")
            val text = httpText(conn); conn.disconnect()
            val root = JSONObject(text)
            val arr = root.optJSONArray("data") ?: root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("name").equals(playerName, ignoreCase = true)) { pid = o.optInt("pid", o.optInt("id", -1)); break }
            }
        }
        if (pid < 0) return "未找到角色「$playerName」，请先在皮肤站创建角色"
        // 3. 上传皮肤（multipart）
        val boundary = "----GCL" + System.currentTimeMillis()
        val bytes = file.readBytes()
        val head = ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n").toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        return runCatching {
            val conn = URL("$base/api/players/$pid/texture?type=steve").openConnection() as HttpURLConnection
            conn.requestMethod = "PUT"; conn.doOutput = true
            conn.connectTimeout = 15000; conn.readTimeout = 30000
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "GCL-Android")
            conn.outputStream.use { it.write(head); it.write(bytes); it.write(tail) }
            val code = conn.responseCode
            val text = httpText(conn); conn.disconnect()
            if (code in 200..299) "上传成功：${file.name} → $playerName" else "上传失败（HTTP $code）"
        }.getOrElse { "上传出错：${it.message}" }
    }

    // ---------- 回炉补做 3：配置导出 / 导入 ----------
    fun configBackupDir(ctx: Context): File = File(gclDir(ctx), "backup").apply { mkdirs() }

    fun exportConfig(ctx: Context): File {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val out = File(configBackupDir(ctx), "gcl-config-$stamp.zip")
        val src = gclDir(ctx)
        ZipOutputStream(FileOutputStream(out)).use { zos ->
            src.walkTopDown().forEach { f ->
                if (f.isFile && f.absolutePath != out.absolutePath && !f.absolutePath.contains("/backup/")) {
                    val rel = f.relativeTo(src).path
                    zos.putNextEntry(ZipEntry(rel))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        return out
    }

    fun importConfig(ctx: Context): String {
        val zips = configBackupDir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".zip") }?.sortedByDescending { it.lastModified() } ?: emptyList()
        val zip = zips.firstOrNull() ?: return "没有可导入的配置备份，请先导出"
        val dst = gclDir(ctx)
        return runCatching {
            java.util.zip.ZipInputStream(zip.inputStream()).use { zis ->
                var e = zis.nextEntry
                val root = dst.canonicalPath
                while (e != null) {
                    if (!e.isDirectory) {
                        val f = File(dst, e.name)
                        if (f.canonicalPath.startsWith(root)) {
                            f.parentFile?.mkdirs()
                            f.outputStream().use { zis.copyTo(it) }
                        }
                    }
                    zis.closeEntry(); e = zis.nextEntry
                }
            }
            "已导入配置：${zip.name}"
        }.getOrElse { "导入失败：${it.message}" }
    }
}

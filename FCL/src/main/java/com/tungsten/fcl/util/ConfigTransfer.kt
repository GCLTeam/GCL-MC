package com.tungsten.fcl.util

import android.content.Context
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.theme.ThemeEngine
import com.tungsten.fcllibrary.util.LocaleUtils
import org.json.JSONObject
import java.io.File

/**
 * 手机 ↔ 电脑配置交接（gcl-config.json），字段与 desktop/src-tauri（GclConfig）逐项对齐：
 * version / account_name / java_path / game_dir / renderer / theme / language。
 * 读写通过 SAF（系统文件选择器）返回的 Uri 完成，不申请额外存储权限。
 */
object ConfigTransfer {
    const val FILE_NAME = "gcl-config.json"

    data class GclConfig(
        val version: String,
        val accountName: String?,
        val javaPath: String?,
        val gameDir: String?,
        val renderer: String?,
        val theme: String?,
        val language: String?
    )

    private val LANG_CODES = listOf(
        "system", "en-US", "zh-CN", "ru", "pt-BR", "fa", "uk", "de", "zh-HK", "ja", "tr", "zh-TW"
    )

    private val THEME_CODES = listOf("auto", "light", "dark")

    fun versionName(): String = try {
        com.tungsten.fcl.BuildConfig.VERSION_NAME
    } catch (e: Throwable) {
        "unknown"
    }

    private fun languageCode(index: Int): String = LANG_CODES.getOrElse(index) { "system" }
    private fun languageIndex(code: String): Int {
        val normalized = code.trim().replace('_', '-')
        val i = LANG_CODES.indexOfFirst { it.equals(normalized, ignoreCase = true) }
        if (i >= 0) return i
        val lower = normalized.lowercase()
        return when {
            lower.startsWith("zh-cn") || lower == "zh" -> 2
            lower.startsWith("zh-hk") || lower.startsWith("zh-hant-hk") -> 8
            lower.startsWith("zh-tw") -> 11
            lower.startsWith("en") -> 1
            lower.startsWith("ru") -> 3
            lower.startsWith("pt") -> 4
            lower.startsWith("fa") -> 5
            lower.startsWith("uk") -> 6
            lower.startsWith("de") -> 7
            lower.startsWith("ja") -> 9
            lower.startsWith("tr") -> 10
            else -> 0
        }
    }

    fun build(ctx: Context): GclConfig {
        val profile = Profiles.getSelectedProfile()
        val setting = runCatching { profile.globalVersionSetting }.getOrNull()
        val account = Accounts.getSelectedAccount()
        val theme = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("themeMode", 0)
        return GclConfig(
            version = versionName(),
            accountName = account?.username ?: account?.character,
            javaPath = setting?.java,
            gameDir = runCatching { profile.gameDir.absolutePath }.getOrNull() ?: com.tungsten.fclauncher.utils.FCLPath.SHARED_COMMON_DIR,
            renderer = setting?.renderer,
            theme = THEME_CODES.getOrElse(theme) { "auto" },
            language = languageCode(LocaleUtils.getLanguage(ctx))
        )
    }

    fun toJson(ctx: Context): String {
        val c = build(ctx)
        val o = JSONObject()
        o.put("version", c.version)
        o.put("account_name", c.accountName ?: JSONObject.NULL)
        o.put("java_path", c.javaPath ?: JSONObject.NULL)
        o.put("game_dir", c.gameDir ?: JSONObject.NULL)
        o.put("renderer", c.renderer ?: JSONObject.NULL)
        o.put("theme", c.theme ?: JSONObject.NULL)
        o.put("language", c.language ?: JSONObject.NULL)
        return o.toString(2) + "\n"
    }

    fun parse(raw: String): GclConfig {
        val o = JSONObject(raw)
        fun opt(name: String): String? {
            if (!o.has(name) || o.isNull(name)) return null
            val s = o.optString(name)
            return s.ifEmpty { null }
        }
        // 必须带 version 字段，防止误导入任意 JSON
        val version = opt("version") ?: throw IllegalArgumentException("缺少 version 字段，不是 GCL 配置文件")
        return GclConfig(
            version = version,
            accountName = opt("account_name"),
            javaPath = opt("java_path"),
            gameDir = opt("game_dir"),
            renderer = opt("renderer"),
            theme = opt("theme"),
            language = opt("language")
        )
    }

    /** 把已解析的配置应用到当前设备；返回逐项结果说明（部分字段不可用只跳过、不中断） */
    fun apply(ctx: Context, cfg: GclConfig): String {
        val result = StringBuilder()
        // 1. 账号：按用户名 / 角色名匹配已存在账户
        if (!cfg.accountName.isNullOrBlank()) {
            val account = Accounts.getAccounts().firstOrNull {
                it.username == cfg.accountName || it.character == cfg.accountName
            }
            if (account != null) {
                Accounts.setSelectedAccount(account)
                result.append("账号：已切换到 ${account.character ?: account.username}\n")
            } else {
                result.append("账号：本机没有「${cfg.accountName}」，已跳过\n")
            }
        }
        val profile = Profiles.getSelectedProfile()
        // 2. Java 路径
        if (!cfg.javaPath.isNullOrBlank()) {
            runCatching { profile.globalVersionSetting.java = cfg.javaPath }
                .onSuccess { result.append("Java：${cfg.javaPath}\n") }
                .onFailure { result.append("Java：设置失败（${it.message}）\n") }
        }
        // 3. 游戏目录
        if (!cfg.gameDir.isNullOrBlank()) {
            val dir = File(cfg.gameDir)
            runCatching {
                if (dir != profile.gameDir) {
                    if (!dir.exists() && !dir.mkdirs()) error("目录不可用")
                    profile.gameDir = dir
                }
            }.onSuccess { result.append("游戏目录：${dir.absolutePath}\n") }
                .onFailure { result.append("游戏目录：不可用，已跳过（${it.message}）\n") }
        }
        // 4. 渲染器
        if (!cfg.renderer.isNullOrBlank()) {
            val renderer = runCatching { com.mio.manager.RendererManager.findRenderer(cfg.renderer) }.getOrNull()
            if (renderer != null) {
                profile.globalVersionSetting.renderer = renderer.id
                result.append("渲染器：${renderer.des}\n")
            } else {
                result.append("渲染器：本机不支持 ${cfg.renderer}，已跳过\n")
            }
        }
        // 5. 主题
        if (!cfg.theme.isNullOrBlank()) {
            val idx = THEME_CODES.indexOfFirst { it.equals(cfg.theme, ignoreCase = true) }
            if (idx >= 0) {
                ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putInt("themeMode", idx).apply()
                AppCompatDelegate.setDefaultNightMode(
                    when (idx) {
                        1 -> AppCompatDelegate.MODE_NIGHT_NO
                        2 -> AppCompatDelegate.MODE_NIGHT_YES
                        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    }
                )
                ThemeEngine.getInstance().refreshTheme()
                result.append("主题：${THEME_CODES[idx]}\n")
            }
        }
        // 6. 语言
        if (!cfg.language.isNullOrBlank()) {
            val idx = languageIndex(cfg.language)
            if (idx != LocaleUtils.getLanguage(ctx)) {
                LocaleUtils.changeLanguage(ctx, idx)
                result.append("语言：${languageCode(idx)}（界面将重建生效）\n")
            } else {
                result.append("语言：${languageCode(idx)}（未变化）\n")
            }
        }
        return result.toString().trim().ifEmpty { "没有可应用的字段" }
    }

    fun exportTo(ctx: Context, uri: Uri): String {
        val json = toJson(ctx)
        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("无法打开输出文件")
        out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        return json
    }

    /** 读取并应用配置；返回结果说明。language 变化时调用方负责 recreate */
    fun importFrom(ctx: Context, uri: Uri): String {
        val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("无法读取所选文件")
        if (raw.length > 64 * 1024) error("文件过大，不是 GCL 配置")
        val cfg = parse(raw)
        val before = LocaleUtils.getLanguage(ctx)
        val msg = apply(ctx, cfg)
        val langChanged = LocaleUtils.getLanguage(ctx) != before
        return msg + if (langChanged) "\nLANG_CHANGED" else ""
    }
}
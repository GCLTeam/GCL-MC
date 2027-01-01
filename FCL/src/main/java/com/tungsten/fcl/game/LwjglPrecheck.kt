package com.tungsten.fcl.game

import java.io.File

/**
 * GV1.0.3 启动前 LWJGL 运行库预检纯规则（纯 JVM，无 Android 依赖，供单元测试直接调用）。
 * 背景：APK 只内置 LWJGL 3.4.1，DefaultLauncher 将多数 MC 版本映射到运行时目录中的 3.3.3；
 * 若 3.3.3 缺失，旧版只打 warning 后继续启动导致 native 崩溃。启动前先走本规则检查并补齐。
 */
object LwjglPrecheck {
    const val TARGET_333: String = "3.3.3"
    const val TARGET_341: String = "3.4.1"
    const val VERSION_MARKER_333: String = "1795350577220"

    /** 与 DefaultLauncher 一致的目标目录映射：>=3.4.1 用内置 3.4.1，其余统一 3.3.3 */
    fun resolveVersion(requested: String?): String {
        val parts = requested?.trim()?.split('.') ?: return TARGET_333
        if (parts.isEmpty() || parts[0].isEmpty()) return TARGET_333
        val nums = IntArray(3) { i ->
            if (i < parts.size) parts[i].takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0 else 0
        }
        val atLeast341 = nums[0] > 3 || (nums[0] == 3 && (nums[1] > 4 || (nums[1] == 4 && nums[2] >= 1)))
        return if (atLeast341) TARGET_341 else TARGET_333
    }

    fun versionDir(runtimeRoot: String, version: String): File = File(runtimeRoot, version)

    fun jarFile(runtimeRoot: String, version: String): File = File(versionDir(runtimeRoot, version), "lwjgl.jar")

    fun isJarPresent(runtimeRoot: String, version: String): Boolean =
        runCatching { jarFile(runtimeRoot, version).isFile }.getOrDefault(false)

    fun isVersionMarked(runtimeRoot: String, version: String, expectedMarker: String): Boolean = runCatching {
        val vf = File(versionDir(runtimeRoot, version), "version")
        vf.isFile && vf.readText(Charsets.UTF_8).trim() == expectedMarker
    }.getOrDefault(false)

    fun isReady(runtimeRoot: String, version: String, expectedMarker: String): Boolean =
        isJarPresent(runtimeRoot, version) && isVersionMarked(runtimeRoot, version, expectedMarker)

    fun buildFailureMessage(version: String, detail: String?): String {
        val base = "游戏运行库 LWJGL $version 缺失，自动下载未完成。请检查网络后重试启动，或前往「设置 → 运行环境」手动安装 LWJGL $version。"
        return if (detail.isNullOrBlank()) base else "$base\n原因：$detail"
    }
}

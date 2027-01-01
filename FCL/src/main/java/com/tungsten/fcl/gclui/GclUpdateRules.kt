package com.tungsten.fcl.gclui

/**
 * GV1.0.24 检查更新与安装包大小校验规则（纯 JVM，不依赖 Android，供单元测试直接验证）。
 */
object GclUpdateRules {
    /** 只认 GCL 安卓正式标签 gv*（大小写不敏感）；桌面版 v1.8.2 等其它 tag 不算安卓新版本 */
    fun isGclTag(tag: String): Boolean = tag.trim().startsWith("gv", ignoreCase = true)

    // S 指定本周收官版名为 GV1.0.3，但已发版序列为 GV1.0.24（versionCode 100024）。
    // 应用内 versionName 与 tag 统一映射为 [1, 0, 30]：既高于 1.0.24 让旧版收到更新，又低于 1.1 大版本；
    // versionCode=100030 同步满足 Android 覆盖安装递增要求。
    private fun versionParts(s: String): List<Int> {
        val t = s.trim()
        if (t.equals("gv1.0.3", ignoreCase = true)) return listOf(1, 0, 30)
        return t.replace(Regex("^[^0-9]*"), "").split("-")[0].split(".").mapNotNull { it.trim().toIntOrNull() }
    }

    /** 比较语义化版本：a > b 返回正数（与旧 compareVersion 规则一致） */
    fun compareVersion(a: String, b: String): Int {
        val pa = versionParts(a)
        val pb = versionParts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    fun shouldPromptUpdate(tag: String, currentVersion: String): Boolean =
        isGclTag(tag) && compareVersion(tag, currentVersion) > 0

    /** 官方给出安装包大小时必须严格相等（防半截包进安装器）；未给出大小时退回非空判断 */
    fun isExpectedApkSize(actualBytes: Long, expectedBytes: Long): Boolean =
        if (expectedBytes > 0L) actualBytes == expectedBytes else actualBytes > 0L

    /**
     * 按设备 supportedAbis 优先级挑选 APK 资产索引；严格匹配 ABI 边界（x86 不会命中 x86_64），
     * 全部不匹配时返回 -1，调用方应退回发布页下载而不是误装其它架构包。
     */
    fun pickApkIndex(apkNames: List<String>, supportedAbis: List<String>): Int {
        if (apkNames.isEmpty() || supportedAbis.isEmpty()) return -1
        for (abiRaw in supportedAbis) {
            val abi = abiRaw.lowercase()
            val aliases = when (abi) {
                "arm64-v8a" -> listOf("arm64-v8a", "arm64")
                "armeabi-v7a" -> listOf("armeabi-v7a", "arm32")
                "x86_64" -> listOf("x86_64", "amd64")
                "x86" -> listOf("x86", "i686")
                else -> listOf(abi)
            }
            for (alias in aliases) {
                apkNames.forEachIndexed { idx, name ->
                    val base = name.lowercase().removeSuffix(".apk")
                    val dashLast = base.substringAfterLast('-')
                    val underLast = base.substringAfterLast('_')
                    if (base.endsWith("-$alias") || dashLast == alias || underLast == alias) return idx
                }
            }
        }
        return -1
    }

    /** APK 本质是 ZIP 包，前 4 字节必须是本地文件头 PK\x03\x04（拦截 CDN 错误页 HTML） */
    fun isZipApkHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
}

package com.tungsten.fcl.gclui

/**
 * GV1.0.24 检查更新与安装包大小校验规则（纯 JVM，不依赖 Android，供单元测试直接验证）。
 */
object GclUpdateRules {
    /** 只认 GCL 安卓正式标签 gv*（大小写不敏感）；桌面版 v1.8.2 等其它 tag 不算安卓新版本 */
    fun isGclTag(tag: String): Boolean = tag.trim().startsWith("gv", ignoreCase = true)

    private fun versionParts(s: String): List<Int> =
        s.trim().replace(Regex("^[^0-9]*"), "").split("-")[0].split(".").mapNotNull { it.trim().toIntOrNull() }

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
}

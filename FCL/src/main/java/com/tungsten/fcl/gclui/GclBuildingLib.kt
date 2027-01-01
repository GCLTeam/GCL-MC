package com.tungsten.fcl.gclui

import java.net.URLEncoder

/**
 * 在线建筑库（GCL 开源结构库）的地址与落地规则。
 * 纯 JVM 代码（不依赖 Android API），由 GclBuildingLibTest 做回归测试。
 *
 * GV1.0.23 修复（2027-01-01 实测发现，首发包全部下载失败）：
 * 1. index.json 的 file 字段相对结构库的 files/ 目录（如 mechanical/piston_door2x2.schem），
 *    首发包直接拼在 buildings/ 后面，29 条全部 404；现统一拼 files/。
 * 2. OpenBagTwo 的 4 条 file 含空格（如 openbagtwo/AChromoss v0.4.litematic），原样拼 URL 被服务端回 400；
 *    现逐段做百分号编码（空格 → %20）。
 * 3. ghproxy.net / gh-proxy.com 只代理 github.com 与 raw.githubusercontent.com，不代理 *.github.io
 *    （实测分别 403 / 404），首发包的镜像回退对结构库无效；现镜像改走 raw.githubusercontent.com
 *    的 gh-pages 分支（直连、经 ghproxy.net、经 gh-proxy.com）与 jsDelivr。
 */
object GclBuildingLib {
    private const val BASE = "https://gclteam.github.io/GCL-MC/buildings/"
    private const val RAW = "https://raw.githubusercontent.com/GCLTeam/GCL-MC/gh-pages/buildings/"
    private const val JSDELIVR = "https://cdn.jsdelivr.net/gh/GCLTeam/GCL-MC@gh-pages/buildings/"

    /** 结构文件的镜像根，顺序即尝试顺序（官网 Pages 直连之后依次尝试）。 */
    val MIRRORS: List<String> = listOf(
        RAW,
        "https://ghproxy.net/$RAW",
        "https://gh-proxy.com/$RAW",
        JSDELIVR
    )

    /** 逐段百分号编码（空格 → %20，其余按 UTF-8），保留 "/" 分隔。 */
    fun encodePath(path: String): String = path.split('/').joinToString("/") { seg ->
        URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
    }

    /** 某个结构文件的全部候选地址：第 1 项为官网 Pages 直连，其后为各镜像。 */
    fun fileUrls(file: String): List<String> {
        val rel = "files/" + encodePath(file.trimStart('/'))
        return listOf(BASE + rel) + MIRRORS.map { it + rel }
    }

    /** 索引文件的全部候选地址：第 1 项为官网 Pages 直连，其后为各镜像。 */
    fun indexUrls(): List<String> {
        val rel = "index.json"
        return listOf(BASE + rel) + MIRRORS.map { it + rel }
    }

    /**
     * 下载到本机建筑库的分类子目录名（与结构包 zip 内目录一致，如「机械与活塞」）。
     * 去掉路径分隔符等文件系统非法字符；为空时落到「开源结构库」。
     */
    fun categoryDir(category: String): String {
        val s = category.trim().map { ch ->
            if (ch in "\\/:*?\"<>|" || ch.code < 0x20) '_' else ch
        }.joinToString("")
        return s.ifBlank { "开源结构库" }
    }
}

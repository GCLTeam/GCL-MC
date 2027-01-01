package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GV1.0.23 回归：在线建筑库（GCL 开源结构库）的地址与落地规则。
 * 覆盖 2027-01-01 实测发现的三个缺陷：
 * 索引 file 字段相对 files/ 目录、含空格文件名未编码、镜像不代理 github.io。
 */
class GclBuildingLibTest {

    @Test
    fun plainPathGoesUnderFilesDir() {
        assertEquals(
            "https://gclteam.github.io/GCL-MC/buildings/files/mechanical/piston_door2x2.schem",
            GclBuildingLib.fileUrls("mechanical/piston_door2x2.schem").first()
        )
    }

    @Test
    fun spacesInFileNameArePercentEncoded() {
        val urls = GclBuildingLib.fileUrls("openbagtwo/AChromoss v0.4.litematic")
        assertEquals(
            "https://gclteam.github.io/GCL-MC/buildings/files/openbagtwo/AChromoss%20v0.4.litematic",
            urls.first()
        )
        assertTrue(urls.all { it.contains("/files/openbagtwo/AChromoss%20v0.4.litematic") })
        assertFalse(urls.any { it.contains(" ") })
    }

    @Test
    fun fileUrlsKeepDirectFirstThenReachableMirrors() {
        val urls = GclBuildingLib.fileUrls("showcase/dff.schem")
        assertEquals(5, urls.size)
        assertTrue(urls[0].startsWith("https://gclteam.github.io/GCL-MC/buildings/files/"))
        assertTrue(urls[1].startsWith("https://raw.githubusercontent.com/GCLTeam/GCL-MC/gh-pages/buildings/files/"))
        assertTrue(urls[2].startsWith("https://ghproxy.net/https://raw.githubusercontent.com/"))
        assertTrue(urls[3].startsWith("https://gh-proxy.com/https://raw.githubusercontent.com/"))
        assertTrue(urls[4].startsWith("https://cdn.jsdelivr.net/gh/GCLTeam/GCL-MC@gh-pages/buildings/files/"))
        // 镜像不得再出现不代理 github.io 的写法（实测 ghproxy.net 403 / gh-proxy.com 404）
        assertFalse(urls.any { it.contains("ghproxy.net/https://gclteam.github.io") })
        assertFalse(urls.any { it.contains("gh-proxy.com/https://gclteam.github.io") })
        assertEquals(urls.size, urls.toSet().size)
    }

    @Test
    fun indexUrlsCoverDirectAndMirrors() {
        val urls = GclBuildingLib.indexUrls()
        assertEquals("https://gclteam.github.io/GCL-MC/buildings/index.json", urls.first())
        assertEquals(5, urls.size)
        assertTrue(urls.all { it.endsWith("/buildings/index.json") })
        assertEquals(urls.size, urls.toSet().size)
    }

    @Test
    fun encodePathKeepsSlashesAndEncodesEachSegment() {
        assertEquals("a/b/c.schem", GclBuildingLib.encodePath("a/b/c.schem"))
        assertEquals("dir/x%20y%20v1.litematic", GclBuildingLib.encodePath("dir/x y v1.litematic"))
    }

    @Test
    fun categoryDirIsSafeFolderName() {
        assertEquals("机械与活塞", GclBuildingLib.categoryDir("机械与活塞"))
        assertEquals("建筑·投影", GclBuildingLib.categoryDir(" 建筑·投影 "))
        assertEquals("开源结构库", GclBuildingLib.categoryDir(""))
        assertEquals("a_b_c", GclBuildingLib.categoryDir("a/b:c"))
        assertEquals("a_b", GclBuildingLib.categoryDir("a\\b"))
    }
}

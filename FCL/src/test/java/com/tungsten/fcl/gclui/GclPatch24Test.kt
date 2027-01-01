package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** GV1.0.24 非视觉补丁回归测试（纯 JVM，不依赖 Android） */
class GclPatch24Test {

    @Test
    fun updateOnlyAcceptsGvTags() {
        assertTrue(GclUpdateRules.isGclTag("gv1.0.24"))
        assertTrue(GclUpdateRules.isGclTag("GV1.0.24"))
        assertFalse(GclUpdateRules.isGclTag("v1.8.2"))
        assertFalse(GclUpdateRules.isGclTag("1.8.2"))
        assertFalse(GclUpdateRules.isGclTag("desktop-1.8.2"))
        assertFalse(GclUpdateRules.isGclTag(""))

        assertTrue(GclUpdateRules.shouldPromptUpdate("gv1.0.24", "GV1.0.23"))
        assertFalse(GclUpdateRules.shouldPromptUpdate("v1.8.2", "GV1.0.23"))
        assertFalse(GclUpdateRules.shouldPromptUpdate("gv1.0.23", "GV1.0.23"))
        assertFalse(GclUpdateRules.shouldPromptUpdate("gv1.0.21", "GV1.0.23"))

        assertEquals(0, GclUpdateRules.compareVersion("gv1.0.24", "1.0.24"))
        assertTrue(GclUpdateRules.compareVersion("gv1.0.24", "GV1.0.23") > 0)
    }

    @Test
    fun apkDownloadChecksOfficialSize() {
        assertFalse(GclUpdateRules.isExpectedApkSize(99L * 1024 * 1024, 100L * 1024 * 1024))
        assertFalse(GclUpdateRules.isExpectedApkSize(0L, 100L * 1024 * 1024))
        assertFalse(GclUpdateRules.isExpectedApkSize(101L * 1024 * 1024, 100L * 1024 * 1024))
        assertTrue(GclUpdateRules.isExpectedApkSize(100L * 1024 * 1024, 100L * 1024 * 1024))
        assertTrue(GclUpdateRules.isExpectedApkSize(12345L, 0L))
        assertFalse(GclUpdateRules.isExpectedApkSize(0L, 0L))
    }

    @Test
    fun tsvCoversKeyCommonLabels() {
        val f = listOf(
            File("src/main/assets/gclui_i18n_en.tsv"),
            File("FCL/src/main/assets/gclui_i18n_en.tsv")
        ).first { it.isFile }
        val map = mutableMapOf<String, String>()
        f.readLines(Charsets.UTF_8).forEach { line ->
            if (line.isNotBlank() && !line.startsWith("#")) {
                val t = line.indexOf('\t')
                if (t > 0) map[line.substring(0, t)] = line.substring(t + 1)
            }
        }
        val must = mapOf(
            "联机" to "Online",
            "在线建筑库" to "Online Structure Library",
            "建筑列表" to "Buildings",
            "下载任务" to "Download Tasks",
            "版本下载" to "Version Download",
            "方向" to "Direction",
            "世界存档" to "World Saves"
        )
        must.forEach { (zh, en) -> assertEquals("词条 $zh", en, map[zh]) }
    }

    @Test
    fun aboutWhatsNewUpdatedTo1024() {
        val enFile = listOf(File("src/main/res/values/strings.xml"), File("FCL/src/main/res/values/strings.xml")).first { it.isFile }
        val zhFile = listOf(File("src/main/res/values-zh/strings.xml"), File("FCL/src/main/res/values-zh/strings.xml")).first { it.isFile }
        val en = enFile.readText(Charsets.UTF_8)
        val zh = zhFile.readText(Charsets.UTF_8)
        assertTrue(en.contains("<string name=\"gcl_about_whats_new\">Changes in GV1.0.24</string>"))
        assertTrue(zh.contains("<string name=\"gcl_about_whats_new\">GV1.0.24 更新内容</string>"))
        val blockEn = en.substringAfter("<string name=\"gcl_about_whats_new\">").substringBefore("<string name=\"gcl_about_project\">")
        val blockZh = zh.substringAfter("<string name=\"gcl_about_whats_new\">").substringBefore("<string name=\"gcl_about_project\">")
        assertFalse(blockEn.contains("GV1.0.21"))
        assertFalse(blockZh.contains("GV1.0.21"))
    }
}

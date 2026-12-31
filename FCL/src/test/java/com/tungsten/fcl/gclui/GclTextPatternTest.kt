package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * GV1.0.21：含变量拼接串英文模板表回归（纯 JVM）。
 * 盯住：表在、行格式对（两列 TAB）、行数不少于 76、右列不夹中文、占位符数量左右一致、运行时可正确回填变量。
 */
class GclTextPatternTest {

    private val han = Regex("[\\u4e00-\\u9fff]")

    private fun tsv(): File = listOf(
        File("src/main/assets/gclui_i18n_en_patterns.tsv"),
        File("FCL/src/main/assets/gclui_i18n_en_patterns.tsv")
    ).firstOrNull { it.isFile } ?: error("gclui_i18n_en_patterns.tsv not found")

    private fun lines() = tsv().readLines(Charsets.UTF_8)

    @Test
    fun patternCatalogIsWellFormed() {
        val rows = lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue("模板条目不应少于 76，实际 ${rows.size}", rows.size >= 76)
        val keys = HashSet<String>()
        rows.forEach { raw ->
            val tab = raw.indexOf('\t')
            assertTrue("缺 TAB：$raw", tab > 0)
            val zh = raw.substring(0, tab)
            val en = raw.substring(tab + 1)
            assertTrue("中文模板重复：$zh", keys.add(zh))
            assertTrue("左列必须含中文：$zh", han.containsMatchIn(zh))
            assertFalse("右列夹带中文：$zh -> $en", han.containsMatchIn(en))
            assertTrue("右列不得为空：$zh", en.isNotBlank())
            val ph = Regex("\\{\\d+\\}").findAll(zh).map { it.value }.toSet()
            val eh = Regex("\\{\\d+\\}").findAll(en).map { it.value }.toSet()
            assertEquals("占位符不一致：$zh -> $en", ph, eh)
        }
    }

    @Test
    fun compiledRulesTranslateInterpolatedStrings() {
        val rules = GclI18nPatterns.compile(lines())
        assertEquals("Switched to \"Steve\"", GclI18nPatterns.translate(rules, "已切换到「Steve」"))
        assertEquals("Installing 1.21.4", GclI18nPatterns.translate(rules, "正在安装 1.21.4"))
        assertEquals("12 mods", GclI18nPatterns.translate(rules, "12 个模组"))
        assertEquals(
            "Delete \"My World\"? This cannot be undone.",
            GclI18nPatterns.translate(rules, "确定删除「My World」？删除后无法恢复。")
        )
        // 多行模板：\n 转义应还原为真实换行
        val del = GclI18nPatterns.translate(rules, "将删除「1.20.1」的版本文件、模组、资源包与存档，且不可恢复。\n\n确定删除吗？")
        assertTrue(del != null && del.startsWith("This will delete") && del.contains("\n\nDelete anyway?"))
    }

    @Test
    fun nonChineseOrUnknownStringsStayUntouched() {
        val rules = GclI18nPatterns.compile(lines())
        assertNull(GclI18nPatterns.translate(rules, "Already English"))
        assertNull(GclI18nPatterns.translate(rules, "这是没有模板的中文句子"))
    }
}

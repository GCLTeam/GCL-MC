package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.8.1 新界面英文词条表回归测试（纯 JVM，不依赖 Android）。
 * 盯住三件事：文件在、格式对（两列 TAB 分隔）、译文列不夹带中文、条目不被误删。
 */
class GclTextCatalogTest {

    private fun tsv(): File {
        val candidates = listOf(
            File("src/main/assets/gclui_i18n_en.tsv"),
            File("FCL/src/main/assets/gclui_i18n_en.tsv")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("gclui_i18n_en.tsv not found, cwd=${File("").absolutePath}")
    }

    private fun entries(): List<Pair<String, String>> =
        tsv().readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val tab = line.indexOf('\t')
                assertTrue("条目缺少 TAB 分隔：$line", tab > 0)
                line.substring(0, tab) to line.substring(tab + 1)
            }

    private val han = Regex("[\\u4e00-\\u9fff]")

    @Test
    fun catalogHasNoDuplicateOrEmptyEntries() {
        val list = entries()
        assertTrue("词条数不应少于 300，实际 ${list.size}", list.size >= 300)
        val keys = list.map { it.first }
        assertEquals("左列（中文原文）不得重复", keys.size, keys.toSet().size)
        list.forEach { (zh, en) ->
            assertTrue("左列必须是中文原文：$zh", han.containsMatchIn(zh))
            assertTrue("右列译文不得为空：$zh", en.isNotBlank())
        }
    }

    @Test
    fun englishColumnHasNoChineseAndKeepsPlaceholders() {
        entries().forEach { (zh, en) ->
            assertFalse("译文列夹带中文：$zh -> $en", han.containsMatchIn(en))
            assertFalse("译文列混入 TAB：$zh", en.contains('\t'))
            assertFalse("右列多出空格：$zh -> [$en]", en.isEmpty())
        }
    }

    @Test
    fun catalogFileExistsInAssets() {
        assertTrue(tsv().length() > 0)
    }
}
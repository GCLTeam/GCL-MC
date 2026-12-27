package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** GV1.0 自检模型补充用例（纯 JVM）。 */
class GclSelfCheckModelExtraTest {

    private fun ok(id: String) = GclCheckItem(id, "s", id, GclCheckLevel.OK)

    @Test
    fun sectionLineIsDashed() = assertEquals("--- 运行库 ---", GclSelfCheckModel.sectionLine("运行库"))

    @Test
    fun headerCarriesDeviceAndSlot() {
        val h = GclSelfCheckModel.header("Xiaomi MI 5X")
        assertTrue(h.contains("Xiaomi MI 5X"))
        assertTrue(h.contains("SLOT: _a"))
        assertTrue(h.startsWith("Scan (GCL-01) Device: "))
    }

    @Test
    fun headerRespectsCustomSlot() {
        assertTrue(GclSelfCheckModel.header("dev", "gv10").contains("SLOT: gv10"))
    }

    @Test
    fun failedReturnsOnlyFailItems() {
        val list = listOf(
            ok("a"),
            GclCheckItem("b", "s", "b", GclCheckLevel.WARN),
            GclCheckItem("c", "s", "c", GclCheckLevel.FAIL)
        )
        val f = GclSelfCheckModel.failed(list)
        assertEquals(1, f.size)
        assertEquals("c", f[0].id)
    }

    @Test
    fun failedOfEmptyListIsEmpty() = assertTrue(GclSelfCheckModel.failed(emptyList()).isEmpty())

    @Test
    fun summaryAllOk() {
        assertEquals("self-check passed · 2 / 2", GclSelfCheckModel.summary(listOf(ok("a"), ok("b"))))
    }

    @Test
    fun summaryWithWarnings() {
        val list = listOf(ok("a"), GclCheckItem("b", "s", "b", GclCheckLevel.WARN))
        assertEquals("self-check passed with 1 warning(s) · 2 / 2", GclSelfCheckModel.summary(list))
    }

    @Test
    fun summaryWithFailures() {
        val list = listOf(ok("a"), GclCheckItem("b", "s", "b", GclCheckLevel.FAIL))
        val s = GclSelfCheckModel.summary(list)
        assertTrue(s.startsWith("self-check failed · 1 / 2"))
        assertTrue(s.contains("点 [FAIL] 项可处理"))
    }

    @Test
    fun humanBytesZero() = assertEquals("0 B", GclSelfCheckModel.humanBytes(0))

    @Test
    fun humanBytesBoundaryBelowKb() = assertEquals("1023 B", GclSelfCheckModel.humanBytes(1023))

    @Test
    fun humanBytesOneKb() = assertEquals("1.0 KB", GclSelfCheckModel.humanBytes(1024))

    @Test
    fun humanBytesOneMb() = assertEquals("1.0 MB", GclSelfCheckModel.humanBytes(1024L * 1024L))

    @Test
    fun humanBytesOneGb() = assertEquals("1.0 GB", GclSelfCheckModel.humanBytes(1024L * 1024L * 1024L))

    @Test
    fun warnLineHasNoPipeWhenDetailBlank() {
        val l = GclSelfCheckModel.line(GclCheckItem("x", "s", "内存", GclCheckLevel.WARN))
        assertEquals("[WARN] 内存", l)
        assertFalse(l.contains("|"))
    }

    @Test
    fun infoLineShowsDetailAfterPipe() {
        val l = GclSelfCheckModel.line(GclCheckItem("x", "s", "磁盘", GclCheckLevel.INFO, "剩余 3 GB"))
        assertEquals("[INFO] 磁盘 | 剩余 3 GB", l)
    }
}
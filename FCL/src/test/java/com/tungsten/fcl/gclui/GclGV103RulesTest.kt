package com.tungsten.fcl.gclui

import com.tungsten.fcl.game.LwjglPrecheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** GV1.0.3 版本比较、ABI 选择、ZIP 头校验与 LWJGL 预检规则测试（纯 JVM，不依赖 Android） */
class GclGV103RulesTest {

    @Test
    fun gv103Outranks1024AndBelow11() {
        assertTrue(GclUpdateRules.compareVersion("gv1.0.3", "gv1.0.24") > 0)
        assertTrue(GclUpdateRules.compareVersion("GV1.0.3", "GV1.0.24") > 0)
        assertTrue(GclUpdateRules.compareVersion("gv1.0.3", "gv1.1") < 0)
        assertTrue(GclUpdateRules.compareVersion("gv1.1", "gv1.0.3") > 0)
        assertTrue(GclUpdateRules.shouldPromptUpdate("gv1.0.3", "GV1.0.24"))
        assertFalse(GclUpdateRules.shouldPromptUpdate("gv1.0.24", "GV1.0.3"))
    }

    @Test
    fun apkPickerMatchesAbiBoundaries() {
        val armFirst = listOf("GCL-GV1.0.3-x86_64.apk", "GCL-GV1.0.3-arm64-v8a.apk")
        assertEquals(1, GclUpdateRules.pickApkIndex(armFirst, listOf("arm64-v8a", "x86_64")))
        assertEquals(0, GclUpdateRules.pickApkIndex(armFirst, listOf("x86_64", "arm64-v8a")))

        // x86 不得误匹配 x86_64
        val only64 = listOf("GCL-GV1.0.3-x86_64.apk")
        assertEquals(-1, GclUpdateRules.pickApkIndex(only64, listOf("x86")))
        assertEquals(0, GclUpdateRules.pickApkIndex(only64, listOf("x86_64")))

        // 无匹配架构返回 -1，绝不退回第一个包
        assertEquals(-1, GclUpdateRules.pickApkIndex(only64, listOf("arm64-v8a")))
        // arm64 别名兜底
        assertEquals(0, GclUpdateRules.pickApkIndex(listOf("GCL-arm64.apk"), listOf("arm64-v8a")))
    }

    @Test
    fun apkHeaderMustBeZip() {
        assertTrue(GclUpdateRules.isZipApkHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14)))
        assertFalse(GclUpdateRules.isZipApkHeader("<!DOCTYPE html>".toByteArray()))
        assertFalse(GclUpdateRules.isZipApkHeader(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun lwjglResolveMatchesDefaultLauncherPolicy() {
        assertEquals("3.4.1", LwjglPrecheck.resolveVersion("3.4.1"))
        assertEquals("3.4.1", LwjglPrecheck.resolveVersion("3.4.3"))
        assertEquals("3.4.1", LwjglPrecheck.resolveVersion("3.10.0"))
        assertEquals("3.3.3", LwjglPrecheck.resolveVersion("3.3.3"))
        assertEquals("3.3.3", LwjglPrecheck.resolveVersion("3.3.1"))
        assertEquals("3.3.3", LwjglPrecheck.resolveVersion("2.9.4"))
        assertEquals("3.3.3", LwjglPrecheck.resolveVersion(null))
        assertEquals("3.3.3", LwjglPrecheck.resolveVersion(""))
    }

    @Test
    fun lwjglReadinessNeedsJarAndMarker() {
        val tmp = java.nio.file.Files.createTempDirectory("gcl-lwjgl-test").toFile()
        try {
            val dir = File(tmp, "3.3.3").apply { mkdirs() }
            assertFalse(LwjglPrecheck.isReady(tmp.absolutePath, "3.3.3", LwjglPrecheck.VERSION_MARKER_333))
            File(dir, "lwjgl.jar").writeBytes(byteArrayOf(1, 2, 3))
            assertFalse(LwjglPrecheck.isReady(tmp.absolutePath, "3.3.3", LwjglPrecheck.VERSION_MARKER_333))
            File(dir, "version").writeText(LwjglPrecheck.VERSION_MARKER_333, Charsets.UTF_8)
            assertTrue(LwjglPrecheck.isReady(tmp.absolutePath, "3.3.3", LwjglPrecheck.VERSION_MARKER_333))
            assertTrue(LwjglPrecheck.buildFailureMessage("3.3.3", "HTTP 403").contains("3.3.3"))
        } finally {
            tmp.deleteRecursively()
        }
    }
}

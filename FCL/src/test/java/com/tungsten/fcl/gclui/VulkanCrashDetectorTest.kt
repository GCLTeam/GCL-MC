package com.tungsten.fcl.gclui

import com.tungsten.fcl.util.VulkanCrashDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** GV1.0.1 P0 回归：云手机 latest.log 原文必须命中，正常日志不得误判。 */
class VulkanCrashDetectorTest {

    private val cloudPhoneLog = """
        [12:55:21] [Render thread/WARN]: Device [AMD Radeon Graphics (RADV POLARIS10)] does not support Vulkan 1.2
        [12:55:21] [Render thread/ERROR]: Failed to create backend Vulkan
        com.mojang.renderpearl.api.device.BackendCreationException: Device missing capabilities
        \tat com.mojang.renderpearl.backend.vulkan.VulkanBackend.checkDeviceSuitability(VulkanBackend.java:401)
    """.trimIndent()

    @Test
    fun cloudPhoneLogIsDetected() = assertTrue(VulkanCrashDetector.isVulkanBackendFailure(cloudPhoneLog))

    @Test
    fun eachMarkerAloneIsDetected() {
        listOf(
            "Device [x] does not support Vulkan 1.2",
            "Failed to create backend Vulkan",
            "com.example.BackendCreationException: boom",
            "Device missing capabilities"
        ).forEach { assertTrue(it, VulkanCrashDetector.isVulkanBackendFailure(it)) }
    }

    @Test
    fun normalLogsAreNotFlagged() {
        assertFalse(VulkanCrashDetector.isVulkanBackendFailure(null))
        assertFalse(VulkanCrashDetector.isVulkanBackendFailure(""))
        assertFalse(
            VulkanCrashDetector.isVulkanBackendFailure(
                "[12:00:00] [main/INFO]: Setting user: tester\n[12:00:01] [Render thread/INFO]: Backend library: LWJGL"
            )
        )
    }
}

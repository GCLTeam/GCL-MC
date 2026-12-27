package com.tungsten.fcl.util

/**
 * GV1.0.1 P0：识别游戏日志里的「Vulkan 后端创建失败」。
 * 云手机实测原文：
 *   [Render thread/WARN]: Device [AMD Radeon Graphics (RADV POLARIS10)] does not support Vulkan 1.2
 *   [Render thread/ERROR]: Failed to create backend Vulkan
 *   com.mojang.renderpearl.api.device.BackendCreationException: Device missing capabilities
 * 命中后由 GameMenu 自动把该版本切到 OpenGL + MobileGlues。
 */
object VulkanCrashDetector {
    private val MARKERS = arrayOf(
        "does not support Vulkan",
        "Failed to create backend Vulkan",
        "BackendCreationException",
        "Device missing capabilities"
    )

    @JvmStatic
    fun isVulkanBackendFailure(logText: String?): Boolean {
        if (logText.isNullOrEmpty()) return false
        return MARKERS.any { logText.contains(it) }
    }
}

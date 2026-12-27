package com.tungsten.fcl.gclui

/**
 * 外观模式纯逻辑（GV1.0 深浅双主题）：不依赖 Android，可在 JVM 单测里直接验证。
 * 取值：dark（默认）/ light / system（跟随系统）。
 */
object GclThemeMode {
    const val DARK = "dark"
    const val LIGHT = "light"
    const val SYSTEM = "system"

    /** 非法的、空的、大小写混杂的输入一律按深色处理 */
    fun normalize(mode: String?): String = when (mode?.trim()?.lowercase()) {
        LIGHT -> LIGHT
        SYSTEM -> SYSTEM
        else -> DARK
    }

    /** 最终是否使用深色：light → 永不深色；system → 跟随系统；其它（含非法）→ 深色 */
    fun isDark(mode: String?, systemDark: Boolean): Boolean = when (normalize(mode)) {
        LIGHT -> false
        SYSTEM -> systemDark
        else -> true
    }

    /** 展示名 */
    fun label(mode: String?): String = when (normalize(mode)) {
        LIGHT -> "浅色"
        SYSTEM -> "自动（跟随系统）"
        else -> "深色"
    }
}
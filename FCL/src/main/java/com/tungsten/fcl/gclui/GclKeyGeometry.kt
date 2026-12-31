package com.tungsten.fcl.gclui

import kotlin.math.roundToInt

/**
 * GV1.0.1 第六批：键位编辑器用的几何换算（纯函数，可 JVM 单测）。
 * 与游戏内 ControlButton 的算法一致：
 * 位置：offset = (canvas - size) * posPermille / 1000
 * 大小：size = canvasDim * sizePermille / 1000
 */
object GclKeyGeometry {
    const val MIN_SIZE_PERMILLE = 20
    const val MAX_SIZE_PERMILLE = 1000

    fun offsetPx(posPermille: Int, canvas: Int, size: Int): Int {
        val max = (canvas - size).coerceAtLeast(0)
        return (max * (posPermille.coerceIn(0, 1000) / 1000f)).roundToInt()
    }

    fun posPermilleFromOffset(offsetPx: Float, canvas: Int, size: Int): Int {
        val max = canvas - size
        if (max <= 0) return 0
        val clamped = offsetPx.coerceIn(0f, max.toFloat())
        return (clamped / max * 1000f).roundToInt().coerceIn(0, 1000)
    }

    fun sizePermilleFromPx(px: Float, canvasSize: Int): Int {
        if (canvasSize <= 0) return 50
        return (px / canvasSize * 1000f).roundToInt().coerceIn(MIN_SIZE_PERMILLE, MAX_SIZE_PERMILLE)
    }
}

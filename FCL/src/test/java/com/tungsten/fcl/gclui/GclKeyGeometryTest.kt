package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Test

/** GV1.0.1 第六批回归：键位编辑器的位置/大小换算（与游戏内 ControlButton 一致）不越界、可往返。 */
class GclKeyGeometryTest {

    @Test
    fun offsetMatchesInGameFormula() {
        // ControlButton: x = (screenW - w) * xPosition / 1000
        assertEquals(0, GclKeyGeometry.offsetPx(0, 1000, 100))
        assertEquals(900, GclKeyGeometry.offsetPx(1000, 1000, 100))
        assertEquals(450, GclKeyGeometry.offsetPx(500, 1000, 100))
    }

    @Test
    fun offsetClampsWhenKeyLargerThanCanvas() {
        assertEquals(0, GclKeyGeometry.offsetPx(800, 100, 200))
    }

    @Test
    fun moveRoundTripKeepsPermille() {
        val canvas = 1000
        val size = 100
        for (p in listOf(0, 1, 250, 500, 750, 999, 1000)) {
            val off = GclKeyGeometry.offsetPx(p, canvas, size).toFloat()
            val back = GclKeyGeometry.posPermilleFromOffset(off, canvas, size)
            assertEquals(p, back)
        }
    }

    @Test
    fun dragBeyondEdgeClampsTo0Or1000() {
        assertEquals(0, GclKeyGeometry.posPermilleFromOffset(-500f, 1000, 100))
        assertEquals(1000, GclKeyGeometry.posPermilleFromOffset(5000f, 1000, 100))
    }

    @Test
    fun resizePermilleClampsToValidRange() {
        assertEquals(GclKeyGeometry.MIN_SIZE_PERMILLE, GclKeyGeometry.sizePermilleFromPx(1f, 1000))
        assertEquals(GclKeyGeometry.MAX_SIZE_PERMILLE, GclKeyGeometry.sizePermilleFromPx(5000f, 1000))
        assertEquals(100, GclKeyGeometry.sizePermilleFromPx(100f, 1000))
    }

    @Test
    fun resizeRoundTripWithinOnePermille() {
        val canvas = 1200
        for (px in listOf(60f, 120f, 300f, 600f, 1200f)) {
            val permille = GclKeyGeometry.sizePermilleFromPx(px, canvas)
            val back = canvas * permille / 1000f
            assertEquals(px, back, 1.5f)
        }
    }
}

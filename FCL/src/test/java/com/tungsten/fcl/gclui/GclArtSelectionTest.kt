package com.tungsten.fcl.gclui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GV1.0.1 回归：主页缩略图一排 5 张不重复；1.21 专属图只给 1.21.x。 */
class GclArtSelectionTest {

    @Test
    fun fiveThumbnailsAreAllDistinct() {
        val used = HashSet<Int>()
        val ids = listOf("26.4.1", "26.4", "26.3", "26.2", "26.1")
        val arts = ids.map { GclData.uniqueArtFor(it, used) }
        assertEquals(5, arts.toSet().size)
    }

    @Test
    fun oneTwentyOneKeepsOwnArt() {
        val used = HashSet<Int>()
        val art = GclData.artFor("1.21.4")
        assertTrue(art == com.tungsten.fcl.R.drawable.hero3 || art == com.tungsten.fcl.R.drawable.hero4)
        used.add(art)
        val other = GclData.uniqueArtFor("26.4.1", used)
        assertTrue(other != art)
    }
}

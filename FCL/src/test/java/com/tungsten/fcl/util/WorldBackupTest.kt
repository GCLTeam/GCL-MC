package com.tungsten.fcl.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

/** GV1.0 启动前自动备份世界：纯文件逻辑（不碰 Context），JVM 直接验证。 */
class WorldBackupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun runDir(): File = tmp.newFolder("run")

    private fun world(root: File, name: String, withLevel: Boolean = true): File {
        val w = File(root, "saves/$name")
        w.mkdirs()
        if (withLevel) File(w, "level.dat").writeText("level")
        File(w, "region").mkdirs()
        File(w, "region/r.0.0.mca").writeText("region-bytes")
        return w
    }

    @Test
    fun noSavesDirectoryReturnsNull() {
        assertNull(WorldBackup.backup(runDir()))
    }

    @Test
    fun emptySavesDirectoryReturnsNull() {
        val run = runDir()
        File(run, "saves").mkdirs()
        assertNull(WorldBackup.backup(run))
    }

    @Test
    fun folderWithoutLevelDatIsNotTreatedAsWorld() {
        val run = runDir()
        world(run, "notaworld", withLevel = false)
        assertNull(WorldBackup.backup(run))
    }

    @Test
    fun backupZipIsCreatedUnderBackupsWorlds() {
        val run = runDir()
        world(run, "worldA")
        val zip = WorldBackup.backup(run)
        assertNotNull(zip)
        assertTrue(zip!!.isFile)
        assertEquals("worlds", zip.parentFile?.name)
        assertEquals("backups", zip.parentFile?.parentFile?.name)
    }

    @Test
    fun backupNameStartsWithSavesAndEndsWithZip() {
        val run = runDir()
        world(run, "worldA")
        val zip = WorldBackup.backup(run)!!
        assertTrue(zip.name.startsWith("saves-"))
        assertTrue(zip.name.endsWith(".zip"))
    }

    @Test
    fun zipContainsLevelDatOfWorld() {
        val run = runDir()
        world(run, "worldA")
        val zip = WorldBackup.backup(run)!!
        ZipFile(zip).use { zf ->
            assertNotNull(zf.getEntry("worldA/level.dat"))
            assertNotNull(zf.getEntry("worldA/region/r.0.0.mca"))
        }
    }

    @Test
    fun zipSkipsFoldersWithoutLevelDat() {
        val run = runDir()
        world(run, "worldA")
        world(run, "stray", withLevel = false)
        val zip = WorldBackup.backup(run)!!
        ZipFile(zip).use { zf ->
            assertNotNull(zf.getEntry("worldA/level.dat"))
            assertNull(zf.getEntry("stray/level.dat"))
        }
    }

    @Test
    fun zipIncludesAllValidWorlds() {
        val run = runDir()
        world(run, "worldA")
        world(run, "worldB")
        val zip = WorldBackup.backup(run)!!
        ZipFile(zip).use { zf ->
            assertNotNull(zf.getEntry("worldA/level.dat"))
            assertNotNull(zf.getEntry("worldB/level.dat"))
        }
    }

    @Test
    fun pruningKeepsAtMostThreeBackups() {
        val run = runDir()
        world(run, "worldA")
        val outDir = File(run, "backups/worlds").apply { mkdirs() }
        // 先造 3 份「旧」备份（不同修改时间）
        for (i in 1..3) {
            val f = File(outDir, "saves-old-$i.zip")
            f.writeText("old")
            f.setLastModified(1_000_000L + i * 1000L)
        }
        val fresh = WorldBackup.backup(run)!!
        val all = outDir.listFiles { f -> f.name.startsWith("saves-") && f.name.endsWith(".zip") }!!
        assertEquals(WorldBackup.KEEP, all.size)
        assertTrue(all.any { it.name == fresh.name })
    }

    @Test
    fun pruningOnlyTouchesOwnBackups() {
        val run = runDir()
        world(run, "worldA")
        val outDir = File(run, "backups/worlds").apply { mkdirs() }
        val keep = File(outDir, "user-manual.zip").apply { writeText("mine") }
        WorldBackup.backup(run)
        assertTrue(keep.isFile)
    }
}
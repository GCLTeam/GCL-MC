package com.tungsten.fcl.util

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * GV1.0：启动前自动备份世界（对标 ZL2）。
 * 开关存 SharedPreferences("gcl_gv10") 的 auto_backup_world，默认开启。
 * 做法：把实例 saves/ 下带 level.dat 的世界打成 zip 放到 实例目录/backups/worlds/，只保留最近 [KEEP] 份；
 * 没有存档、备份失败一律返回 null，不拦启动。
 */
object WorldBackup {
    const val PREFS = "gcl_gv10"
    const val KEY_ENABLED = "auto_backup_world"
    const val KEEP = 3

    @JvmStatic
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** 返回生成的备份文件；未开启 / 没有存档 / 失败返回 null */
    @JvmStatic
    fun backupIfEnabled(context: Context, runDir: File): File? {
        if (!isEnabled(context)) return null
        return runCatching { backup(runDir) }.getOrNull()
    }

    @JvmStatic
    fun backup(runDir: File): File? {
        val saves = File(runDir, "saves")
        if (!saves.isDirectory) return null
        val worlds = saves.listFiles()?.filter { it.isDirectory && File(it, "level.dat").isFile }.orEmpty()
        if (worlds.isEmpty()) return null
        val outDir = File(runDir, "backups/worlds")
        if (!outDir.exists() && !outDir.mkdirs()) return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val zip = File(outDir, "saves-$stamp.zip")
        try {
            ZipOutputStream(FileOutputStream(zip)).use { zos ->
                for (world in worlds) {
                    world.walkTopDown().forEach { f ->
                        val rel = f.relativeTo(saves).path.replace(File.separatorChar, '/')
                        if (f.isDirectory) {
                            zos.putNextEntry(ZipEntry("$rel/"))
                            zos.closeEntry()
                        } else {
                            zos.putNextEntry(ZipEntry(rel))
                            FileInputStream(f).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            zip.delete()
            throw e
        }
        // 只留最近 KEEP 份
        outDir.listFiles { f -> f.isFile && f.name.startsWith("saves-") && f.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP)
            ?.forEach { it.delete() }
        return zip
    }
}
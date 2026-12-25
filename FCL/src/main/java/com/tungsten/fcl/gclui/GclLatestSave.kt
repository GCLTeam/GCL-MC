package com.tungsten.fcl.gclui

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import com.tungsten.fcl.setting.Profiles
import java.io.File

/**
 * GCL 1.7.0「永远最新版本存档」：
 * - 每次启动检查最新正式版是否高于选定实例的版本；
 * - 有新正式版时弹窗询问是否迁移（存档 / mod / 整合包 / 光影包 / 资源包）；
 * - 迁移前检查每一项是否「已有最新版本」（按文件名或项目目录名是否含最新版本号判断）；
 *   若存在未就绪项，给三个选项：等待（下次启动再提醒）/ 强制用旧版本迁移 / 取消本次迁移。
 * - 迁移先自动 zip 备份，成功后自动删备份；失败回滚。
 */
object GclLatestSave {
    private var promptedThisStart = false

    fun resetForTest() { promptedThisStart = false }

    /** 在 Activity onCreate 里调用一次（每次启动检查一次） */
    fun checkAndPrompt(activity: Activity) {
        if (promptedThisStart) return
        val target = GclV17.latestInstance(activity) ?: return
        promptedThisStart = true
        Thread {
            val latest = GclV17.latestRelease(activity) ?: return@Thread
            if (activity.getSharedPreferences("gcl_v17", 0).getBoolean("latest_mute_$latest", false)) return@Thread
            val instMc = GclV17.mcVersionOf(target)
            if (instMc != null && GclV16.compareVersion(latest, instMc) <= 0) return@Thread
            activity.runOnUiThread { if (!activity.isFinishing) promptNewRelease(activity, target, instMc, latest) }
        }.start()
    }

    private fun promptNewRelease(activity: Activity, target: String, instMc: String?, latestMc: String) {
        AlertDialog.Builder(activity)
            .setTitle("Minecraft $latestMc 已发布")
            .setMessage("「永远最新版本存档」目标实例 $target（${instMc ?: "未知版本"}）需要迁移。\n\n将迁移：存档、mod、整合包、光影包、资源包到 $latestMc 的实例。")
            .setPositiveButton("立即迁移") { _, _ -> startMigrate(activity, target, latestMc) }
            .setNeutralButton("稍后") { _, _ -> }
            .setNegativeButton("不再提醒") { _, _ ->
                val p = activity.getSharedPreferences("gcl_v17", 0)
                p.edit().putBoolean("latest_mute_$latestMc", true).apply()
            }
            .show()
    }

    private fun findDst(profile: com.tungsten.fcl.setting.Profile, latestMc: String): String? {
        val ids = runCatching { profile.repository.getVersions().map { it.id } }.getOrDefault(emptyList())
        return ids.firstOrNull { GclV17.mcVersionOf(it) == latestMc }
    }

    /** 在目标实例目录里找「还没有最新版本」的项：文件名/目录名不含最新版本号 */
    private fun missingItems(fromDir: File, latestMc: String): List<String> {
        val out = ArrayList<String>()
        for (kind in listOf("mods", "modpacks", "shaderpacks", "resourcepacks")) {
            val dir = File(fromDir, kind)
            val children = dir.listFiles()?.take(50) ?: continue
            for (f in children) {
                if (f.name.startsWith(".")) continue
                if (!f.name.contains(latestMc, ignoreCase = true)) out.add("$kind/${f.name}")
            }
        }
        return out
    }

    private fun startMigrate(activity: Activity, fromId: String, latestMc: String) {
        val profile = Profiles.getSelectedProfile() ?: return
        val dstId = findDst(profile, latestMc)
        if (dstId == null) {
            AlertDialog.Builder(activity)
                .setTitle("还没有 $latestMc 的实例")
                .setMessage("请先在「全版本列表」里安装 Minecraft $latestMc，安装完成后再迁入。")
                .setPositiveButton("去全版本列表") { _, _ ->
                    (activity as? com.tungsten.fcl.activity.MainActivity)?.openVanilla()
                }
                .setNegativeButton("取消", null)
                .show()
            return
        }
        val fromDir = runCatching { profile.repository.getRunDirectory(fromId) }.getOrNull() ?: return
        val dstDir = runCatching { profile.repository.getRunDirectory(dstId) }.getOrNull() ?: return
        val missing = missingItems(fromDir, latestMc)
        if (missing.isEmpty()) {
            doMigrate(activity, fromDir, dstDir, fromId, dstId)
        } else {
            val preview = missing.take(8).joinToString("\n") + if (missing.size > 8) "\n…等 ${missing.size} 项" else ""
            AlertDialog.Builder(activity)
                .setTitle("部分内容还没有 $latestMc 版本")
                .setMessage("未就绪：\n$preview\n\n怎么处理？")
                .setPositiveButton("等待（下次启动再提醒）") { _, _ -> }
                .setNeutralButton("强制用旧版本迁移") { _, _ -> doMigrate(activity, fromDir, dstDir, fromId, dstId) }
                .setNegativeButton("取消本次迁移", null)
                .show()
        }
    }

    private fun doMigrate(activity: Activity, fromDir: File, dstDir: File, fromId: String, dstId: String) {
        val backupRoot = File(activity.filesDir, "gcl/backups")
        Thread {
            val (ok, msg) = GclV17.migrateTo(fromDir, dstDir, backupRoot)
            activity.runOnUiThread {
                if (ok) {
                    GclV17.setLatestInstance(activity, dstId)
                    Toast.makeText(activity, "迁移完成：$msg（目标 $dstId）", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(activity, "迁移失败，已回滚：$msg", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
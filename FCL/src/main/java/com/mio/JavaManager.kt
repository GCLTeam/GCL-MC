package com.mio

import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fclcore.game.JavaVersion
import com.tungsten.fclcore.game.Version
import com.tungsten.fclcore.util.io.FileUtils
import java.io.File

object JavaManager {
    private var isInit = false

    @JvmField
    val NO_JAVA_FOUND = JavaVersion(false, "-1", "None")

    @JvmStatic
    val javaList: MutableList<JavaVersion> = mutableListOf()
        get() {
            if (!isInit) {
                init()
            }
            return field
        }

    @JvmStatic
    fun init() {
        isInit = true
        // D-15：init 可重复调用（运行环境页装完 JRE 后立即 rescan），先清空避免 Auto 重复入列
        javaList.clear()
        javaList.add(JavaVersion(true, "1.8", "Auto"))
        File(FCLPath.JAVA_PATH).listFiles()?.forEach {
            addToJavaVersion(it)
        }
    }

    /** 重新扫描 JAVA_PATH；远程 JRE 装好后调用，无需重启启动器即可被「自动选择」识别 */
    @JvmStatic
    fun refresh() {
        init()
    }

    @JvmStatic
    fun remove(name: String) {
        File(FCLPath.JAVA_PATH, name).let {
            if (it.exists()) {
                FileUtils.deleteDirectory(it)
            }
        }
        javaList.removeIf { it.name == name }
    }

    fun addToJavaVersion(javaDir: File): Boolean {
        if (!javaDir.isDirectory) return false
        // 首选 release 文件里的 JAVA_VERSION；远程包解压后若缺 release，则按目录名兜底（jre8→1.8、jre17→17、jre25→25）
        val fromRelease = if (javaDir.resolve("release").isFile) {
            runCatching {
                Regex("JAVA_VERSION=\"([^\"]+)\"").find(javaDir.resolve("release").readText())
                    ?.groupValues?.get(1)
            }.getOrNull()
        } else null
        val version = fromRelease ?: versionFromDirName(javaDir.name) ?: return false
        javaList.removeIf { it.name == javaDir.name }
        javaList.add(JavaVersion(false, version, javaDir.name))
        return true
    }

    /** 目录名兜底：jre8 / jre17 / jre21 / jre25（大小写不敏感）；其它名字返回 null */
    @JvmStatic
    fun versionFromDirName(name: String): String? {
        val m = Regex("(?i)^jre-?(\\d+)$").find(name) ?: return null
        val n = m.groupValues[1]
        return if (n == "8") "1.8" else n
    }

    @JvmStatic
    fun getJavaFromVersionName(name: String): JavaVersion {
        return javaList.find { it.name == name } ?: javaList.first()
    }

    @JvmStatic
    fun getSuitableJavaVersion(version: Version?): JavaVersion {
        return findExactOrNextGreater(version?.javaVersion?.majorVersion)
    }

    @JvmStatic
    fun getSuitableJavaVersion(version: Int): JavaVersion {
        return findExactOrNextGreater(version)
    }

    private fun findExactOrNextGreater(version: Int?): JavaVersion {
        if (version == null) {
            return getJavaFromVersionName("jre8")
        }
        var exact: JavaVersion? = null
        var closestGreater: JavaVersion? = null

        for (java in javaList.filter { it.name != "Auto" }) {
            when {
                java.getVersion() == version -> {
                    exact = java
                    break
                }

                java.getVersion() > version -> {
                    closestGreater = when {
                        closestGreater == null -> java
                        java.getVersion() < closestGreater.getVersion() -> java
                        else -> closestGreater
                    }
                }
            }
        }
        return exact ?: closestGreater?: NO_JAVA_FOUND
    }
}
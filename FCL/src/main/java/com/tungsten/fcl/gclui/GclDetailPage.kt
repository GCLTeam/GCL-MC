package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fclauncher.utils.FCLPath
import java.io.File

/**
 * 版本详情推入页（v17 #detail）：主视觉封面 + 玻璃圆返回键、苦力怕标题区、
 * 属性标签、白色「启动游戏 / 获取并启动」大按钮、真实信息行（上次游玩 / 占用空间）与操作分组
 * （版本设置 / 模组管理 / 资源包 / 光影 / 存档 / 日志 / 删除实例）。
 */
class GclDetailPage(activity: MainActivity, private val versionId: String) : GclPushPage(activity) {
    private val main = Handler(Looper.getMainLooper())
    private var item: GclData.VersionItem? = null
    private lateinit var col: LinearLayout
    private var sizeLabel: TextView? = null
    private var lastPlayLabel: TextView? = null

    override fun createView(): View {
        val rootScroll = scrollPage(buildContent())
        buildAll()
        return rootScroll
    }

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun buildContent(): View {
        col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        return col
    }

    private fun buildAll() {
        val loaded = runCatching { GclData.find(c, versionId) }.getOrNull()
            ?: GclData.itemOf(versionId, GclData.cachedManifest(c).firstOrNull { it.id == versionId })
        item = loaded
        val it0 = loaded

        // ---------------- 封面 + 返回圆钮 ----------------
        val heroH = statusBarH() + dp(232)
        val hero = FrameLayout(c).apply {
            clipChildren = true
            background = GclTheme.rounded(0xFF141416.toInt(), 0f)
        }
        hero.addView(ImageView(c).apply {
            setImageResource(it0.imgRes)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        hero.addView(View(c).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x33000000, 0x00000000, 0xB3000000.toInt(), 0xFF000000.toInt())
            )
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val back = GclGlassIconButton(c).apply {
            setIcon(R.drawable.ic_gcl_back, GclTheme.label(c))
            setOnClickListener { GclRouter.pop() }
        }
        hero.addView(back, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(16)
            topMargin = statusBarH() + dp(6)
        })
        col.addView(hero, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heroH))

        // ---------------- 黑色圆角内容面板 ----------------
        val body = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.BLACK)
                cornerRadii = floatArrayOf(dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f, 0f, 0f)
            }
            setPadding(0, dp(20), 0, dp(34))
        }
        col.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = -dp(28)
        })

        // 标题区
        val head = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        head.addView(GclKit.creeper(c, 54), LinearLayout.LayoutParams(dp(54), dp(54)))
        val ht = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        ht.addView(GclKit.text(c, if (it0.type == 3) it0.name else "Minecraft ${it0.name}", 24f, GclTheme.label(c), 700, 2))
        ht.addView(GclKit.text(c, it0.meta, 13.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        head.addView(ht)
        body.addView(head)

        // 属性标签（横向滚动）
        val chipRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), 0)
        }
        it0.chips.forEachIndexed { i, s ->
            chipRow.addView(GclKit.text(c, s, 12.5f, GclTheme.secondary(c), 500).apply {
                background = GclTheme.rounded(0x2E767680, dp(10).toFloat())
                setPadding(dp(10), dp(5), dp(10), dp(5))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) marginStart = dp(7)
            })
        }
        body.addView(HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(chipRow)
        })

        // 启动大按钮
        val play = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GclTheme.ripple(GclTheme.rounded(Color.WHITE, dp(18).toFloat()), 0x22000000)
            isClickable = true
            setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                GclRouter.openLaunch(it0)
            }
        }
        play.addView(GclKit.icon(c, R.drawable.ic_gcl_play, 19, Color.BLACK))
        play.addView(GclKit.text(c, if (it0.installed) "启动游戏" else "获取并启动", 17f, Color.BLACK, 700).apply {
            setPadding(dp(9), 0, 0, 0)
        })
        body.addView(play, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply {
            setMargins(dp(16), dp(16), dp(16), 0)
        })

        // 信息行（真实数据）
        val info = GclKit.group(c, 18).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(12), dp(16), 0)
            }
        }
        val lp1 = plainRow("上次游玩", GclData.formatLastPlayed(it0.lastPlayed))
        lastPlayLabel = lp1.second
        info.addView(lp1.first)
        info.addView(GclKit.divider(c, 16))
        val sp = plainRow("占用空间", "计算中…")
        sizeLabel = sp.second
        info.addView(sp.first)
        body.addView(info)

        // 操作分组 1
        val g1 = group18()
        g1.addView(GclKit.row(c, "版本设置", null, R.drawable.ic_gcl_sliders, GclTheme.iconBg(), Color.WHITE, minHeightDp = 52) {
            GclRouter.openSettings(it0.name)
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(GclKit.row(c, "模组管理", null, R.drawable.ic_gcl_cube, GclTheme.iconBg2(), Color.WHITE, value = it0.mods.toString(), minHeightDp = 52) {
            GclRouter.openMods(it0.id, it0.name)
        })
        g1.addView(GclKit.divider(c, 58))
        // D-17 修复：原来只弹 toast，现打开实例真实的 resourcepacks / shaderpacks 目录
        g1.addView(GclKit.row(c, "资源包", null, R.drawable.ic_gcl_folder, GclTheme.iconBg2(), Color.WHITE, value = it0.packs.toString(), minHeightDp = 52) {
            GclRouter.push(GclFilesPage(activity, "资源包", it0.name, { runDirOf(it0.id)?.let { d -> File(d, "resourcepacks") } }))
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(GclKit.row(c, "光影", null, R.drawable.ic_gcl_photo, GclTheme.iconBg2(), Color.WHITE, value = it0.shaders.toString(), minHeightDp = 52) {
            GclRouter.push(GclFilesPage(activity, "光影", it0.name, { runDirOf(it0.id)?.let { d -> File(d, "shaderpacks") } }))
        })
        body.addView(g1)

        // 操作分组 2
        val g2 = group18()
        g2.addView(GclKit.row(c, "存档", null, R.drawable.ic_gcl_folder, GclTheme.iconBg2(), Color.WHITE,
            value = "${it0.saves} 个世界", minHeightDp = 52) {
            GclRouter.push(GclWorldSavesPage(activity, it0.id, it0.name))
        })
        g2.addView(GclKit.divider(c, 58))
        // D-16 修复：原来跳去文件夹管理，现打开真实日志目录（FCL/log 与实例 logs/ 合并展示在说明里）
        g2.addView(GclKit.row(c, "日志与崩溃报告", null, R.drawable.ic_gcl_doc, GclTheme.iconBg2(), Color.WHITE, minHeightDp = 52) {
            GclRouter.push(GclFilesPage(activity, "日志与崩溃报告", it0.name, {
                val runLogs = runDirOf(it0.id)?.let { File(it, "logs") }
                when {
                    runLogs != null && runLogs.exists() && (runLogs.listFiles()?.isNotEmpty() == true) -> runLogs
                    File(FCLPath.LOG_DIR).exists() -> File(FCLPath.LOG_DIR)
                    else -> runLogs ?: File(FCLPath.LOG_DIR)
                }
            }))
        })
        body.addView(g2)

        // 版本管理动作（U-12）：重命名 / 删除实例，就在详情页完成，不再跳旧管理页
        if (it0.installed) {
            val g3 = group18()
            g3.addView(GclKit.row(c, "重命名版本", "改本地版本名；存档、模组随目录一起保留", iconRes = R.drawable.ic_gcl_sliders, iconBg = GclTheme.iconBg2(), iconTint = Color.WHITE, minHeightDp = 52) {
                renameVersion(it0.id)
            })
            g3.addView(GclKit.divider(c, 58))
            g3.addView(GclKit.row(c, "删除实例", "删除版本文件、模组与存档，不可恢复", iconRes = R.drawable.ic_gcl_trash, iconBg = GclTheme.red(), iconTint = Color.WHITE, titleColor = GclTheme.red(), chevron = false, minHeightDp = 52) {
                confirmDelete(it0.id, it0.name)
            })
            body.addView(g3)
        }

        // 后台统计目录占用
        Thread {
            val mb = runCatching {
                val dir = Profiles.getSelectedProfile()?.repository?.getRunDirectory(it0.id)
                if (dir != null && dir.exists()) dirSizeMb(dir) else -1L
            }.getOrDefault(-1L)
            main.post {
                sizeLabel?.text = when {
                    mb < 0 -> "—"
                    mb >= 1024 -> "%.2f GB".format(mb / 1024f)
                    else -> "${mb} MB"
                }
            }
        }.start()
    }

    /** U-12：重命名本地版本（repository.renameVersion 会同步改目录、json、jar 与继承关系） */
    private fun renameVersion(oldId: String) {
        GclDialog.input(c, "重命名版本", "新的版本名（字母、数字、. _ -）", oldId, ok = "重命名") { v ->
            if (v == oldId) return@input
            val repo = runCatching { Profiles.getSelectedProfile().repository }.getOrNull() ?: return@input
            when {
                v.isBlank() || !com.tungsten.fcl.game.FCLGameRepository.isValidVersionId(v) ->
                    GclRouter.toast("版本名不合法：只能用字母、数字和 . _ -")
                repo.versionIdConflicts(v) -> GclRouter.toast("已有同名版本「$v」")
                else -> Thread {
                    val ok = runCatching { repo.renameVersion(oldId, v) }.getOrDefault(false)
                    if (ok) runCatching {
                        val p = Profiles.getSelectedProfile()
                        if (Profiles.getSelectedVersion() == oldId) p.selectedVersion = v
                        repo.saveVersionSetting(v)
                        repo.refreshVersions()
                    }
                    main.post {
                        if (ok) {
                            GclRouter.toast("已重命名为「$v」")
                            runCatching { com.tungsten.fcl.ui.UIManager.instance.versionUI.refreshProfile() }
                            GclRouter.clearPush()
                            GclRouter.openDetail(v)
                        } else {
                            GclRouter.toast("重命名失败：目标名已存在或文件被占用")
                        }
                    }
                }.start()
            }
        }
    }

    /** U-12：删除本地实例（repository.removeVersionFromDisk 会连同目录与版本 json 一起删掉） */
    private fun confirmDelete(id: String, name: String) {
        GclDialog.confirm(c, "删除实例", "将删除「$name」的版本文件、模组、资源包与存档，且不可恢复。\n\n确定删除吗？", ok = "删除", cancel = "取消") {
            Thread {
                val repo = runCatching { Profiles.getSelectedProfile().repository }.getOrNull()
                val ok = runCatching { repo?.removeVersionFromDisk(id) ?: false }.getOrDefault(false)
                main.post {
                    if (ok) {
                        runCatching { Profiles.getSelectedProfile().repository.refreshVersions() }
                        runCatching { com.tungsten.fcl.ui.UIManager.instance.versionUI.refreshProfile() }
                        GclRouter.toast("已删除「$name」")
                        GclRouter.clearPush()
                    } else {
                        GclRouter.toast("删除失败：文件被占用，请关闭游戏后重试")
                    }
                }
            }.start()
        }
    }

    private fun plainRow(title: String, value: String): Pair<View, TextView> {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
        }
        row.addView(GclKit.text(c, title, 16f, GclTheme.label(c), 400), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val v = GclKit.text(c, value, 15f, GclTheme.secondary(c), 400)
        row.addView(v)
        return row to v
    }

    private fun group18(): LinearLayout = GclKit.group(c, 18).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(12), dp(16), 0)
        }
    }

    /** D-18：递归统计实例目录全部文件（原来只算 3 层，和文件夹管理看到的体积对不上） */
    private fun dirSizeMb(dir: File): Long {
        var total = 0L
        runCatching {
            dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        }
        return total / (1024 * 1024)
    }

    private fun runDirOf(versionId: String): File? = runCatching {
        Profiles.getSelectedProfile()?.repository?.getRunDirectory(versionId)
    }.getOrNull()
}
package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import com.mio.util.getLocalizedText
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.game.FCLGameRepository
import com.tungsten.fcl.setting.DownloadProviders
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.ui.InstallerItem
import com.tungsten.fcl.ui.UIManager
import com.tungsten.fclcore.download.ComponentRemoteVersion
import com.tungsten.fclcore.download.ComponentVersionList
import com.tungsten.fclcore.download.GameBuilder
import com.tungsten.fclcore.download.LibraryAnalyzer
import com.tungsten.fclcore.game.GameComponentType
import com.tungsten.fclcore.task.Schedulers
import com.tungsten.fclcore.task.Task
import com.tungsten.fclcore.task.TaskExecutor
import com.tungsten.fclcore.task.TaskListener
import com.tungsten.fclcore.util.function.ExceptionalRunnable

/**
 * GV1.0.1 新版安装页（原生深色，替代旧 FCL VersionInstallInfoPage 的浅紫蓝 Material 页，缺陷 U-04/U-14）：
 * 版本名输入、安装器（Fabric/Forge/NeoForge/OptiFine/Quilt…）选择、安装进度与结果全部走 GclDialog 深色弹窗。
 * 真正的下载与安装仍复用 FCL 的 GameBuilder 任务链，装完刷新版本仓库并刷新「版本」页签（顺带修 U-08）。
 */
class GclInstallPage(activity: MainActivity, private val gameVersion: String) : GclPushPage(activity) {

    private val map = HashMap<String, ComponentRemoteVersion>()
    private var nameManual = false
    private lateinit var nameEdit: EditText
    private lateinit var loaderBox: LinearLayout
    private var installing = false

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun group(): LinearLayout = GclKit.group(c, 20).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), 0)
        }
    }

    private fun generateName(): String {
        val sb = StringBuilder(gameVersion)
        listOf(
            LibraryAnalyzer.LibraryType.FORGE to "forge",
            LibraryAnalyzer.LibraryType.NEO_FORGE to "neoforge",
            LibraryAnalyzer.LibraryType.CLEANROOM to "cleanroom",
            LibraryAnalyzer.LibraryType.FABRIC to "fabric",
            LibraryAnalyzer.LibraryType.LEGACY_FABRIC to "legacyfabric",
            LibraryAnalyzer.LibraryType.LITELOADER to "liteloader",
            LibraryAnalyzer.LibraryType.QUILT to "quilt",
            LibraryAnalyzer.LibraryType.OPTIFINE to "optifine"
        ).forEach { (t, label) ->
            if (map.containsKey(t.patchId)) sb.append("-").append(label)
        }
        return sb.toString()
    }

    private fun refreshName() {
        if (!nameManual) {
            nameEdit.setText(generateName())
            nameEdit.setSelection(nameEdit.text.length)
        }
    }

    private fun apiIdOf(loaderId: String): String? = when (loaderId) {
        LibraryAnalyzer.LibraryType.FABRIC.patchId -> LibraryAnalyzer.LibraryType.FABRIC_API.patchId
        LibraryAnalyzer.LibraryType.QUILT.patchId -> LibraryAnalyzer.LibraryType.QUILT_API.patchId
        else -> null
    }

    private fun renderLoaders() {
        loaderBox.removeAllViews()
        val items = runCatching { InstallerItem.InstallerItemGroup(c, gameVersion).libraries }.getOrDefault(emptyArray())
        items.forEachIndexed { i, item ->
            val id = item.libraryId
            if (id == LibraryAnalyzer.LibraryType.MINECRAFT.patchId) return@forEachIndexed
            val chosen = map[id]
            val badGame = runCatching { item.incompatibleWithGame.get() }.getOrDefault(false)
            val badLib = runCatching { item.incompatibleLibraryName.get() }.getOrNull()
            val sub = when {
                badGame -> "该版本不可用"
                badLib != null -> runCatching {
                    c.getString(R.string.install_installer_incompatible, getLocalizedText(c, "install_installer_" + badLib!!.replace("-", "_")))
                }.getOrDefault("与已选安装器冲突")
                chosen != null -> "已选 ${chosen.selfVersion}"
                else -> "点击选择版本（可不选）"
            }
            val row = GclKit.row(c, item.name, sub, value = chosen?.selfVersion ?: "未选择", minHeightDp = 54) {
                if (badGame || badLib != null) {
                    GclRouter.toast(sub)
                    return@row
                }
                pickLoader(id, item.name)
            }
            loaderBox.addView(row)
            if (i < items.size - 1) loaderBox.addView(GclKit.divider(c, 16))
        }
    }

    private fun pickLoader(libraryId: String, title: String) {
        GclRouter.toast("正在获取 ${title} 版本列表…")
        Thread {
            runCatching {
                val vl: ComponentVersionList<*> = DownloadProviders.getDownloadProvider().getVersionList(GameComponentType.fromPatchId(libraryId))
                vl.refreshAsync(gameVersion).whenComplete(Schedulers.androidUIThread()) { _, err ->
                    if (err != null || !activity.isFinishing) {
                        val list = runCatching { vl.getVersions(gameVersion).filterIsInstance<ComponentRemoteVersion>() }.getOrDefault(emptyList())
                        if (list.isEmpty()) {
                            GclRouter.toast(if (err != null) "获取失败：${err.message ?: "网络错误"}" else "该版本没有可用的 ${title}")
                        } else {
                            showVersions(libraryId, title, list)
                        }
                    }
                }.start()
            }.onFailure { GclRouter.toast("获取失败：${it.message ?: "未知错误"}") }
        }.start()
    }

    private fun showVersions(libraryId: String, title: String, list: List<ComponentRemoteVersion>) {
        val sorted = list.sortedByDescending { it.selfVersion }
        val shown = sorted.take(40)
        val labels = ArrayList<String>()
        shown.forEach { labels.add(it.selfVersion) }
        if (map.containsKey(libraryId)) labels.add("不安装 ${title}")
        GclDialog.list(c, "选择 ${title} 版本", labels, -1, cancel = "取消") { which ->
            if (which >= shown.size) {
                map.remove(libraryId)
                apiIdOf(libraryId)?.let { map.remove(it) }
                refreshName(); renderLoaders()
                return@list
            }
            val rv = shown[which]
            map[libraryId] = rv
            refreshName(); renderLoaders()
            val apiId = apiIdOf(libraryId)
            if (apiId != null && !map.containsKey(apiId)) autoSelectApi(libraryId, apiId)
        }
    }

    /** 选了 Fabric/Quilt 自动补上对应 API 的最新版本（与旧安装页行为一致） */
    private fun autoSelectApi(loaderId: String, apiId: String) {
        runCatching {
            val vl: ComponentVersionList<*> = DownloadProviders.getDownloadProvider().getVersionList(GameComponentType.fromPatchId(apiId))
            vl.refreshAsync(gameVersion).whenComplete(Schedulers.androidUIThread()) { _, err ->
                if (err != null || !map.containsKey(loaderId) || map.containsKey(apiId)) return@whenComplete
                val latest = runCatching { vl.getVersions(gameVersion).filterIsInstance<ComponentRemoteVersion>().sortedByDescending { it.selfVersion }.firstOrNull() }.getOrNull()
                if (latest != null) {
                    map[apiId] = latest
                    refreshName(); renderLoaders()
                }
            }.start()
        }
    }

    private fun doInstall(name: String) {
        if (installing) return
        installing = true
        val builder: GameBuilder = Profiles.getSelectedProfile().getDependency().gameBuilder()
        builder.name(name)
        builder.gameVersion(gameVersion)
        map.forEach { (k, v) ->
            if (k != LibraryAnalyzer.LibraryType.MINECRAFT.patchId) builder.version(v)
        }
        val task: Task<*> = builder.buildAsync()
            .whenComplete { _ -> runCatching { Profiles.getSelectedProfile().repository.refreshVersions() } }
            .thenRunAsync(Schedulers.androidUIThread(), ExceptionalRunnable<Exception> {
                runCatching {
                    val profile = Profiles.getSelectedProfile()
                    profile.selectedVersion = name
                    if (!(map.isNotEmpty() && map.size == 1 && map.containsKey(LibraryAnalyzer.LibraryType.OPTIFINE.patchId))) {
                        java.io.File(profile.repository.getRunDirectory(profile.selectedVersion), "mods").mkdirs()
                    }
                }
            })

        val pane = GclDialog.progress(activity, "正在安装 $name", "准备下载…", cancelable = true) { installing = false }
        Schedulers.androidUIThread().execute {
            val executor: TaskExecutor = task.executor(object : TaskListener() {
                override fun onRunning(task: Task<*>?) {
                    super.onRunning(task)
                    runCatching { pane.setMessage(task?.name ?: "正在下载…") }
                }
                override fun onStop(success: Boolean, executor: TaskExecutor) {
                    Schedulers.androidUIThread().execute {
                        pane.dismiss()
                        installing = false
                        if (success) {
                            onInstalled(name)
                        } else {
                            val ex = executor.exception
                            GclDialog.alert(activity, "安装失败", ex?.message ?: ex?.toString() ?: "未知错误（可直接重试）")
                        }
                    }
                }
            })
            pane.setMessage("开始下载…")
            executor.start()
        }
    }

    private fun onInstalled(name: String) {
        // U-08：装完立刻让版本页重读仓库，返回后不再显示「获取」
        runCatching { UIManager.instance.versionUI.refreshProfile() }
        GclDialog.alert(c, "安装成功", "「$name」已安装完成，已设为当前选中版本。", ok = "好的") {
            GclRouter.pop()
            runCatching { UIManager.instance.versionUI.refreshProfile() }
        }
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

        col.addView(GclKit.sectionLabel(c, "安装 Minecraft $gameVersion", 10))

        // 版本名
        val gName = group()
        val nameRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            minimumHeight = dp(56)
        }
        nameRow.addView(GclKit.text(c, "版本名称", 16f, GclTheme.label(c), 500))
        nameEdit = EditText(c).apply {
            setText(gameVersion)
            textSize = 15f
            setTextColor(GclTheme.PRIMARY)
            setHintTextColor(GclTheme.tertiary(c))
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            background = null
            isSingleLine = true
            setPadding(0, 0, 0, 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (s?.toString() != generateName()) nameManual = true
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        nameRow.addView(nameEdit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        gName.addView(nameRow)
        col.addView(gName)

        // 安装器
        col.addView(GclKit.sectionLabel(c, "安装器（可选，不选就是原版）", 16))
        loaderBox = group()
        col.addView(loaderBox)

        // 安装按钮
        val btn = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GclTheme.rounded(GclTheme.PRIMARY, dp(16).toFloat())
            isClickable = true
            setOnClickListener {
                val name = nameEdit.text?.toString()?.trim().orEmpty()
                val repo = Profiles.getSelectedProfile().repository
                when {
                    name.isBlank() -> GclRouter.toast("版本名称不能为空")
                    repo.versionIdConflicts(name) -> GclRouter.toast("已有同名版本「$name」，换个名字")
                    !FCLGameRepository.isValidVersionId(name) -> GclRouter.toast("版本名称不合法：只能用字母、数字和 . _ -")
                    else -> doInstall(name)
                }
            }
        }
        btn.addView(GclKit.icon(c, R.drawable.ic_gcl_download, 19, GclTheme.ON_PRIMARY))
        btn.addView(GclKit.text(c, "安装此版本", 17f, GclTheme.ON_PRIMARY, 700).apply { setPadding(dp(8), 0, 0, 0) })
        col.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply {
            setMargins(dp(16), dp(20), dp(16), 0)
        })

        col.addView(GclKit.footnote(c, "下载与安装在本机直接完成；装完自动回到「版本」页并选中新版本。", 10))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))

        renderLoaders()
        return frameWithHeader("安装 $gameVersion", "返回", col)
    }
}
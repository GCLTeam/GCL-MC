package com.tungsten.fcl.activity

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.mio.device.VulkanCapabilities
import com.mio.device.VulkanCheckManager
import com.mio.device.VulkanEnsureResult
import com.mio.device.normalizeMcVersion
import com.mio.device.supportFor
import com.mio.download.DownloadManager
import com.mio.manager.RendererManager
import com.mio.plugin.DriverPlugin
import com.mio.promo.QuarkPromo
import com.mio.ui.dialog.VulkanCheckDialog
import com.mio.util.DisplayUtil
import com.tungsten.fcl.R
import com.tungsten.fcl.databinding.ActivityMainBinding
import com.tungsten.fcl.gclui.GclFloatingBall
import com.tungsten.fcl.gclui.GclLatestSave
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.gclui.GclV17
import com.tungsten.fcl.setting.ConfigHolder
import com.tungsten.fcl.setting.Controllers
import com.tungsten.fcl.setting.Profile
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcl.ui.UIManager
import com.tungsten.fcl.ui.download.common.DownloadSearchViewModel
import com.tungsten.fcl.ui.version.VersionListViewModel
import com.tungsten.fcl.ui.version.Versions
import com.tungsten.fcl.util.LegalAgreement
import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fclcore.auth.Account
import com.tungsten.fclcore.fakefx.beans.InvalidationListener
import com.tungsten.fclcore.mod.RemoteMod
import com.tungsten.fclcore.mod.RemoteMod.IMod
import com.tungsten.fclcore.mod.RemoteModRepository
import com.tungsten.fclcore.util.Logging.LOG
import com.tungsten.fcllibrary.component.FCLActivity
import com.tungsten.fcllibrary.component.dialog.FCLAlertDialog
import com.tungsten.fcllibrary.component.theme.ThemeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.stream.Stream
import java.util.logging.Level
import kotlin.system.exitProcess

/**
 * GCL 1.5.0 主界面外壳（v5 概念：iOS 26 / Apple Games，四 tab）：
 * 游戏 / 版本 / 站点 / 我的。版本管理（7）、账号（6）、设置（5）与下载（2）等旧页
 * 保留原位并从「我的」进入；不属于四 tab 的旧页自动取消 tab 高亮。
 */
class MainActivity : FCLActivity() {
    companion object {
        private lateinit var instance: WeakReference<MainActivity>

        @JvmStatic
        fun getInstance(): MainActivity {
            return instance.get()!!
        }

        /** tab 索引与 ViewPager 位置分离：位置 0 首页 7 版本 8 站点 9 我的 */
        private const val TAB_HOME = 0
        private const val TAB_VERSIONS = 1
        private const val TAB_DOWNLOAD = 2
        private const val TAB_MULTIPLAYER = 3
        private const val TAB_ME = 4
    }

    lateinit var binding: ActivityMainBinding
    private var _uiManager: UIManager? = null
    lateinit var uiManager: UIManager
    private lateinit var sharedPreferences: SharedPreferences
    private var modpackHandled = false
    lateinit var permissionResultLauncher: ActivityResultLauncher<String>
    var mediaPlayer: MediaPlayer? = null
    private var videoPosition = 0
    private var pendingOpenDownload = false
    private var lastDark: Boolean? = null
    private var configExportLauncher: ActivityResultLauncher<String>? = null
    private var configImportLauncher: ActivityResultLauncher<Array<String>>? = null
    private var lookImportLauncher: ActivityResultLauncher<Array<String>>? = null
    private var modpackImportLauncher: ActivityResultLauncher<Array<String>>? = null
    private var heroImportLauncher: ActivityResultLauncher<Array<String>>? = null
    private var lookImportType: String? = null

    /** GCL 1.7.5：返回键「再按一次才退出」的计时与二级页回到来源 tab 的记录 */
    private var lastBackAt = 0L
    /** GV1.0 开屏 Terminal 自检视图（仅进程内首次进入主界面时显示一次） */
    private var selfCheckView: View? = null
    /** GV1.0.1：崩溃页点「重启游戏」带下来的待启动版本 id（自检结束后自动直进游戏） */
    private var pendingAutoLaunchVersion: String? = null
    private var lastTab = TAB_HOME

    private val themeRefreshListener = Runnable {
        GclTheme.applySystemBars(window, this)
        val dark = GclTheme.dark(this)
        // FCLActivity 声明了 configChanges=uiMode，亮暗切换不会自动重建：
        // 检测到实际亮暗变化时主动重建，让各页面按新令牌重新渲染（不改 Compose，仅标准 recreate）
        if (lastDark != null && lastDark != dark && !isFinishing && !isDestroyed) {
            recreate()
        } else {
            lastDark = dark
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        modpackHandled = savedInstanceState?.getBoolean("modpack_handled") ?: false
        instance = WeakReference(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        sharedPreferences = getSharedPreferences("launcher", MODE_PRIVATE)
        setContentView(binding.root)
        pendingAutoLaunchVersion = intent?.getStringExtra(JVMCrashActivity.EXTRA_AUTO_LAUNCH_VERSION)
            ?.takeIf { it.isNotBlank() }
        com.tungsten.fcl.gclui.GclRouter.attach(this, binding.root)
        GclTheme.applySystemBars(window, this)
        lastDark = GclTheme.dark(this)
        ThemeEngine.getInstance().addRefreshListener(themeRefreshListener)

        // 协议版本更新后，进程被回收再由系统直接恢复主界面时不会经过启动页：回到启动页重新确认
        if (!LegalAgreement.isAccepted(this)) {
            startActivity(Intent(this, SplashActivity::class.java))
            finish()
            return
        }

        RemoteMod.registerEmptyRemoteMod(
            RemoteMod(
                "", "", getString(R.string.mods_broken_dependency_title),
                getString(R.string.mods_broken_dependency_desc), ArrayList(), "", "",
                object : IMod {
                    @Throws(IOException::class)
                    override fun loadDependencies(modRepository: RemoteModRepository): List<RemoteMod> {
                        throw IOException()
                    }

                    @Throws(IOException::class)
                    override fun loadVersions(modRepository: RemoteModRepository): Stream<RemoteMod.Version> {
                        throw IOException()
                    }

                    override fun loadScreenshots(modRepository: RemoteModRepository): MutableList<RemoteMod.Screenshot> {
                        throw IOException()
                    }
                }, 114514, ""
            )
        )

        if (!ConfigHolder.isInit()) {
            try {
                ConfigHolder.init()
                // 当强制关闭进程时，不会经过 SplashActivity，此时需要重新初始化
                RendererManager.init(this@MainActivity)
            } catch (e: IOException) {
                LOG.log(Level.WARNING, e.message)
            }
        }

        permissionResultLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
        // 配置导出 / 导入（SAF 系统文件选择器，gcl-config.json）
        configExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) runConfigExport(uri)
        }
        configImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runConfigImport(uri)
        }
        // 外观贴图导入（SAF 选择图片 → 复制进 GCL 外观库并设为当前）
        lookImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val typeKey = lookImportType
            lookImportType = null
            if (uri != null && typeKey != null) {
                runCatching {
                    var name = "import_${System.currentTimeMillis() % 100000}.png"
                    contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                        if (cur.moveToFirst()) {
                            val idx = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) cur.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                        }
                    }
                    val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    val t = com.tungsten.fcl.gclui.GclV16.LookType.of(typeKey)
                    val f = com.tungsten.fcl.gclui.GclV16.saveLookFile(this@MainActivity, t, name, bytes)
                    com.tungsten.fcl.gclui.GclV16.setActive(this@MainActivity, t, f.name)
                    Toast.makeText(this@MainActivity, "已导入并设为当前${t.title}：${f.name}", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this@MainActivity, "导入失败：${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // GV1.0.1：下载中心「导入整合包」——系统文件选择器选 .mrpack/.zip，用 GCL 新界面进度弹窗安装
        modpackImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runModpackImport(uri)
        }

        // GV1.0.2：首页顶部大图自定义——从相册选一张图存进应用目录，只换首页那块大图
        heroImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runCatching {
                val dir = java.io.File(filesDir, "gcl_home_bg").apply { mkdirs() }
                val out = java.io.File(dir, "hero.jpg")
                contentResolver.openInputStream(uri)!!.use { ins -> out.outputStream().use { ins.copyTo(it) } }
                com.tungsten.fcl.gclui.GclHomeBg.set(this@MainActivity, "file:" + out.absolutePath)
                Toast.makeText(this@MainActivity, "首页大图已更换", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@MainActivity, "换图失败：${it.message}", Toast.LENGTH_SHORT).show()
            }
        }

        val pager = binding.uiLayout
        // 竖屏 / 手势导航适配：底部胶囊 tab 栏避开系统导航栏安全区
        val baseTabMargin = (18 * resources.displayMetrics.density + 0.5f).toInt()
        val baseSearchMargin = (21 * resources.displayMetrics.density + 0.5f).toInt()
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom
            val lp = binding.tabBar.layoutParams as android.widget.FrameLayout.LayoutParams
            val target = baseTabMargin + bottom
            if (lp.bottomMargin != target) {
                lp.bottomMargin = target
                binding.tabBar.layoutParams = lp
            }
            val slp = binding.tabSearch.layoutParams as android.widget.FrameLayout.LayoutParams
            val starget = baseSearchMargin + bottom
            if (slp.bottomMargin != starget) {
                slp.bottomMargin = starget
                binding.tabSearch.layoutParams = slp
            }
            insets
        }
        binding.tabBar.setLabels(
            arrayOf(
                getString(R.string.gcl_tab_home),
                getString(R.string.gcl_tab_versions),
                getString(R.string.gcl_tab_download),
                getString(R.string.gcl_tab_multiplayer),
                getString(R.string.gcl_tab_me)
            )
        )
        binding.tabBar.listener = object : com.tungsten.fcl.gclui.GclTabBar.Listener {
            override fun onTabSelected(index: Int) = openTab(index)
        }
        // v17 悬浮圆形搜索钮（GclGlassIconButton：玻璃真模糊 + 回弹 + 触觉反馈），进入下载页
        binding.tabSearch.setIcon(R.drawable.ic_gcl_search, GclTheme.label(this))
        binding.tabSearch.setOnClickListener { v ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            openDownloadPanel()
        }

        pager.post {
            uiManager = UIManager(this@MainActivity, pager)
            _uiManager = uiManager
            uiManager.registerDefaultBackEvent { handleBack() }
            uiManager.init()
            uiManager.pageSelectedListener = { position ->
                val tab = when (position) {
                    0 -> TAB_HOME
                    7 -> TAB_VERSIONS
                    8 -> TAB_DOWNLOAD
                    9 -> TAB_ME
                    else -> -1
                }
                binding.tabBar.setSelected(tab)
            }
            uiManager.switchUI(uiManager.mainUI)
            binding.tabBar.setSelected(TAB_HOME)
            if (!checkNotificationPermission() && sharedPreferences.getBoolean("check_notification_permission", true)) {
                sharedPreferences.edit { putBoolean("check_notification_permission", false) }
                com.tungsten.fcl.gclui.GclDialog.confirm(
                    this@MainActivity, null, getString(R.string.notification_permission),
                    ok = getString(R.string.dialog_positive), cancel = "取消",
                    onOk = { requestNotificationPermission() }
                )
            }
            if (!modpackHandled) {
                handleModpack(intent)
            }
            // 预创建版本列表 VM（首页与版本页共享同一份状态）
            ViewModelProvider(this@MainActivity).get(VersionListViewModel::class.java)
        }

        lifecycleScope.launch {
            DownloadManager.tasks.collect { tasks ->
                if (tasks.isEmpty() && pendingOpenDownload) pendingOpenDownload = false
            }
        }
        if (intent?.getBooleanExtra(DownloadManager.EXTRA_OPEN_PANEL, false) == true) {
            pendingOpenDownload = true
        }
        setupLiveBackground()
        // GCL 1.7：每次启动检查「永远最新版本存档」；首次启动询问悬浮球
        runCatching { GclLatestSave.checkAndPrompt(this) }
        runCatching { askFloatingBallOnce() }
        // GV1.0：开屏 Terminal 自检（按真实检查项逐行刷出，点按跳过；未过项点按进文件夹页处理）
        if (savedInstanceState == null && selfCheckView == null) {
            val check = com.tungsten.fcl.gclui.GclSelfCheckView(this)
            check.listener = object : com.tungsten.fcl.gclui.GclSelfCheckView.Listener {
                override fun onDone() {
                    val v = selfCheckView ?: return
                    (v.parent as? android.view.ViewGroup)?.removeView(v)
                    selfCheckView = null
                    // GV1.0.1：崩溃页「重启游戏」带下来的版本号，自检收尾后自动直进该版本
                    consumeAutoLaunch()
                }

                override fun onFix(item: com.tungsten.fcl.gclui.GclCheckItem) {
                    runCatching { com.tungsten.fcl.gclui.GclRouter.openFolders() }
                }
            }
            selfCheckView = check
            binding.root.addView(
                check,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            check.start(com.tungsten.fcl.gclui.GclSelfCheckView.collect(this))
        }
        if (selfCheckView == null && pendingAutoLaunchVersion != null) {
            // 没走开屏自检（例如系统恢复界面）时，主界面初始化完成后直接消费待启动版本
            binding.root.postDelayed({ consumeAutoLaunch() }, 800L)
        }
    }

    /**
     * GV1.0.1：消费崩溃页「重启游戏」带下来的版本号 → 自动启动该版本（一键重进游戏）。
     * 需等主界面 pager.post 里的 UIManager 初始化完成，故延迟到下一轮消息队列再检查。
     */
    private fun consumeAutoLaunch() {
        val vid = pendingAutoLaunchVersion ?: return
        if (!::uiManager.isInitialized || _uiManager == null) {
            binding.root.postDelayed({ consumeAutoLaunch() }, 200L)
            return
        }
        pendingAutoLaunchVersion = null
        runCatching { launchVersionById(vid) }.onFailure {
            Toast.makeText(this, "重启游戏失败：${it.message ?: "未知错误"}", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- 导航 ----------

    /** 底部五 tab：0 游戏 1 版本 2 下载 3 联机（浮层） 4 我的 */
    fun openTab(index: Int) {
        if (!::uiManager.isInitialized) return
        com.tungsten.fcl.gclui.GclRouter.clearPush()
        com.tungsten.fcl.gclui.GclRouter.resetScrollState()
        if (index == TAB_MULTIPLAYER) {
            // GV1.0.2：联机 tab 以全屏推入页拉起，不切换底层页，返回后停在原 tab
            com.tungsten.fcl.gclui.GclRouter.openMultiplayer()
            return
        }
        if (index in TAB_HOME..TAB_ME) lastTab = index
        val ui = when (index) {
            TAB_HOME -> uiManager.mainUI
            TAB_VERSIONS -> uiManager.versionUI
            TAB_DOWNLOAD -> uiManager.sitesUI
            TAB_ME -> uiManager.meUI
            else -> return
        }
        uiManager.switchUI(ui)
        binding.tabBar.setSelected(index)
    }

    /** 旧「账号」页（从「我的」进入） */
    fun openAccount() {
        if (!::uiManager.isInitialized) return
        uiManager.switchUI(uiManager.accountUI)
        binding.tabBar.setSelected(-1)
    }

    /** 旧「设置」页（从「我的」进入） */
    fun openSettings() {
        if (!::uiManager.isInitialized) return
        uiManager.switchUI(uiManager.settingUI)
        binding.tabBar.setSelected(-1)
    }

    /** 完整「关于 GCL」页：GV1.0.1 起走新版深色推入页（不再进旧 FCL 设置壳，缺陷 U-05/U-06） */
    fun openAbout() {
        if (com.tungsten.fcl.gclui.GclRouter.activity != null) {
            com.tungsten.fcl.gclui.GclRouter.openAbout()
            return
        }
        if (!::uiManager.isInitialized) return
        uiManager.switchUI(uiManager.settingUI)
        binding.tabBar.setSelected(-1)
    }

    /** GV1.0.2：原「站点」页下线，首页跳转改到「下载」页 */
    fun openSites() = openTab(TAB_DOWNLOAD)

    /** 版本 tab（首页「全部版本」跳转） */
    fun openVersions() = openTab(TAB_VERSIONS)

    /** 启动指定版本（首页版本缩略图选中后点击「游戏」时调用） */
    fun launchVersionById(versionId: String?) {
        // GV1.0 修：启动点了没反应时先看 fcl.log —— 每一步都记一行（入口/仓库/选中版本/模式）
        val lg = java.util.logging.Logger.getLogger("GCL")
        val profile = Profiles.getSelectedProfile()
        val has = if (versionId.isNullOrEmpty()) false else runCatching { profile.repository.hasVersion(versionId) }.getOrDefault(false)
        lg.info("GCL launchVersionById: id=$versionId repoLoaded=${profile.repository.isLoaded} hasVersion=$has selectedBefore=${Profiles.getSelectedVersion()} controllers=${Controllers.isInitialized()}")
        if (!versionId.isNullOrEmpty()) {
            if (profile.selectedVersion != versionId) {
                profile.selectedVersion = versionId
            }
            if (profile.selectedVersion != versionId) {
                // 仓库还没认出这个版本（刚装完尚未刷新）：刷新一次再选，仍不行就明说，不再静默失败
                runCatching { profile.repository.refreshVersionsAsync().start() }
                profile.selectedVersion = versionId
            }
            if (profile.selectedVersion != versionId) {
                lg.warning("GCL launch aborted: repository does not know version $versionId")
                com.tungsten.fcl.gclui.GclDialog.alert(
                    this, "启动失败",
                    "版本列表里还没有「$versionId」。请到「版本」页下拉刷新或重装该版本后再试。",
                    getString(R.string.dialog_positive)
                )
                return
            }
            Profiles.getSelectedProfile().selectedVersion = versionId
        }
        launchSelectedVersion()
    }

    /** v17：从启动面板/详情页打开新版深色安装页（指定版本）；不再进旧 FCL 安装页（缺陷 U-04/U-14） */
    fun installVersionById(versionId: String) {
        if (com.tungsten.fcl.gclui.GclRouter.openInstall(versionId)) return
        // GV1.0.2：旧 FCL 安装页 / 旧下载页已废弃，失败时提示改用版本页重试
        com.tungsten.fcl.gclui.GclRouter.toast("暂时打不开安装页，请到「版本」页选择「$versionId」重试")
    }

    /** 兼容旧调用点（ProfileListAdapter）：新外壳没有全屏加载态 */
    fun isVersionLoading(): Boolean = false

    /** 进入版本管理页（指定版本与 tab） */
    fun openManage(versionId: String?, tab: Int = 0) {
        if (!::uiManager.isInitialized) return
        val profile = Profiles.getSelectedProfile()
        val id = versionId ?: profile.selectedVersion ?: return
        uiManager.manageUI.setVersion(id, profile)
        uiManager.switchUI(uiManager.manageUI)
        runCatching { uiManager.manageUI.tabLayout.getTabAt(tab)?.let { uiManager.manageUI.tabLayout.selectTab(it) } }
        binding.tabBar.setSelected(-1)
    }

    /** 进入下载页（首页「正在下载」入口） */
    /** GV1.0.2：旧 FCL 下载页下线，所有「下载」入口统一改到 GCL 下载 tab */
    fun openDownloadPanel() {
        if (!::uiManager.isInitialized) return
        openTab(TAB_DOWNLOAD)
    }

    /** 进入控制器页 */
    fun openController() {
        if (!::uiManager.isInitialized) return
        uiManager.switchUI(uiManager.controllerUI)
        binding.tabBar.setSelected(-1)
    }

    /** 进入联机页 */
    fun openMultiplayer() {
        com.tungsten.fcl.gclui.GclRouter.openMultiplayer()
    }

    /** GCL 1.6：外观与贴图页（皮肤 / 图腾 / 披风 / 鞘翅 / 潜影盒） */
    fun openLook() {
        com.tungsten.fcl.gclui.GclRouter.openLook()
    }

    /** GCL 1.6：版本与模组页（版本别名 / 加载器识别 / 模组工程生成） */
    fun openExtras() {
        com.tungsten.fcl.gclui.GclRouter.openExtras()
    }

    /** GCL 1.6：全版本列表页（Mojang 全量清单） */
    fun openVanilla() {
        com.tungsten.fcl.gclui.GclRouter.openVanilla()
    }

    /** GV1.0.2：选一张相册图片当首页顶部大图 */
    fun pickHeroImage() {
        heroImportLauncher?.launch(arrayOf("image/*"))
    }

    /** GCL 1.6：选一张本地图片导入外观贴图库 */
    fun pickLookImage(typeKey: String) {
        lookImportType = typeKey
        lookImportLauncher?.launch(arrayOf("image/png", "image/jpeg", "image/*"))
    }

    /** 首页主卡「启动游戏」 */
    fun launchSelectedVersion() {
        launchVersion(Profiles.getSelectedVersion())
    }

    /** GCL 1.7：文件夹管理页 */
    fun openFolders() {
        com.tungsten.fcl.gclui.GclRouter.openFolders()
    }

    /** GCL 1.7：设置主页（分组＋搜索） */
    fun openSettingsV17() {
        com.tungsten.fcl.gclui.GclRouter.openSettingsHome()
    }

    /** GCL 1.7：主页卡片直开——开启开关时带上最近存档 quickPlay，否则普通启动 */
    fun launchSelectedVersionWithSave() {
        val id = Profiles.getSelectedVersion() ?: return
        launchVersionWithSave(id)
    }

    /** GCL 1.7：直接启动指定版本；开关开启且有存档时直接加载最近存档 */
    fun launchVersionWithSave(versionId: String) {
        runCatching { Profiles.getSelectedProfile().selectedVersion = versionId }
        if (GclV17.homeCardLaunch(this)) {
            val runDir = runCatching { Profiles.getSelectedProfile().repository.getRunDirectory(versionId) }.getOrNull()
            val save = runDir?.let { GclV17.latestSaveName(it) }
            if (save != null) GclV17.setPendingSave(this, versionId, save) else GclV17.setPendingSave(this, versionId, null)
        } else {
            GclV17.setPendingSave(this, versionId, null)
        }
        launchVersion(versionId)
    }

    /** GCL 1.7：首次启动询问是否开启悬浮球 */
    private fun askFloatingBallOnce() {
        if (GclV17.ballMode(this) != GclV17.BallMode.ASK) {
            if (GclV17.ballMode(this) == GclV17.BallMode.ON) GclFloatingBall.show(this)
            return
        }
        val prefs = getSharedPreferences("gcl_v17", MODE_PRIVATE)
        if (prefs.getBoolean("ball_asked", false)) return
        prefs.edit().putBoolean("ball_asked", true).apply()
        com.tungsten.fcl.gclui.GclDialog.confirm(
            this, "开启悬浮球？",
            "悬浮球贴在屏幕右侧，不挡操作：点开可看存档状态、已走过的区块小地图、是否已启动游戏与内存。之后可在「设置 > 悬浮球」随时开关。",
            ok = "开启", cancel = "关闭",
            onCancel = { GclV17.setBallMode(this, GclV17.BallMode.OFF) },
            onOk = {
                GclV17.setBallMode(this, GclV17.BallMode.ON)
                if (GclFloatingBall.canShow(this)) {
                    GclFloatingBall.show(this)
                } else {
                    Toast.makeText(this, "请允许 GCL 显示在其他应用上层，授权后自动显示悬浮球", Toast.LENGTH_LONG).show()
                    runCatching {
                        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:$packageName")))
                    }
                }
            }
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(DownloadManager.EXTRA_OPEN_PANEL, false)) {
            pendingOpenDownload = true
            applyPendingOpenDownload()
        }
    }

    private fun applyPendingOpenDownload() {
        if (!pendingOpenDownload || _uiManager == null) return
        openDownloadPanel()
        pendingOpenDownload = false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            // 长按连发只算一次，避免按住返回键时连续弹提示/连续退出
            if ((event?.repeatCount ?: 0) > 0) return true
            handleBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        handleBack()
    }

    /**
     * GCL 1.7.5 统一返回逻辑：
     * - 主页：2 秒内再按一次才退出，首次按弹「再按一次返回键退出 GCL」；
     * - 版本/站点/我的：回到主页；
     * - 其余二级页（设置、文件夹、外观、全版本、下载、账号等）：回到进入它之前的那个 tab。
     */
    private fun handleBack() {
        if (com.tungsten.fcl.gclui.GclRouter.onBack()) return
        if (!::uiManager.isInitialized) { finish(); return }
        val ui = uiManager.currentUI
        if (ui === null) { finish(); return }
        if (ui === uiManager.mainUI) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastBackAt in 0..2000) {
                lastBackAt = 0L
                // 上游 1.3.5.5：不再用 ACTION_MAIN/CATEGORY_HOME 返回桌面（部分设备缺 DEVICE_POWER 权限会崩）
                runCatching { finishAffinity() }
                exitProcess(0)
            } else {
                lastBackAt = now
                Toast.makeText(this, "再按一次返回键退出 GCL", Toast.LENGTH_SHORT).show()
            }
            return
        }
        val isTab = ui === uiManager.versionUI || ui === uiManager.sitesUI || ui === uiManager.meUI
        openTab(if (isTab) TAB_HOME else lastTab)
    }

    /** 供二级页顶部返回按钮调用：回到来源 tab */
    fun backToPreviousTab() {
        openTab(if (lastTab in TAB_HOME..TAB_ME) lastTab else TAB_HOME)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("modpack_handled", modpackHandled)
    }

    override fun onPause() {
        super.onPause()
        _uiManager?.onPause()
        if (shouldPlayVideo() && binding.videoView.isPlaying) {
            videoPosition = binding.videoView.currentPosition
            binding.videoView.pause()
        }
    }

    override fun onResume() {
        super.onResume()
        _uiManager?.onResume()
        if (shouldPlayVideo() && !binding.videoView.isPlaying) {
            binding.videoView.seekTo(videoPosition)
            binding.videoView.start()
        }
        // 授权「显示在其他应用上层」后回到应用时自动挂出悬浮球
        runCatching {
            if (GclV17.ballMode(this) == GclV17.BallMode.ON && !GclFloatingBall.isShowing() && GclFloatingBall.canShow(this)) {
                GclFloatingBall.show(this)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        GclTheme.applySystemBars(window, this)
    }

    override fun onDestroy() {
        super.onDestroy()
        ThemeEngine.getInstance().removeRefreshListener(themeRefreshListener)
        if (isChangingConfigurations) {
            ViewModelProvider(this).get(DownloadSearchViewModel::class.java).releaseAdapters()
        }
        if (shouldPlayVideo()) {
            mediaPlayer = null
            binding.videoView.stopPlayback()
        }
    }

    /** 账号头像刷新（账号页调用；首页自行监听 selectedAccountProperty） */
    fun refreshAvatar(account: Account) {
        // 首页 GclHomeUI 已绑定账号属性，无需额外动作
    }

    fun setSwapMenus(swap: Boolean) {
        // V6 四 tab 布局不再有左右菜单
    }

    /** 设置页「导出配置」：弹出 SAF 保存框，默认文件名 gcl-config.json */
    fun exportConfigToSaf() {
        configExportLauncher?.launch(com.tungsten.fcl.util.ConfigTransfer.FILE_NAME)
    }

    /** 设置页「导入配置」：弹出 SAF 文件选择器 */
    fun importConfigFromSaf() {
        configImportLauncher?.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
    }

    private fun runConfigExport(uri: Uri) {
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { com.tungsten.fcl.util.ConfigTransfer.exportTo(this@MainActivity, uri) }
            }
            if (result.isSuccess) {
                Toast.makeText(this@MainActivity, R.string.gcl_config_export_ok, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.gcl_config_export_fail, result.exceptionOrNull()?.message ?: "unknown"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** 下载中心「导入整合包」：拉起系统文件选择器 */
    fun pickModpackFile() {
        runCatching { modpackImportLauncher?.launch(arrayOf("application/zip", "application/x-modrinth-modpack+zip", "application/octet-stream", "*/*")) }
            .onFailure { Toast.makeText(this, "无法打开文件选择器：${it.message}", Toast.LENGTH_SHORT).show() }
    }

    /** 把选中的整合包（.mrpack / .zip）复制到缓存，按清单识别类型后安装 */
    private fun runModpackImport(uri: Uri) {
        val profile = com.tungsten.fcl.setting.Profiles.getSelectedProfile()
        if (profile == null) {
            Toast.makeText(this, "未选择游戏目录", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            var tmp: java.io.File? = null
            try {
                var display = "整合包.zip"
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                    if (cur.moveToFirst()) {
                        val idx = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cur.getString(idx)?.takeIf { it.isNotBlank() }?.let { display = it }
                    }
                }
                val isMrpack = display.endsWith(".mrpack", true)
                val ext = if (isMrpack) ".mrpack" else ".zip"
                val file = java.io.File(cacheDir, "gcl_import_${System.currentTimeMillis()}$ext")
                tmp = file
                contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                runOnUiThread { installModpackFile(file, display) }
            } catch (t: Throwable) {
                runCatching { tmp?.delete() }
                runOnUiThread { Toast.makeText(this, "导入失败：${t.message ?: "未知错误"}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    /**
     * GV1.0.2 旧下载页清理：整合包安装统一走 GCL 自己的进度框（GclDialog.progress），
     * 「下载页导入整合包」与「外部文件用 GCL 打开」两条入口都落到这里，不再进旧 FCL 下载页 / 临时页。
     * [file] 为缓存目录里的整合包副本，安装结束（成功或失败）后删除；[display] 为展示名（决定默认实例名）。
     */
    private fun installModpackFile(file: java.io.File, display: String) {
        val profile = com.tungsten.fcl.setting.Profiles.getSelectedProfile()
        if (profile == null) {
            runCatching { file.delete() }
            Toast.makeText(this, "未选择游戏目录", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            try {
                var vname = display.removeSuffix(".mrpack").removeSuffix(".zip").trim().ifBlank { "导入整合包" }
                runCatching { if (profile.repository.versions.any { it.id == vname }) vname = vname + "_" + (System.currentTimeMillis() / 1000 % 10000) }
                val nameFinal = vname
                val path = file.toPath()
                val charset = com.tungsten.fclcore.util.io.CompressingUtils.findSuitableEncoding(path)
                val task: com.tungsten.fclcore.task.Task<*>? = try {
                    val manifest = com.tungsten.fcl.game.ModpackHelper.readModpackManifest(path, charset)
                    com.tungsten.fcl.ui.download.modpack.ModpackInstaller.getModpackInstallTask(this@MainActivity, profile, file, manifest, nameFinal)
                } catch (m: com.tungsten.fcl.game.ManuallyCreatedModpackException) {
                    // 用户自制的「手动整合包」：压缩包里带 .minecraft 或 versions 目录
                    com.tungsten.fcl.ui.download.modpack.ModpackInstaller.getModpackInstallTask(profile, file, nameFinal, charset)
                } catch (u: com.tungsten.fclcore.mod.UnsupportedModpackException) {
                    runOnUiThread {
                        runCatching { file.delete() }
                        com.tungsten.fcl.gclui.GclDialog.alert(
                            this@MainActivity, "无法导入",
                            "这个压缩包里没有找到可识别的整合包清单（modrinth.index.json、manifest.json、mcbbs.packmeta 都没有），也不是带 .minecraft/versions 的手动整合包。\n\n请确认下载的是 Modrinth 的 .mrpack 或 CurseForge 等带清单的整合包 .zip。"
                        )
                    }
                    return@Thread
                }
                runOnUiThread {
                    if (task == null) {
                        runCatching { file.delete() }
                        Toast.makeText(this, "这个文件不是可识别的整合包", Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    val dlg = com.tungsten.fcl.gclui.GclDialog.progress(this, "导入整合包", "正在解压并安装「$nameFinal」，请稍候…")
                    val exec = task.executor(object : com.tungsten.fclcore.task.TaskListener() {
                        override fun onStop(success: Boolean, executor: com.tungsten.fclcore.task.TaskExecutor) {
                            runOnUiThread {
                                runCatching { dlg.dismiss() }
                                runCatching { file.delete() }
                                if (success) {
                                    com.tungsten.fcl.gclui.GclDialog.alert(this@MainActivity, "安装完成", "已创建新实例「$nameFinal」，可到「版本」页查看。")
                                    runCatching { com.tungsten.fcl.gclui.GclData.allVersions(applicationContext) }
                                } else {
                                    val e = executor.exception
                                    val msg = when {
                                        e == null -> "未知错误"
                                        e is com.tungsten.fclcore.mod.UnsupportedModpackException -> "整合包格式不受支持，请换用 Modrinth .mrpack 或带清单的 .zip"
                                        e is java.io.FileNotFoundException -> "整合包需要下载的文件或版本缺失：${e.message ?: ""}"
                                        e is java.net.UnknownHostException || e is java.net.SocketException -> "网络不可用，无法下载整合包依赖的版本与文件"
                                        else -> e.message?.takeIf { it.isNotBlank() && !it.contains("/cache/gcl_import_") } ?: "安装过程中断，请重试"
                                    }
                                    com.tungsten.fcl.gclui.GclDialog.alert(this@MainActivity, "安装失败", msg)
                                }
                            }
                        }
                    })
                    exec.start()
                }
            } catch (t: Throwable) {
                runCatching { file.delete() }
                runOnUiThread { Toast.makeText(this, "导入失败：${t.message ?: "未知错误"}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun runConfigImport(uri: Uri) {
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { com.tungsten.fcl.util.ConfigTransfer.importFrom(this@MainActivity, uri) }
            }
            result.onSuccess { message ->
                val langChanged = message.endsWith("LANG_CHANGED")
                val body = message.removeSuffix("LANG_CHANGED").trim()
                Toast.makeText(this@MainActivity, getString(R.string.gcl_config_import_ok, body), Toast.LENGTH_LONG).show()
                binding.tabBar.postDelayed({
                    if (langChanged) recreate() else openTab(TAB_HOME)
                }, 900)
            }.onFailure { e ->
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.gcl_config_import_fail, e.message ?: e.javaClass.simpleName),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** 兼容旧调用点（ManageUI 等）：四 tab 外壳没有左侧菜单，无需刷新菜单高亮 */
    fun refreshMenuView(view: View?) {
    }

    // ---------- 启动流程（沿用 1.2.0 管线） ----------

    private fun launchVersion(versionId: String?) {
        val lg = java.util.logging.Logger.getLogger("GCL")
        val selectedProfile = Profiles.getSelectedProfile()
        lg.info("GCL launchVersion: id=$versionId resolved=${Profiles.getSelectedVersion()} repoLoaded=${selectedProfile.repository.isLoaded} controllers=${Controllers.isInitialized()}")
        if (!selectedProfile.repository.isLoaded) {
            Toast.makeText(this, R.string.version_loading, Toast.LENGTH_SHORT).show()
            return
        }
        if (!Controllers.isInitialized()) {
            Toast.makeText(this, R.string.message_loading_controllers, Toast.LENGTH_SHORT).show()
            return
        }
        QuarkPromo.interceptLaunch(this) {
            DriverPlugin.selected = runCatching {
                DriverPlugin.driverList.find {
                    it.driver == selectedProfile.getVersionSetting(versionId).driver
                }
            }.getOrNull() ?: DriverPlugin.driverList[0]
            refreshScreenSize()
            DisplayUtil.refreshDisplayMetrics(this)
            checkVulkanThenLaunch(selectedProfile, versionId)
        }
    }

    private fun checkVulkanThenLaunch(profile: Profile, versionId: String?) {
        lifecycleScope.launch {
            val launchId = versionId ?: Profiles.getSelectedVersion()
            val gameVersion = withContext(Dispatchers.IO) {
                launchId?.let {
                    runCatching { profile.repository.getGameVersion(it).orElse(null) }.getOrNull()
                }
            }
            if (gameVersion == null || !VulkanCheckManager.hasVulkanBackend(gameVersion)) {
                doLaunchVersion(profile, versionId)
                return@launch
            }
            val versionSetting = profile.getVersionSetting(launchId)
            // 已切到 OpenGL 后端（或用户关掉检测）：直接走 OpenGL + MobileGlues 启动
            if (versionSetting.isNotCheckVulkan || versionSetting.graphicsBackend == "opengl") {
                doLaunchVersion(profile, versionId)
                return@launch
            }
            val useCustomDriver = !versionSetting.isVKDriverSystem
            val driver = if (useCustomDriver) {
                DriverPlugin.driverList.find { it.driver == versionSetting.driver }
                    ?: DriverPlugin.driverList[0]
            } else null
            when (VulkanCheckManager.ensureSupported(gameVersion, useCustomDriver, driver)) {
                VulkanEnsureResult.SUPPORTED -> doLaunchVersion(profile, versionId)
                VulkanEnsureResult.NEED_CHECK ->
                    promptVulkanCheck(gameVersion, useCustomDriver, driver, profile, versionId, launchId)
                VulkanEnsureResult.UNSUPPORTED ->
                    promptSwitchToOpengl(profile, versionId, launchId)
            }
        }
    }

    /**
     * GV1.0.1 P0 根因修复（云手机 latest.log 实测）：
     * Device [AMD Radeon Graphics (RADV POLARIS10)] does not support Vulkan 1.2 →
     * Failed to create backend Vulkan → BackendCreationException → 启动约 10 秒后崩溃。
     * 原先检测到不支持仍弹「继续」把人送进必崩链路；现在直接建议切到 OpenGL + MobileGlues，
     * 一键把版本设置改好再启动，不再出现旧白底弹窗链（U-07）。
     */
    private fun promptSwitchToOpengl(profile: Profile, versionId: String?, launchId: String?) {
        com.tungsten.fcl.gclui.GclDialog.confirm(
            this,
            "设备不支持 Vulkan 渲染",
            "该版本需要 Vulkan 1.2，本机 GPU / 驱动不满足；直接用 Vulkan（Krypton Wrapper）启动会在进入游戏时崩溃。\n\n点「改用 OpenGL 启动」：GCL 会把此版本的图形后端切到 OpenGL，并用内置 MobileGlues 渲染器启动。",
            ok = "改用 OpenGL 启动",
            cancel = "取消",
            onOk = {
                runCatching {
                    val vs = profile.getVersionSetting(launchId)
                    vs.graphicsBackend = "opengl"
                    vs.renderer = com.mio.data.Renderer.ID_MOBILEGLUES
                }
                doLaunchVersion(profile, versionId)
            }
        )
    }

    private fun promptVulkanCheck(
        gameVersion: String, useCustomDriver: Boolean, driver: DriverPlugin.Driver?,
        profile: Profile, versionId: String?, launchId: String?
    ) {
        com.tungsten.fcl.gclui.GclDialog.confirm(
            this,
            "Vulkan 兼容性检测",
            getString(R.string.vulkan_check_launch_tip),
            ok = getString(R.string.dialog_positive),
            cancel = "取消",
            onOk = {
                lifecycleScope.launch {
                    runVulkanCheckAndDecide(gameVersion, useCustomDriver, driver, profile, versionId, launchId)
                }
            }
        )
    }

    private suspend fun runVulkanCheckAndDecide(
        gameVersion: String, useCustomDriver: Boolean, driver: DriverPlugin.Driver?,
        profile: Profile, versionId: String?, launchId: String?
    ) {
        val capabilities = withContext(Dispatchers.IO) {
            VulkanCheckManager.check(useCustomDriver, driver)
        }
        val support = capabilities?.supportFor(normalizeMcVersion(gameVersion))
        if (support?.isSupported == true) {
            doLaunchVersion(profile, versionId)
        } else {
            promptSwitchToOpengl(profile, versionId, launchId)
        }
    }

    private fun doLaunchVersion(profile: Profile, versionId: String?) {
        Versions.launch(this, profile, versionId)
    }

    // ---------- 权限 / 视频背景 / 整合包 ----------

    fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            true
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_DENIED
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.POST_NOTIFICATIONS
            )
        ) {
            try {
                val intent = Intent()
                intent.action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                intent.putExtra(Settings.EXTRA_CHANNEL_ID, applicationInfo.uid)
                startActivity(intent)
            } catch (_: Exception) {
                val intent = Intent()
                intent.action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                intent.data = Uri.fromParts("package", packageName, null)
                startActivity(intent)
            }
        } else {
            permissionResultLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun shouldPlayVideo(): Boolean = File(FCLPath.LIVE_BACKGROUND_PATH).exists()

    fun setupLiveBackground() {
        if (shouldPlayVideo()) {
            binding.videoView.visibility = View.VISIBLE
            binding.videoView.setVideoPath(FCLPath.LIVE_BACKGROUND_PATH)
            binding.videoView.setOnPreparedListener {
                mediaPlayer = it
                it.isLooping = true
                setLiveBackgroundVolume()
                binding.videoView.start()
            }
            binding.videoView.setOnCompletionListener {
                binding.videoView.seekTo(0)
                binding.videoView.start()
            }
            binding.videoView.setOnErrorListener { _, _, _ ->
                mediaPlayer = null
                return@setOnErrorListener true
            }
        } else {
            mediaPlayer = null
            binding.videoView.visibility = View.GONE
            binding.videoView.stopPlayback()
        }
    }

    fun setLiveBackgroundVolume() {
        mediaPlayer?.let {
            val volume = sharedPreferences.getInt("videoBackgroundVolume", 100) / 100f
            it.setVolume(volume, volume)
        }
    }

    private fun handleModpack(intent: Intent) {
        val path = intent.getStringExtra("modpack_cache_path") ?: return
        modpackHandled = true
        val file = File(path)
        if (!file.exists()) return
        Toast.makeText(this, getString(R.string.modpack_external_detected, file.name), Toast.LENGTH_SHORT).show()
        // GV1.0.2：不再打开旧 FCL 下载面板 / LocalModpackPage 临时页，直接进 GCL 导入进度框
        installModpackFile(file, file.name)
    }

    private fun refreshScreenSize() {
        DisplayUtil.screenWidth = binding.root.width
        DisplayUtil.screenHeight = binding.root.height
    }
}
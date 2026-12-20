package com.tungsten.fcl.fragment

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.lifecycle.lifecycleScope
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.SplashActivity
import com.tungsten.fcl.databinding.FragmentRuntimeBinding
import com.tungsten.fcl.util.RuntimeUtils
import com.tungsten.fclauncher.utils.Architecture
import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fclcore.util.Logging
import com.tungsten.fcllibrary.component.FCLFragment
import com.tungsten.fcllibrary.component.dialog.FCLAlertDialog
import com.tungsten.fcllibrary.component.theme.ThemeEngine
import com.tungsten.fcllibrary.component.view.FCLImageView
import com.tungsten.fcllibrary.component.view.FCLProgressBar
import com.tungsten.fcllibrary.component.view.FCLTextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.logging.Level

/**
 * 运行环境页：
 * - 内置运行库（LWJGL 3.4.1、Caciocavallo、Caciocavallo 17、JRE 21、JNA）从 APK assets 解压；
 * - 远程运行环境包（JRE 8 / 17 / 25、LWJGL 3.3.3）从 GitHub Releases（runtime-1.1.0）按需下载，
 *   豆包镜像兜底，SHA-256 校验，失败自动重试。
 * 既可由 SplashActivity 在首次启动时承载，也可由 RuntimeActivity 从设置页单独打开。
 */
class RuntimeFragment : FCLFragment(), View.OnClickListener {
    private lateinit var bind: FragmentRuntimeBinding
    var lwjgl = false
    var lwjgl333 = false
    var cacio = false
    var cacio17 = false
    var java8 = false
    var java25 = false
    var java17 = false
    var java21 = false
    var jna = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_runtime, container, false)
        bind = FragmentRuntimeBinding.bind(view)
        bind.install.setOnClickListener(this)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { initState() }
            refreshDrawables()
            check()
            if (!hasMissing) {
                // 全部（含远程包）都已安装时，安装按钮无事可做
                bind.install.isEnabled = false
            }
        }
        return view
    }

    private fun initState() {
        val splash = activity as? SplashActivity
        if (splash != null) {
            lwjgl = splash.lwjgl
            lwjgl333 = splash.lwjgl333
            cacio = splash.cacio
            cacio17 = splash.cacio17
            java8 = splash.java8
            java17 = splash.java17
            java21 = splash.java21
            java25 = splash.java25
            jna = splash.jna
        } else {
            lwjgl = RuntimeUtils.isLatest(FCLPath.LWJGL_DIR + "/3.4.1", "/assets/app_runtime/lwjgl/3.4.1")
            lwjgl333 = RuntimeUtils.isRemoteLwjglInstalled(FCLPath.LWJGL_DIR)
            cacio = RuntimeUtils.isLatest(FCLPath.CACIOCAVALLO_8_DIR, "/assets/app_runtime/caciocavallo")
            cacio17 = RuntimeUtils.isLatest(FCLPath.CACIOCAVALLO_17_DIR, "/assets/app_runtime/caciocavallo17")
            java21 = RuntimeUtils.isLatest(FCLPath.JAVA_21_PATH, "/assets/app_runtime/java/jre21")
            jna = RuntimeUtils.isLatest(FCLPath.JNA_PATH, "/assets/app_runtime/jna")
            java8 = RuntimeUtils.isRemoteJavaInstalled(FCLPath.JAVA_8_PATH, RuntimeUtils.JRE8)
            java17 = RuntimeUtils.isRemoteJavaInstalled(FCLPath.JAVA_17_PATH, RuntimeUtils.JRE17)
            java25 = RuntimeUtils.isRemoteJavaInstalled(FCLPath.JAVA_25_PATH, RuntimeUtils.JRE25)
        }
    }

    private fun refreshDrawables() {
        if (context != null) {
            val stateUpdate =
                AppCompatResources.getDrawable(requireContext(), R.drawable.ic_baseline_update_24)
            val stateDone =
                AppCompatResources.getDrawable(requireContext(), R.drawable.ic_baseline_done_24)

            stateUpdate?.setTint(ThemeEngine.getTheme().getColor2())
            stateDone?.setTint(ThemeEngine.getTheme().getColor2())

            bind.apply {
                lwjglState.setBackgroundDrawable(if (lwjgl) stateDone else stateUpdate)
                lwjgl333State.setBackgroundDrawable(if (lwjgl333) stateDone else stateUpdate)
                cacioState.setBackgroundDrawable(if (cacio) stateDone else stateUpdate)
                cacio17State.setBackgroundDrawable(if (cacio17) stateDone else stateUpdate)
                java8State.setBackgroundDrawable(if (java8) stateDone else stateUpdate)
                java17State.setBackgroundDrawable(if (java17) stateDone else stateUpdate)
                java21State.setBackgroundDrawable(if (java21) stateDone else stateUpdate)
                java25State.setBackgroundDrawable(if (java25) stateDone else stateUpdate)
                jnaState.setBackgroundDrawable(if (jna) stateDone else stateUpdate)
            }
        }
    }

    /** 启动器进入条件：内置运行库齐全；远程 JRE / LWJGL 3.3.3 不阻塞启动 */
    private val isBuiltinReady: Boolean
        get() = lwjgl && cacio && cacio17 && java21 && jna

    private val hasMissing: Boolean
        get() = !(isBuiltinReady && lwjgl333 && java8 && java17 && java25)

    private fun check() {
        if (isBuiltinReady && activity is SplashActivity) {
            view?.visibility = View.GONE
            (activity as SplashActivity).enterLauncher()
        }
    }

    private var installing = false

    private fun install() {
        if (installing) return
        installing = true
        bind.install.isEnabled = false
        lifecycleScope.launch {
            var failure: Throwable? = null

            suspend fun runStep(
                component: String,
                state: FCLImageView,
                progress: FCLProgressBar,
                detail: FCLTextView,
                markDone: () -> Unit,
                block: (RuntimeUtils.TransferListener) -> Unit
            ) {
                if (failure != null) return
                state.visibility = View.GONE
                progress.visibility = View.VISIBLE
                detail.visibility = View.GONE
                val listener = createListener(detail)
                val error = withContext(Dispatchers.IO) {
                    runCatching { block(listener) }.exceptionOrNull()
                }
                state.visibility = View.VISIBLE
                progress.visibility = View.GONE
                detail.text = ""
                detail.visibility = View.GONE
                if (error != null) {
                    // 异常 message 可能为空（如 ROM 层 IO 错误），仅 toString 无法定位，须落日志并展示完整栈
                    Logging.LOG.log(Level.SEVERE, "Failed to install runtime component: $component", error)
                    failure = error
                } else {
                    markDone()
                }
                refreshDrawables()
            }

            bind.apply {
                if (!lwjgl) {
                    runStep("lwjgl", lwjglState, lwjglProgress, lwjglDetail, { lwjgl = true }) {
                        RuntimeUtils.install(context, FCLPath.LWJGL_DIR, "app_runtime/lwjgl", it)
                    }
                }
                if (!cacio) {
                    runStep("caciocavallo", cacioState, cacioProgress, cacioDetail, { cacio = true }) {
                        RuntimeUtils.install(context, FCLPath.CACIOCAVALLO_8_DIR, "app_runtime/caciocavallo", it)
                    }
                }
                if (!cacio17) {
                    runStep("caciocavallo17", cacio17State, cacio17Progress, cacio17Detail, { cacio17 = true }) {
                        RuntimeUtils.install(context, FCLPath.CACIOCAVALLO_17_DIR, "app_runtime/caciocavallo17", it)
                    }
                }
                if (!java21) {
                    runStep("jre21", java21State, java21Progress, java21Detail, { java21 = true }) {
                        RuntimeUtils.installJava(context, FCLPath.JAVA_21_PATH, "app_runtime/java/jre21", it)
                    }
                }
                if (!jna) {
                    runStep("jna", jnaState, jnaProgress, jnaDetail, { jna = true }) {
                        RuntimeUtils.installJna(context, FCLPath.JNA_PATH, "app_runtime/jna", it)
                    }
                }
                // —— 以下为远程运行环境包（runtime-1.1.0）：按需下载、SHA-256 校验 ——
                if (!lwjgl333) {
                    runStep("lwjgl-3.3.3", lwjgl333State, lwjgl333Progress, lwjgl333Detail, { lwjgl333 = true }) {
                        RuntimeUtils.installLwjglRemote(context, FCLPath.LWJGL_DIR, it)
                    }
                }
                if (!java8) {
                    runStep("jre8", java8State, java8Progress, java8Detail, { java8 = true }) {
                        RuntimeUtils.installJavaRemote(context, FCLPath.JAVA_8_PATH, RuntimeUtils.JRE8, it)
                    }
                }
                if (!java17) {
                    runStep("jre17", java17State, java17Progress, java17Detail, { java17 = true }) {
                        RuntimeUtils.installJavaRemote(context, FCLPath.JAVA_17_PATH, RuntimeUtils.JRE17, it)
                    }
                }
                if (!java25) {
                    runStep("jre25", java25State, java25Progress, java25Detail, { java25 = true }) {
                        RuntimeUtils.installJavaRemote(context, FCLPath.JAVA_25_PATH, RuntimeUtils.JRE25, it)
                    }
                }
            }
            installing = false
            bind.install.isEnabled = hasMissing
            val error = failure
            if (error != null) {
                showErrorDialog(Log.getStackTraceString(error))
            } else {
                check()
            }
        }
    }

    private fun createListener(detail: FCLTextView): RuntimeUtils.TransferListener {
        val mainHandler = Handler(Looper.getMainLooper())
        var lastUpdateTime = 0L
        var currentLabel = ""
        fun post(text: String, force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            // 节流，避免解压大量小文件时刷爆主线程消息队列；阶段文案不节流
            if (!force && now - lastUpdateTime < DETAIL_UPDATE_INTERVAL_MS) return
            lastUpdateTime = now
            mainHandler.post {
                if (isAdded) {
                    detail.text = text
                    detail.visibility = View.VISIBLE
                }
            }
        }
        return object : RuntimeUtils.TransferListener {
            override fun onUpdate(detailText: String) {
                currentLabel = detailText
                post(detailText, force = true)
            }

            override fun onStage(resId: Int) {
                post(getString(resId), force = true)
            }

            override fun onProgress(done: Long, total: Long) {
                if (total <= 0) return
                val percent = ((done * 100) / total).coerceIn(0, 100).toInt()
                val label = currentLabel.ifEmpty { "" }
                val text = if (label.isEmpty()) {
                    String.format(Locale.US, "%d%%", percent)
                } else {
                    getString(R.string.splash_runtime_downloading, label, percent)
                }
                post(text, force = true)
            }
        }
    }

    override fun onClick(view: View) {
        if (view === bind.install) {
            val deviceArch = Architecture.archAsString(Architecture.getDeviceArchitecture())
            if (!isJavaArchSupported(deviceArch)) {
                showErrorDialog(
                    getString(
                        R.string.missing_runtime_arch_files,
                        deviceArch,
                        "FCL-release-x.x.x.x-$deviceArch.apk",
                        "FCL-release-x.x.x.x-all.apk"
                    )
                )
                return
            }
            install()
        }
    }

    private fun isJavaArchSupported(arch: String): Boolean {
        try {
            // 内置 JRE 21 必须支持当前架构；远程包（jre8/17/25）覆盖 4 架构，只需校验内置资产
            val javaDirs = listOf("jre21")
            val assetManager = requireContext().assets
            var supportedCount = 0
            for (javaDir in javaDirs) {
                val dirPath = "app_runtime/java/$javaDir"
                val files = assetManager.list(dirPath)
                if (files != null) {
                    val expectedFile = "bin-$arch.tar.xz"
                    if (files.contains(expectedFile)) {
                        supportedCount++
                    }
                }
            }
            return supportedCount > 0
        } catch (e: Exception) {
            Logging.LOG.log(Level.SEVERE, "Failed to check runtime arch support", e)
            showErrorDialog(Log.getStackTraceString(e))
            return false
        }
    }

    private fun showErrorDialog(message: String) {
        installing = false
        lifecycleScope.launch(Dispatchers.Main) {
            if (!isAdded) return@launch
            FCLAlertDialog.Builder(requireContext())
                .setMessage(message)
                .setPositiveButton {
                    bind.install.isEnabled = hasMissing
                }
                .create()
                .show()
        }
    }

    companion object {
        private const val DETAIL_UPDATE_INTERVAL_MS = 50L
    }
}
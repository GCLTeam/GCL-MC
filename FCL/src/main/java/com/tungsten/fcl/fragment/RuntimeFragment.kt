package com.tungsten.fcl.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.RuntimeActivity
import com.tungsten.fcl.activity.SplashActivity
import com.tungsten.fcl.gclui.GclBackgroundView
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.gclui.GclUi
import com.tungsten.fcl.util.RuntimeUtils
import com.tungsten.fclauncher.utils.Architecture
import com.tungsten.fclauncher.utils.FCLPath
import com.tungsten.fclcore.util.Logging
import com.tungsten.fcllibrary.component.dialog.FCLAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.logging.Level

/**
 * 运行环境页（V6 深色玻璃）：
 * 「内置组件」（LWJGL 3.4.1 / Cacio 8 / Cacio 17 / JRE 21 / JNA）与
 * 「按需下载」（LWJGL 3.3.3 / JRE 8 / JRE 17 / JRE 25）两张玻璃卡片，
 * 每行显示状态图标、下载进度与阶段文案，底部蓝色胶囊按钮一次安装/修复全部缺失项。
 */
class RuntimeFragment : Fragment() {

    var lwjgl = false
    var lwjgl333 = false
    var cacio = false
    var cacio17 = false
    var java8 = false
    var java25 = false
    var java17 = false
    var java21 = false
    var jna = false

    private var installing = false
    private var builtinRows: LinearLayout? = null
    private var remoteRows: LinearLayout? = null
    private var installButton: TextView? = null
    private var statusLabel: TextView? = null
    private val holders = HashMap<String, RowHolder>()

    private data class RowHolder(
        val id: String,
        val state: ImageView,
        val progress: ProgressBar,
        val detail: TextView,
        val subtitle: TextView,
        val builtin: Boolean
    )

    private val components: List<Pair<String, Boolean>> = listOf(
        "lwjgl" to true, "cacio" to true, "cacio17" to true, "java21" to true, "jna" to true,
        "lwjgl333" to false, "java8" to false, "java17" to false, "java25" to false
    )

    private fun nameOf(id: String): String = when (id) {
        "lwjgl" -> "LWJGL 3.4.1"
        "cacio" -> "Caciocavallo 8"
        "cacio17" -> "Caciocavallo 17"
        "java21" -> "JRE 21"
        "jna" -> "JNA"
        "lwjgl333" -> "LWJGL 3.3.3"
        "java8" -> "JRE 8"
        "java17" -> "JRE 17"
        else -> "JRE 25"
    }

    private fun installed(id: String): Boolean = when (id) {
        "lwjgl" -> lwjgl
        "cacio" -> cacio
        "cacio17" -> cacio17
        "java21" -> java21
        "jna" -> jna
        "lwjgl333" -> lwjgl333
        "java8" -> java8
        "java17" -> java17
        else -> java25
    }

    private fun markDone(id: String) {
        when (id) {
            "lwjgl" -> lwjgl = true
            "cacio" -> cacio = true
            "cacio17" -> cacio17 = true
            "java21" -> java21 = true
            "jna" -> jna = true
            "lwjgl333" -> lwjgl333 = true
            "java8" -> java8 = true
            "java17" -> java17 = true
            "java25" -> java25 = true
        }
    }

    private val isBuiltinReady: Boolean
        get() = lwjgl && cacio && cacio17 && java21 && jna

    private val hasMissing: Boolean
        get() = !isBuiltinReady

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val c = requireContext()
        val root = FrameLayout(c)
        root.addView(
            GclBackgroundView(c),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        val content = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(GclTheme.dp(c, 16), GclTheme.dp(c, 24), GclTheme.dp(c, 16), GclTheme.dp(c, 28))
        }
        // 横屏/小高度设备上内容会超出屏幕，必须放进 ScrollView，保证底部安装/进入按钮可达
        val scroll = ScrollView(c).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(
                content,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        root.addView(
            scroll,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // 顶部：返回（独立页时）+ 图标 + 标题/说明
        val header = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val back = ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            scaleX = -1f
            GclTheme.tintIcon(this, GclTheme.label(c))
            val pad = GclTheme.dp(c, 9)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { activity?.finish() }
            visibility = if (activity is RuntimeActivity) View.VISIBLE else View.GONE
        }
        header.addView(back, LinearLayout.LayoutParams(GclTheme.dp(c, 38), GclTheme.dp(c, 38)))
        val tile = ImageView(c).apply {
            setBackground(GclTheme.iconTile(c, GclTheme.blue(c), 52, 15f))
            setImageResource(R.drawable.ic_gcl_cube)
            GclTheme.tintIcon(this, 0xFFFFFFFF.toInt())
            val pad = GclTheme.dp(c, 13)
            setPadding(pad, pad, pad, pad)
        }
        val tileLp = LinearLayout.LayoutParams(GclTheme.dp(c, 52), GclTheme.dp(c, 52)).apply {
            marginStart = if (activity is RuntimeActivity) GclTheme.dp(c, 4) else 0
        }
        header.addView(tile, tileLp)
        val titleCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = GclTheme.dp(c, 14)
            }
        }
        titleCol.addView(GclUi.text(c, c.getString(R.string.gcl_runtime_title), 26f, GclTheme.label(c), true))
        statusLabel = GclUi.text(c, c.getString(R.string.gcl_runtime_subtitle), 12f, GclTheme.secondary(c)).apply {
            maxLines = 2
            setLineSpacing(GclTheme.dp(c, 2).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 4)
            }
        }
        titleCol.addView(statusLabel)
        header.addView(titleCol)
        content.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 两张玻璃卡片
        content.addView(GclUi.text(c, c.getString(R.string.gcl_runtime_builtin), 13f, GclTheme.secondary(c), true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 22)
                marginStart = GclTheme.dp(c, 4)
                bottomMargin = GclTheme.dp(c, 8)
            }
        })
        builtinRows = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; background = GclTheme.cardBg(c, 22f) }
        content.addView(builtinRows, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        content.addView(GclUi.text(c, c.getString(R.string.gcl_runtime_remote), 13f, GclTheme.secondary(c), true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 20)
                marginStart = GclTheme.dp(c, 4)
                bottomMargin = GclTheme.dp(c, 8)
            }
        })
        remoteRows = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; background = GclTheme.cardBg(c, 22f) }
        content.addView(remoteRows, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 底部主按钮
        installButton = TextView(c).apply {
            text = c.getString(R.string.gcl_runtime_install)
            textSize = 16f
            gravity = android.view.Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            includeFontPadding = false
            background = GclTheme.ripple(GclTheme.heroGradient(GclTheme.dp(c, 18f)), 0x33FFFFFF)
            setOnClickListener { onInstallClick() }
        }
        content.addView(installButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(c, 54)).apply {
            topMargin = GclTheme.dp(c, 22)
        })

        buildRows()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { initState() }
            refreshRows()
            check()
        }
        return root
    }

    override fun onResume() {
        super.onResume()
        // 从后台/别的页返回时重新探测一次已装状态（从 Splash 启动时由 onCreateView 的 check() 负责跳转）
        if (activity is SplashActivity || holders.isEmpty() || installing) return
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { initState() }
            refreshRows()
        }
    }

    private fun buildRows() {
        val c = context ?: return
        holders.clear()
        builtinRows?.removeAllViews()
        remoteRows?.removeAllViews()
        var lastBuiltin: String? = null
        var lastRemote: String? = null
        components.forEach { (id, builtin) ->
            val prev = if (builtin) lastBuiltin else lastRemote
            val parent = if (builtin) builtinRows!! else remoteRows!!
            if (prev != null) parent.addView(GclUi.dividerInset(c, 16))
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(GclTheme.dp(c, 14), GclTheme.dp(c, 10), GclTheme.dp(c, 14), GclTheme.dp(c, 10))
            }
            val line = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(GclUi.text(c, nameOf(id), 15f, GclTheme.label(c), true))
            val subtitle = GclUi.text(c, "", 12f, GclTheme.secondary(c)).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 3)
                }
            }
            col.addView(subtitle)
            line.addView(col)
            val state = ImageView(c).apply {
                val pad = GclTheme.dp(c, 3)
                setPadding(pad, pad, pad, pad)
            }
            line.addView(state, LinearLayout.LayoutParams(GclTheme.dp(c, 26), GclTheme.dp(c, 26)))
            row.addView(line)
            val progress = ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(c, 4)).apply {
                    topMargin = GclTheme.dp(c, 8)
                }
                progressTintList = android.content.res.ColorStateList.valueOf(GclTheme.blue(c))
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(GclTheme.withAlpha(GclTheme.blue(c), 0x33))
            }
            row.addView(progress)
            val detail = GclUi.text(c, "", 11f, GclTheme.secondary(c)).apply {
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 6)
                }
            }
            row.addView(detail)
            parent.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (!builtin) {
                row.isClickable = true
                row.setOnClickListener { onRemoteClick(id) }
            }
            holders[id] = RowHolder(id, state, progress, detail, subtitle, builtin)
            if (builtin) lastBuiltin = id else lastRemote = id
        }
    }

    private fun refreshRows() {
        val c = context ?: return
        holders.values.forEach { h ->
            val done = installed(h.id)
            val builtin = h.builtin
            h.subtitle.text = c.getString(
                when {
                    done && builtin -> R.string.gcl_runtime_status_builtin
                    done -> R.string.gcl_runtime_status_ok
                    else -> R.string.gcl_runtime_status_missing
                }
            )
            if (h.progress.visibility != View.VISIBLE) {
                h.state.setImageResource(if (done) R.drawable.ic_gcl_check else R.drawable.ic_gcl_download)
                val color = if (done) GclTheme.green() else GclTheme.blue(c)
                GclTheme.tintIcon(h.state, color)
                h.state.setBackground(
                    if (done) GclTheme.rounded(GclTheme.withAlpha(GclTheme.green(), 0x28), GclTheme.dp(c, 12f))
                    else GclTheme.rounded(GclTheme.withAlpha(GclTheme.blue(c), 0x22), GclTheme.dp(c, 12f))
                )
            }
        }
        installButton?.text = if (hasMissing) c.getString(R.string.gcl_runtime_install) else c.getString(R.string.gcl_runtime_enter)
        // D-12 修复：原来写成 hasMissing || installing，两个都为 false 时按钮被禁用——「进入启动器」点不动。
        // 正确口径：只有正在安装时才禁用，其余情况（含内置齐备后的「进入启动器」）一律可点。
        installButton?.isEnabled = !installing
        installButton?.alpha = if (installing) 0.5f else 1f
        installButton?.setOnClickListener {
            if (installing) return@setOnClickListener
            if (hasMissing) onInstallClick() else {
                // 回到启动器前重新扫描 Java 目录，刚装好的 JRE 立刻能被启动流程识别（D-15）
                runCatching { com.mio.JavaManager.refresh() }
                if (activity is SplashActivity) (activity as SplashActivity).enterLauncher() else activity?.finish()
            }
        }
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

    private fun check() {
        if (isBuiltinReady && activity is SplashActivity) {
            view?.visibility = View.GONE
            (activity as SplashActivity).enterLauncher()
        }
    }

    private fun onInstallClick() {
        val deviceArch = Architecture.archAsString(Architecture.getDeviceArchitecture())
        if (!isJavaArchSupported(deviceArch)) {
            showErrorDialog(
                getString(
                    R.string.missing_runtime_arch_files,
                    deviceArch, "FCL-release-x.x.x.x-$deviceArch.apk", "FCL-release-x.x.x.x-all.apk"
                )
            )
            return
        }
        install()
    }

    private fun isJavaArchSupported(arch: String): Boolean {
        return try {
            val assetManager = requireContext().assets
            val files = assetManager.list("app_runtime/java/jre21")
            files != null && files.contains("bin-$arch.tar.xz")
        } catch (e: Exception) {
            Logging.LOG.log(Level.SEVERE, "Failed to check runtime arch support", e)
            showErrorDialog(android.util.Log.getStackTraceString(e))
            false
        }
    }

    private fun onRemoteClick(id: String) {
        if (installing || installed(id)) return
        launchInstall(listOf(id)) {}
    }

    private fun install() {
        launchInstall(listOf("lwjgl", "cacio", "cacio17", "java21", "jna")) { check() }
    }

    /** 安装指定组件：内置组件走主按钮，远程包由「按需下载」各行单独触发 */
    private fun launchInstall(ids: List<String>, onSuccess: () -> Unit) {
        if (installing) return
        val c = context ?: return
        installing = true
        installButton?.isEnabled = false
        lifecycleScope.launch {
            var failure: Throwable? = null
            suspend fun runStep(id: String, mark: () -> Unit, block: (RuntimeUtils.TransferListener) -> Unit) {
                if (failure != null) return
                val h = holders[id] ?: return
                h.state.visibility = View.GONE
                h.progress.visibility = View.VISIBLE
                h.progress.progress = 0
                h.detail.visibility = View.GONE
                h.subtitle.text = c.getString(R.string.gcl_runtime_status_running)
                val listener = createListener(h)
                val error = withContext(Dispatchers.IO) {
                    runCatching { block(listener) }.exceptionOrNull()
                }
                h.progress.visibility = View.GONE
                h.state.visibility = View.VISIBLE
                h.detail.text = ""
                h.detail.visibility = View.GONE
                if (error != null) {
                    Logging.LOG.log(Level.SEVERE, "Failed to install runtime component: $id", error)
                    failure = error
                } else {
                    mark()
                }
                refreshRows()
            }
            for (id in ids) {
                when (id) {
                    "lwjgl" -> runStep("lwjgl", { markDone("lwjgl") }) { RuntimeUtils.install(requireContext(), FCLPath.LWJGL_DIR, "app_runtime/lwjgl", it) }
                    "cacio" -> runStep("cacio", { markDone("cacio") }) { RuntimeUtils.install(requireContext(), FCLPath.CACIOCAVALLO_8_DIR, "app_runtime/caciocavallo", it) }
                    "cacio17" -> runStep("cacio17", { markDone("cacio17") }) { RuntimeUtils.install(requireContext(), FCLPath.CACIOCAVALLO_17_DIR, "app_runtime/caciocavallo17", it) }
                    "java21" -> runStep("java21", { markDone("java21") }) { RuntimeUtils.installJava(requireContext(), FCLPath.JAVA_21_PATH, "app_runtime/java/jre21", it) }
                    "jna" -> runStep("jna", { markDone("jna") }) { RuntimeUtils.installJna(requireContext(), FCLPath.JNA_PATH, "app_runtime/jna", it) }
                    // —— 远程运行环境包（runtime-1.1.0）：按需下载、SHA-256 校验 ——
                    "lwjgl333" -> runStep("lwjgl333", { markDone("lwjgl333") }) { RuntimeUtils.installLwjglRemote(requireContext(), FCLPath.LWJGL_DIR, it) }
                    "java8" -> runStep("java8", { markDone("java8") }) { RuntimeUtils.installJavaRemote(requireContext(), FCLPath.JAVA_8_PATH, RuntimeUtils.JRE8, it) }
                    "java17" -> runStep("java17", { markDone("java17") }) { RuntimeUtils.installJavaRemote(requireContext(), FCLPath.JAVA_17_PATH, RuntimeUtils.JRE17, it) }
                    "java25" -> runStep("java25", { markDone("java25") }) { RuntimeUtils.installJavaRemote(requireContext(), FCLPath.JAVA_25_PATH, RuntimeUtils.JRE25, it) }
                }
            }
            installing = false
            // 远程 JRE 刚装完就刷新 Java 列表，本次会话内无需重启即可用于启动（D-15）
            runCatching { com.mio.JavaManager.refresh() }
            refreshRows()
            val error = failure
            if (error != null) {
                showErrorDialog(android.util.Log.getStackTraceString(error))
            } else {
                onSuccess()
            }
        }
    }

    private fun createListener(h: RowHolder): RuntimeUtils.TransferListener {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var lastUpdateTime = 0L
        var currentLabel = ""
        fun post(text: String, force: Boolean = false, percent: Int = -1) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (!force && now - lastUpdateTime < DETAIL_UPDATE_INTERVAL_MS) return
            lastUpdateTime = now
            mainHandler.post {
                // D7：步骤结束后（progress 已隐藏）迟到的进度回调必须丢弃，否则副行会残留「正在下载 … 99%」
                if (isAdded && h.progress.visibility == View.VISIBLE) {
                    h.detail.text = text
                    h.detail.visibility = View.VISIBLE
                    if (percent >= 0) h.progress.progress = percent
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
                val label = currentLabel
                val text = if (label.isEmpty()) {
                    String.format(java.util.Locale.US, "%d%%", percent)
                } else {
                    getString(R.string.splash_runtime_downloading, label, percent)
                }
                post(text, force = true, percent = percent)
            }
        }
    }

    private fun showErrorDialog(message: String) {
        installing = false
        val act = activity ?: return
        FCLAlertDialog.Builder(act)
            .setMessage(message)
            .setPositiveButton { refreshRows() }
            .create()
            .show()
    }

    companion object {
        private const val DETAIL_UPDATE_INTERVAL_MS = 50L
    }
}

package com.tungsten.fcl.activity

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mio.util.showErrorDialog
import com.tungsten.fcl.R
import com.tungsten.fcl.databinding.ActivityJvmCrashBinding
import com.tungsten.fcl.databinding.ItemCrashLogLineBinding
import com.tungsten.fclcore.util.Logging
import com.tungsten.fclcore.util.io.FileUtils
import com.tungsten.fcllibrary.component.FCLActivity
import com.tungsten.fcllibrary.component.theme.ThemeEngine
import com.tungsten.fcllibrary.util.shareLogFile
import com.tungsten.fcllibrary.util.uploadLog
import java.io.File
import java.io.IOException
import java.util.logging.Level
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess

class JVMCrashActivity : FCLActivity(), View.OnClickListener {
    private var exitCode = 0
    private lateinit var logPath: String
    private lateinit var binding: ActivityJvmCrashBinding
    private var fatalErrorLogPath: String? = null
    private var logSource: CrashLogSource? = null
    private var pendingLoadingIndicator: Runnable? = null

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityJvmCrashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!getSharedPreferences("launcher", MODE_PRIVATE).getBoolean("allowScreenshots", false)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        binding.restart.setOnClickListener(this)
        binding.close.setOnClickListener(this)
        binding.upload.setOnClickListener(this)
        binding.share.setOnClickListener(this)
        binding.logList.layoutManager = LinearLayoutManager(this)
        binding.logList.itemAnimator = null
        binding.logList.setHasFixedSize(true)
        binding.logScrollbar.attach(binding.logList)

        // GCL 1.3.0 崩溃页深色玻璃样式：自绘氛围背景 + 玻璃日志卡 + 蓝色胶囊主按钮
        com.tungsten.fcl.gclui.GclTheme.applySystemBars(window, this)
        val c = this
        val icon = findViewById<android.widget.ImageView>(R.id.crash_icon)
        icon.setBackground(com.tungsten.fcl.gclui.GclTheme.iconTile(c, com.tungsten.fcl.gclui.GclTheme.red(), 52, 15f))
        icon.imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        binding.title.setTextColor(com.tungsten.fcl.gclui.GclTheme.label(c))
        findViewById<android.widget.TextView>(R.id.crash_subtitle).setTextColor(com.tungsten.fcl.gclui.GclTheme.secondary(c))
        findViewById<View>(R.id.log_card).setBackground(com.tungsten.fcl.gclui.GclTheme.cardBg(c, 22f))
        binding.logStatus.setTextColor(com.tungsten.fcl.gclui.GclTheme.red())
        binding.restart.setTextColor(Color.WHITE)
        binding.restart.setTextSize(16f)
        binding.restart.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        binding.restart.setBackground(com.tungsten.fcl.gclui.GclTheme.heroGradient(com.tungsten.fcl.gclui.GclTheme.dp(c, 18f)))
        val secBg = com.tungsten.fcl.gclui.GclTheme.secondaryPill(c)
        for (btn in listOf(binding.share, binding.upload, binding.close)) {
            btn.setTextColor(com.tungsten.fcl.gclui.GclTheme.label(c))
            btn.setTextSize(14f)
            btn.setBackground(secBg)
        }
        binding.share.setText(R.string.gcl_crash_share)
        binding.close.setText(R.string.gcl_crash_close)


        val game = intent.extras!!.getBoolean("isGame")
        exitCode = intent.extras!!.getInt("exitCode")
        logPath = intent.extras!!.getString("logPath").toString()

        binding.title.text =
            if (game) getString(R.string.gcl_crash_title) else getString(R.string.jar_executor_crash_title)

        // GV1.0.1 P0：Vulkan 1.2 缺失导致的崩溃，GameMenu 已自动把版本切到 OpenGL + MobileGlues，这里明说
        if (intent.extras?.getBoolean("vulkanFallback") == true) {
            findViewById<android.widget.TextView>(R.id.crash_subtitle).text =
                "本机 GPU 不支持 Vulkan 1.2，已自动改用 OpenGL + MobileGlues 渲染器。点「重启游戏」即可用新渲染器重试。"
        }

        loadLog()
    }

    override fun onDestroy() {
        hideLoadingIndicator()
        binding.logList.adapter = null
        logSource?.close()
        logSource = null
        super.onDestroy()
    }

    private fun showLoadingIndicator() {
        val show = Runnable {
            pendingLoadingIndicator = null
            if (!isFinishing && !isDestroyed) {
                binding.logLoading.visibility = View.VISIBLE
            }
        }
        pendingLoadingIndicator = show
        binding.logLoading.postDelayed(show, LOADING_INDICATOR_DELAY_MS)
    }

    private fun hideLoadingIndicator() {
        pendingLoadingIndicator?.let { binding.logLoading.removeCallbacks(it) }
        pendingLoadingIndicator = null
        binding.logLoading.visibility = View.GONE
    }

    /** 解析当前生效主题的窗口背景色，与主界面背景保持一致 */
    private fun resolveWindowBackgroundColor(): Int {
        val outValue = TypedValue()
        if (theme.resolveAttribute(android.R.attr.windowBackground, outValue, true) &&
            outValue.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
            outValue.type <= TypedValue.TYPE_LAST_COLOR_INT
        ) {
            return outValue.data
        }
        // windowBackground 非纯色时退回按亮暗取黑白
        return if (ThemeEngine.isNightMode(this)) Color.BLACK else Color.WHITE
    }

    /** IO 线程建立日志索引与诊断信息，UI 线程只挂按行虚拟化的 RecyclerView。 */
    private fun loadLog() {
        binding.logStatus.visibility = View.GONE
        binding.logLoading.visibility = View.GONE
        showLoadingIndicator()
        binding.upload.isEnabled = false
        lifecycleScope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    val loaded = CrashLogSource.load(File(logPath))
                    // 页面已销毁时关闭句柄
                    if (!isActive) {
                        loaded.close()
                        throw CancellationException("Crash log loading cancelled")
                    }
                    loaded
                }
                logSource = source
                fatalErrorLogPath = source.fatalErrorLogPath
                binding.logList.adapter = CrashLogAdapter(source)
                hideLoadingIndicator()
                source.fabricError?.let {
                    showErrorDialog(this@JVMCrashActivity, it)
                }
            } catch (e: CancellationException) {
                hideLoadingIndicator()
                throw e
            } catch (e: Exception) {
                Logging.LOG.log(Level.WARNING, "Failed to read log file", e)
                hideLoadingIndicator()
                binding.logStatus.text = e.message ?: e.toString()
                binding.logStatus.visibility = View.VISIBLE
            } finally {
                binding.upload.isEnabled = true
            }
        }
    }

    override fun onClick(v: View?) {
        if (v === binding.restart) {
            val intent = Intent(this, SplashActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (intent.component != null) {
                intent.setAction(Intent.ACTION_MAIN)
                intent.addCategory(Intent.CATEGORY_LAUNCHER)
            }
            finish()
            startActivity(intent)
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
        if (v === binding.close) {
            finish()
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
        if (v === binding.upload) {
            try {
                var log = readLog()
                fatalErrorLogPath?.let {
                    log = "$log\n${readLog(it)}"
                }
                uploadLog(this, log)
            } catch (e: IOException) {
                showErrorDialog(this, R.string.upload_failed, e.message)
            }
        }
        if (v === binding.share) {
            shareLogFile(this, File(logPath))
        }
    }

    @Throws(IOException::class)
    private fun readLog(path: String = logPath): String {
        if (File(path).length() < 8 * 1024 * 1024) {
            return FileUtils.readText(File(path))
        }
        throw IOException("Log file is too large, please check the log file manually.")
    }

    companion object {
        private const val LOADING_INDICATOR_DELAY_MS = 150L

        @JvmStatic
        fun startCrashActivity(game: Boolean, context: Context, exitCode: Int, logPath: String?) {
            startCrashActivity(game, context, exitCode, logPath, false)
        }

        @JvmStatic
        fun startCrashActivity(game: Boolean, context: Context, exitCode: Int, logPath: String?, vulkanFallback: Boolean) {
            val intent = Intent(context, JVMCrashActivity::class.java)
            val bundle = Bundle()
            bundle.putBoolean("isGame", game)
            bundle.putInt("exitCode", exitCode)
            bundle.putString("logPath", logPath)
            bundle.putBoolean("vulkanFallback", vulkanFallback)
            intent.putExtras(bundle)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}

private class CrashLogAdapter(private val source: CrashLogSource) :
    RecyclerView.Adapter<CrashLogAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemCrashLogLineBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemCrashLogLineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.binding.logLine.text = source.lineAt(position)
    }

    override fun getItemCount(): Int = source.lineCount
}

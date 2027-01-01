package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.mio.download.DownloadManager
import com.mio.download.DownloadTaskInfo
import com.tungsten.fcl.activity.MainActivity

/**
 * 下载任务页（GV1.0.1）：读取全局 DownloadManager 的任务列表，
 * 显示进度、可取消，整合包下载完可点「安装」/「丢弃」。
 */
class GclDownloadsPage(activity: MainActivity) : GclPushPage(activity) {
    private val main = Handler(Looper.getMainLooper())
    private var meta: TextView? = null
    private var listWrap: LinearLayout? = null
    private val ticker = object : Runnable {
        override fun run() {
            render()
            main.postDelayed(this, 600)
        }
    }

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        meta = GclKit.text(c, "", 13f, GclTheme.secondary(c), 400, 3).apply {
            setPadding(dp(32), dp(10), dp(20), 0)
        }
        col.addView(meta)
        listWrap = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listWrap)
        col.addView(GclKit.footnote(c, "正在下载的可暂停或取消；中断的可重试；整合包下载完点「安装」。", 12))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        render()
        return frameWithHeader("下载任务", "返回", col)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        main.removeCallbacks(ticker)
        main.post(ticker)
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    @SuppressLint("SetTextI18n")
    private fun render() {
        val wrap = listWrap ?: return
        wrap.removeAllViews()
        val tasks = runCatching { DownloadManager.tasks.value }.getOrDefault(emptyList())
        meta?.text = if (tasks.isEmpty()) "暂无进行中的下载任务" else "共 ${tasks.size} 个任务"
        if (tasks.isEmpty()) {
            val g = GclKit.group(c, 18).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(16), dp(10), dp(16), 0)
                }
            }
            g.addView(GclKit.text(c, "现在没有下载任务。\n到底部「下载」页搜索资源并安装后，任务会出现在这里。", 14.5f, GclTheme.secondary(c), 400, 3).apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(26), dp(20), dp(26))
                setLineSpacing(dp(3).toFloat(), 1f)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            wrap.addView(g)
            return
        }
        val grp = GclKit.group(c, 18).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        tasks.forEachIndexed { i, info ->
            if (i > 0) grp.addView(GclKit.divider(c, 16))
            grp.addView(buildRow(info))
        }
        wrap.addView(grp)
    }

    private fun statusText(info: DownloadTaskInfo): String {
        if (info.paused) return "已暂停，点「继续」重新开始下载"
        if (info.failed) return "下载中断（网络或校验失败），可点「重试」"
        if (info.ready) return "已下载完成，点「安装」继续"
        val p = runCatching {
            (info.task.progressProperty().get() as? Number)?.toDouble()
        }.getOrNull() ?: -1.0
        return if (p >= 0) {
            "正在下载 ${(p.coerceIn(0.0, 1.0) * 100).toInt()}%"
        } else {
            "正在准备…"
        }
    }

    private fun buildRow(info: DownloadTaskInfo): View {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val tx = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tx.addView(GclKit.text(c, info.title, 15f, GclTheme.label(c), 500, 2))
        tx.addView(GclKit.text(c, statusText(info), 12.5f, if (info.ready) GclTheme.label(c) else GclTheme.secondary(c)).apply {
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(tx)
        if (info.ready && info.installAction != null) {
            row.addView(actionChip("安装", true) { runCatching { DownloadManager.install(info) } })
        }
        if (info.ready && info.cleanupAction != null) {
            row.addView(actionChip("丢弃", false) { runCatching { DownloadManager.discard(info) } })
        }
        if (info.paused || info.failed) {
            if (info.retryAction != null) {
                row.addView(actionChip(if (info.paused) "继续" else "重试", true) { runCatching { DownloadManager.retry(info) } })
            }
            row.addView(actionChip("移除", false) { runCatching { DownloadManager.remove(info) } })
        } else if (!info.ready) {
            if (info.retryAction != null) {
                row.addView(actionChip("暂停", false) { runCatching { DownloadManager.pause(info) } })
            }
            row.addView(actionChip("取消", false) { runCatching { DownloadManager.cancel(info) } })
        }
        return row
    }

    private fun actionChip(label: String, primary: Boolean, onClick: () -> Unit): TextView {
        return TextView(c).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(12), 0, dp(12), 0)
            setTextColor(if (primary) android.graphics.Color.BLACK else GclTheme.label(c))
            background = GclTheme.rounded(if (primary) GclTheme.chipSelectedBg(c) else GclTheme.fill(c), dp(15).toFloat())
            isClickable = true
            setOnClickListener {
                onClick()
                render()
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply {
                marginStart = dp(8)
            }
        }
    }
}

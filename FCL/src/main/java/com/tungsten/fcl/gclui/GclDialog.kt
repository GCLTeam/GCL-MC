package com.tungsten.fcl.gclui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * GV1.0.1 统一弹窗：深色（浅色模式下跟随 GclTheme）圆角卡片，替代 android.app.AlertDialog
 * 与旧 FCLAlertDialog —— 后两者是白底 Material 样式，在深色新界面里割裂（缺陷 U-07）。
 * 全部用程序布局，不依赖 XML 主题，保证云手机上不会再出现白底黑字对话框。
 */
object GclDialog {

    class Progress internal constructor(private val d: Dialog, private val msg: TextView, private val bar: ProgressBar) {
        fun setMessage(text: String) {
            msg.post { msg.text = text }
        }
        fun setProgress(percent: Int) {
            bar.post {
                if (percent in 0..100) {
                    bar.isIndeterminate = false
                    bar.progress = percent
                } else {
                    bar.isIndeterminate = true
                }
            }
        }
        fun dismiss() = runCatching { if (d.isShowing) d.dismiss() }
    }

    private fun base(ctx: Context): Pair<Dialog, LinearLayout> {
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setCancelable(true)
        // GV1.0.2 修复：默认窗口背景是系统白色 9-patch，圆角卡片四角之外会露出白角（模拟器实测截图可见）
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.55f)
        val pad = GclTheme.dp(ctx, 20)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.rounded(GclTheme.card(ctx), GclTheme.dp(ctx, 22).toFloat())
            setPadding(pad, GclTheme.dp(ctx, 18), pad, GclTheme.dp(ctx, 10))
        }
        d.setContentView(col)
        d.setOnShowListener {
            d.window?.let { w ->
                val dm = ctx.resources.displayMetrics
                w.setLayout((dm.widthPixels * 0.84f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        return d to col
    }

    private fun titleView(ctx: Context, title: String?): TextView? =
        if (title.isNullOrBlank()) null else TextView(ctx).apply {
            text = GclText.t(ctx, title)
            textSize = 18f
            typeface = GclTheme.typeface(700)
            setTextColor(GclTheme.label(ctx))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, GclTheme.dp(ctx, 10))
        }

    private fun bodyView(ctx: Context, message: String): TextView = TextView(ctx).apply {
        text = GclText.t(ctx, message)
        textSize = 15f
        setTextColor(GclTheme.secondary(ctx))
        gravity = Gravity.CENTER
        setLineSpacing(GclTheme.dp(ctx, 2).toFloat(), 1f)
        setPadding(0, 0, 0, GclTheme.dp(ctx, 14))
    }

    private fun buttonRow(ctx: Context, col: LinearLayout, buttons: List<Pair<String, () -> Unit>>) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        buttons.forEachIndexed { idx, (label, action) ->
            val primary = idx == buttons.size - 1
            val tv = TextView(ctx).apply {
                text = GclText.t(ctx, label)
                textSize = 15.5f
                typeface = GclTheme.typeface(600)
                setTextColor(if (primary) Color.BLACK else GclTheme.label(ctx))
                gravity = android.view.Gravity.CENTER
                minimumWidth = GclTheme.dp(ctx, 76)
                background = GclTheme.rounded(if (primary) Color.WHITE else GclTheme.fill(ctx), GclTheme.dp(ctx, 20).toFloat())
                isClickable = true
                setOnClickListener { action() }
            }
            row.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, GclTheme.dp(ctx, 40)).apply {
                if (idx > 0) marginStart = GclTheme.dp(ctx, 10)
            })
        }
        col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }


    /** 长文本只读弹窗（如日志查看）：可滚动，避免 12000 字撑出屏幕 */
    fun alertScroll(ctx: Context, title: String? = null, text: String, ok: String = "关闭"): Dialog {
        val (d, col) = base(ctx)
        titleView(ctx, title)?.let { col.addView(it) }
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val tv = TextView(ctx).apply {
            this.text = text
            textSize = 12f
            setTextColor(GclTheme.secondary(ctx))
            typeface = android.graphics.Typeface.MONOSPACE
            setLineSpacing(GclTheme.dp(ctx, 1).toFloat(), 1f)
            setTextIsSelectable(true)
        }
        scroll.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val maxH = (ctx.resources.displayMetrics.heightPixels * 0.6f).toInt()
        col.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH))
        buttonRow(ctx, col, listOf(ok to { d.dismiss() }))
        d.show()
        return d
    }

    fun alert(ctx: Context, title: String? = null, message: String, ok: String = "知道了", onOk: (() -> Unit)? = null): Dialog {
        val (d, col) = base(ctx)
        titleView(ctx, title)?.let { col.addView(it) }
        col.addView(bodyView(ctx, message))
        buttonRow(ctx, col, listOf(ok to { d.dismiss(); onOk?.invoke() }))
        d.show()
        return d
    }

    fun confirm(ctx: Context, title: String? = null, message: String, ok: String = "确定", cancel: String = "取消", onCancel: (() -> Unit)? = null, onOk: () -> Unit): Dialog {
        val (d, col) = base(ctx)
        titleView(ctx, title)?.let { col.addView(it) }
        col.addView(bodyView(ctx, message))
        buttonRow(ctx, col, listOf(
            cancel to { d.dismiss(); onCancel?.invoke() },
            ok to { d.dismiss(); onOk() }
        ))
        d.show()
        return d
    }

    /**
     * 多按钮深色选择弹窗（替代启动链路旧白底 FCLAlertDialog，缺陷 U-07）：
     * buttons 按传入顺序从左到右排，点击后先关弹窗再执行回调；返回 Dialog 供协程取消时关闭。
     */
    fun choice(
        ctx: Context,
        title: String? = null,
        message: String,
        cancelable: Boolean = false,
        buttons: List<Pair<String, () -> Unit>>
    ): Dialog {
        val (d, col) = base(ctx)
        d.setCancelable(cancelable)
        titleView(ctx, title)?.let { col.addView(it) }
        if (message.isNotBlank()) col.addView(bodyView(ctx, message))
        if (buttons.size > 2) {
            buttons.forEach { (label, action) ->
                val tv = TextView(ctx).apply {
                    text = GclText.t(ctx, label)
                    textSize = 15.5f
                    typeface = GclTheme.typeface(500)
                    setTextColor(GclTheme.label(ctx))
                    gravity = android.view.Gravity.CENTER
                    background = GclTheme.rounded(GclTheme.fill(ctx), GclTheme.dp(ctx, 12).toFloat())
                    isClickable = true
                    setOnClickListener { d.dismiss(); action() }
                }
                col.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(ctx, 46)).apply {
                    topMargin = GclTheme.dp(ctx, 8)
                })
            }
        } else {
            buttonRow(ctx, col, buttons.map { (l, a) -> l to { d.dismiss(); a() } })
        }
        d.show()
        return d
    }

    fun list(ctx: Context, title: String? = null, items: List<String>, selected: Int = -1, cancel: String = "取消", onPick: (Int) -> Unit): Dialog {
        val (d, col) = base(ctx)
        titleView(ctx, title)?.let { col.addView(it) }
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { i, s ->
            val tv = TextView(ctx).apply {
                text = GclText.t(ctx, s)
                textSize = 16f
                setTextColor(GclTheme.label(ctx))
                typeface = GclTheme.typeface(if (i == selected) 600 else 400)
                maxLines = 3
                setPadding(0, GclTheme.dp(ctx, 13), 0, GclTheme.dp(ctx, 13))
                isClickable = true
                setOnClickListener { d.dismiss(); onPick(i) }
            }
            list.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (i < items.size - 1) list.addView(GclKit.divider(ctx, 0))
        }
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val maxH = (ctx.resources.displayMetrics.heightPixels * 0.55f).toInt()
        col.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            if (items.size > 8) height = maxH
        })
        buttonRow(ctx, col, listOf(cancel to { d.dismiss() }))
        d.show()
        return d
    }

    fun input(ctx: Context, title: String? = null, hint: String = "", initial: String = "", numeric: Boolean = false, ok: String = "确定", cancel: String = "取消", onOk: (String) -> Unit): Dialog {
        val (d, col) = base(ctx)
        titleView(ctx, title)?.let { col.addView(it) }
        val edit = EditText(ctx).apply {
            setText(initial)
            this.hint = hint
            textSize = 16f
            setTextColor(GclTheme.label(ctx))
            setHintTextColor(GclTheme.tertiary(ctx))
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            background = GclTheme.rounded(GclTheme.cardHi(ctx), GclTheme.dp(ctx, 12).toFloat())
            setPadding(GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 12), GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 12))
        }
        col.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = GclTheme.dp(ctx, 4)
            bottomMargin = GclTheme.dp(ctx, 10)
        })
        buttonRow(ctx, col, listOf(
            cancel to { d.dismiss() },
            ok to { d.dismiss(); onOk(edit.text?.toString()?.trim().orEmpty()) }
        ))
        d.show()
        return d
    }

    fun progress(ctx: Context, title: String, message: String = "", cancelable: Boolean = false, onCancel: (() -> Unit)? = null): Progress {
        val (d, col) = base(ctx)
        d.setCancelable(false)
        titleView(ctx, title)?.let { col.addView(it) }
        val msg = TextView(ctx).apply {
            text = GclText.t(ctx, message)
            textSize = 14f
            setTextColor(GclTheme.secondary(ctx))
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, 0, 0, GclTheme.dp(ctx, 14))
        }
        col.addView(msg)
        val bar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
        }
        bar.progressTintList = android.content.res.ColorStateList.valueOf(GclTheme.label(ctx))
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(ctx, 6)).apply {
            bottomMargin = GclTheme.dp(ctx, 16)
        })
        if (cancelable) {
            buttonRow(ctx, col, listOf("取消" to { d.dismiss(); onCancel?.invoke() }))
        }
        d.show()
        return Progress(d, msg, bar)
    }
}
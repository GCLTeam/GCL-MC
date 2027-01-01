package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** 程序化构建 iOS 风格行组件的轻量工具（仅标准 View + GclTheme 令牌） */
object GclUi {
    fun text(ctx: Context, value: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = value
            textSize = sizeSp
            setTextColor(color)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

    fun image(ctx: Context, res: Int, sizeDp: Int, tint: Int): ImageView =
        ImageView(ctx).apply {
            setImageResource(res)
            GclTheme.tintIcon(this, tint)
            layoutParams = LinearLayout.LayoutParams(GclTheme.dp(ctx, sizeDp), GclTheme.dp(ctx, sizeDp))
            scaleType = ImageView.ScaleType.FIT_CENTER
            isClickable = false
        }

    fun divider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(ctx, 1))
        setBackgroundColor(GclTheme.separator(ctx))
    }

    fun space(ctx: Context, heightDp: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, GclTheme.dp(ctx, heightDp))
    }

    fun dividerInset(ctx: Context, leftDp: Int): View = View(ctx).apply {
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, GclTheme.dp(ctx, 1)
        )
        lp.marginStart = GclTheme.dp(ctx, leftDp)
        layoutParams = lp
        setBackgroundColor(GclTheme.separator(ctx))
    }

    /** 版本行：图标方块 + 标题/副标题 + 右侧状态（对勾或箭头） */
    fun versionRow(
        ctx: Context,
        title: String,
        subtitle: String,
        selected: Boolean,
        tint: Int = GclTheme.iconBg(),
        onClick: (View) -> Unit
    ): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 11), GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 11))
            isClickable = true
            isFocusable = true
            setOnClickListener(onClick)
        }
        val tile = ImageView(ctx).apply {
            setBackground(GclTheme.iconTile(ctx, tint, 38, 11f))
            setImageResource(com.tungsten.fcl.R.drawable.ic_gcl_cube)
            GclTheme.tintIcon(this, 0xFFFFFFFF.toInt())
            val p = GclTheme.dp(ctx, 8)
            setPadding(p, p, p, p)
        }
        row.addView(tile, LinearLayout.LayoutParams(GclTheme.dp(ctx, 38), GclTheme.dp(ctx, 38)))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = GclTheme.dp(ctx, 12)
            }
        }
        col.addView(text(ctx, title, 15f, GclTheme.label(ctx), true))
        col.addView(text(ctx, subtitle, 12f, GclTheme.secondary(ctx)).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(ctx, 3)
            }
        })
        row.addView(col)
        if (selected) {
            val check = ImageView(ctx).apply {
                setImageResource(com.tungsten.fcl.R.drawable.ic_gcl_check)
                GclTheme.tintIcon(this, GclTheme.label(ctx))
            }
            row.addView(check, LinearLayout.LayoutParams(GclTheme.dp(ctx, 18), GclTheme.dp(ctx, 18)))
        } else {
            val chev = ImageView(ctx).apply {
                setImageResource(com.tungsten.fcl.R.drawable.ic_gcl_chevron)
                GclTheme.tintIcon(this, GclTheme.tertiary(ctx))
            }
            row.addView(chev, LinearLayout.LayoutParams(GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 14)))
        }
        return row
    }

    /** 小号胶囊标签（蓝底描边、蓝色文字），用于“获取 / 安装 / 更新 / 卸载” */
    fun pillTag(ctx: Context, label: String, color: Int = GclTheme.label(ctx)): TextView =
        TextView(ctx).apply {
            text = label
            textSize = 13f
            setTextColor(color)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setBackground(
                GclTheme.roundedStroke(
                    GclTheme.withAlpha(color, 0x22), GclTheme.withAlpha(color, 0x66),
                    GclTheme.dp(ctx, 1), GclTheme.dp(ctx, 14f)
                )
            )
            setPadding(GclTheme.dp(ctx, 12), GclTheme.dp(ctx, 6), GclTheme.dp(ctx, 12), GclTheme.dp(ctx, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

    /**
     * GCL 1.7.5：竖屏 / 刘海屏 / 手势导航适配。
     * 把状态栏、挖孔与底部手势条的占用补进页面内容的 padding：
     * - 顶部让出状态栏与挖孔，标题不再顶到时钟与摄像头；
     * - 底部至少保留 minBottomDp（默认 96dp，悬浮 tab 栏 62+18dp 再加余量），列表最后一项不再被 tab 栏盖住；
     * - 软键盘弹出时把输入法高度也算进底部留白，配合 adjustResize 保证输入框可见。
     */
    fun fitSystemBars(scroll: View, content: View, minBottomDp: Int = 96) {
        val ctx = scroll.context
        val baseL = content.paddingLeft
        val baseT = content.paddingTop
        val baseR = content.paddingRight
        val baseB = content.paddingBottom
        val minBottom = GclTheme.dp(ctx, minBottomDp)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { _, insets ->
            val bars = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            val left = baseL + bars.left
            val top = baseT + bars.top
            val right = baseR + bars.right
            val bottom = maxOf(baseB, minBottom) + bars.bottom + ime.bottom
            if (content.paddingLeft != left || content.paddingTop != top || content.paddingRight != right || content.paddingBottom != bottom) {
                content.setPadding(left, top, right, bottom)
            }
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(scroll)
    }

    /** GCL 1.7.5：搜索框按「搜索/回车」键时收起键盘并清焦点（旧实现按回车无反应，键盘还一直挡着页面） */
    fun searchIme(edit: android.widget.EditText) {
        edit.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
        edit.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE || actionId == 0) {
                val imm = v.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.hideSoftInputFromWindow(v.windowToken, 0)
                v.clearFocus()
                true
            } else false
        }
    }

    /** 32kb → "31.3 KB" 之类的体积文本 */
    fun formatBytes(bytes: Long): String = when {
        bytes <= 0 -> "0 B"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }
}
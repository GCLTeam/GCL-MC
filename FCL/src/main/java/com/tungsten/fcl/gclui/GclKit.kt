package com.tungsten.fcl.gclui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/** v17 组件工厂：所有页面共用的标准 View 构件（只用标准 View + GclTheme 令牌） */
object GclKit {
    fun dp(ctx: Context, v: Number): Int = (v.toFloat() * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun text(ctx: Context, s: CharSequence, sp: Float, color: Int, weight: Int = 400, maxLines: Int = 1): TextView =
        TextView(ctx).apply {
            text = GclText.t(ctx, s)
            textSize = sp
            setTextColor(color)
            typeface = GclTheme.typeface(weight)
            includeFontPadding = false
            this.maxLines = maxLines
            ellipsize = if (maxLines == 1) TextUtils.TruncateAt.END else null
            setLineSpacing(0f, 1.25f)
        }

    fun icon(ctx: Context, res: Int, sizeDp: Number, tint: Int): ImageView =
        ImageView(ctx).apply {
            setImageResource(res)
            GclTheme.tintIcon(this, tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
            isClickable = false
        }

    /** 苦力怕版本图标：薄荷绿圆角方 + 深绿脸（对应 v17 的 creeperSvg） */
    fun creeper(ctx: Context, sizeDp: Number): View {
        val v = GclCreeperView(ctx)
        v.layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        return v
    }

    /**
     * GV1.0 修：账户头像。原来首页右上角和「我的」账户卡都拿应用图标（gcl_icon）当头像是错的；
     * 账户没有皮肤接口时，用账户名首字 + 按名字固定的底色做圆角头像。
     */
    fun accountAvatar(ctx: Context, name: String?, sizeDp: Number): TextView {
        val n = name?.trim().orEmpty()
        val label = if (n.isEmpty()) "?" else n.substring(0, 1).uppercase()
        val palette = intArrayOf(
            0xFF3DDC97.toInt(), 0xFF4C8DFF.toInt(), 0xFFFF9F43.toInt(),
            0xFFAF7AFF.toInt(), 0xFFFF6B81.toInt(), 0xFF2BC8C8.toInt()
        )
        val color = palette[Math.floorMod(n.hashCode(), palette.size)]
        val size = dp(ctx, sizeDp)
        return TextView(ctx).apply {
            text = label
            textSize = sizeDp.toFloat() * 0.46f
            typeface = GclTheme.typeface(700)
            setTextColor(0xFF052E22.toInt())
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = GclTheme.rounded(color, size * 0.28f)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }
    }

    /** 模组图标：中性灰方块 + cube 线图标（.modico） */
    fun modIcon(ctx: Context, sizeDp: Number = 44): FrameLayout {
        val size = dp(ctx, sizeDp)
        val f = FrameLayout(ctx).apply {
            background = GclTheme.rounded(GclTheme.iconBg2(), GclTheme.dp(ctx, sizeDp.toFloat() * 0.27f))
        }
        val ic = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_gcl_cube)
            GclTheme.tintIcon(this, 0xFFFFFFFF.toInt())
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        f.addView(ic, FrameLayout.LayoutParams(dp(ctx, sizeDp.toFloat() * 0.5f), dp(ctx, sizeDp.toFloat() * 0.5f), Gravity.CENTER))
        f.layoutParams = LinearLayout.LayoutParams(size, size)
        return f
    }

    /** 设置项小图标底（.set-ic 30dp，圆角 7.5dp） */
    fun setIcon(ctx: Context, res: Int, bg: Int, tint: Int = Color.WHITE, sizeDp: Number = 30): FrameLayout {
        val size = dp(ctx, sizeDp)
        val f = FrameLayout(ctx).apply {
            background = GclTheme.rounded(bg, GclTheme.dp(ctx, sizeDp.toFloat() * 0.25f))
        }
        val ic = ImageView(ctx).apply {
            setImageResource(res)
            GclTheme.tintIcon(this, tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        f.addView(ic, FrameLayout.LayoutParams(dp(ctx, sizeDp.toFloat() * 0.6f), dp(ctx, sizeDp.toFloat() * 0.6f), Gravity.CENTER))
        f.layoutParams = LinearLayout.LayoutParams(size, size)
        return f
    }

    /** 分组容器（.grp / .ap-grp） */
    fun group(ctx: Context, radiusDp: Number = 22): LinearLayout {
        val size = dp(ctx, radiusDp)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.rounded(GclTheme.card(ctx), GclTheme.dp(ctx, radiusDp.toFloat()))
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(ctx, 16), 0, dp(ctx, 16), 0) }
            GclTilt.attach(this, 2.4f)
        }
    }

    /** 分组内分隔线：左侧留出 64dp（无图标行 16dp） */
    fun divider(ctx: Context, leftDp: Int = 64): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)).apply {
            marginStart = dp(ctx, leftDp)
        }
        setBackgroundColor(GclTheme.separator(ctx))
    }

    /** 分组小标题（.ap-gh / .gf） */
    fun sectionLabel(ctx: Context, text: String, topDp: Int = 22): TextView =
        text(ctx, text, 13f, GclTheme.secondary(ctx), 400, 2).apply {
            setPadding(dp(ctx, 32), dp(ctx, topDp), dp(ctx, 20), dp(ctx, 7))
        }

    fun footnote(ctx: Context, text: String, topDp: Int = 7): TextView =
        text(ctx, text, 13f, GclTheme.secondary(ctx), 400, 3).apply {
            setPadding(dp(ctx, 32), dp(ctx, topDp), dp(ctx, 20), 0)
        }

    /** 标准行：可带 30dp 图标、标题/副标题、右侧值、箭头 */
    fun row(
        ctx: Context,
        title: String,
        sub: String? = null,
        iconRes: Int = 0,
        iconBg: Int = GclTheme.iconBg(),
        iconTint: Int = Color.WHITE,
        imageRes: Int = 0,
        value: String? = null,
        chevron: Boolean = true,
        titleColor: Int = GclTheme.label(ctx),
        minHeightDp: Int = 56,
        onClick: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(ctx, minHeightDp)
            setPadding(dp(ctx, 16), dp(ctx, 11), dp(ctx, 16), dp(ctx, 11))
            if (onClick != null) {
                isClickable = true
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }
        if (imageRes != 0) {
            val im = ImageView(ctx).apply {
                setImageResource(imageRes)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GclTheme.rounded(GclTheme.card(ctx), GclTheme.dp(ctx, 7.5f))
                clipToOutline = true
            }
            row.addView(im, LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30)))
        } else if (iconRes != 0) {
            row.addView(setIcon(ctx, iconRes, iconBg, iconTint))
        }
        val tx = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = if (imageRes != 0 || iconRes != 0) dp(ctx, 12) else 0
            }
        }
        tx.addView(text(ctx, title, 17f, titleColor, 500))
        if (!sub.isNullOrBlank()) {
            tx.addView(text(ctx, sub, 13f, GclTheme.secondary(ctx), 400).apply {
                setPadding(0, dp(ctx, 1), 0, 0)
            })
        }
        row.addView(tx)
        if (!value.isNullOrBlank()) {
            row.addView(text(ctx, value, 16f, GclTheme.secondary(ctx), 400).apply {
                setPadding(dp(ctx, 8), 0, 0, 0)
                gravity = Gravity.END
            })
        }
        if (chevron) row.addView(icon(ctx, R.drawable.ic_gcl_chevron, 18, GclTheme.tertiary(ctx)).apply {
            setPadding(dp(ctx, 4), 0, 0, 0)
        } as ImageView)
        return row
    }

    /** 无图标开关行（.row.no-icon） */
    fun switchRow(
        ctx: Context,
        title: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
        sub: String? = null,
        iconRes: Int = 0,
        iconBg: Int = GclTheme.iconBg()
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(ctx, 56)
            setPadding(dp(ctx, 16), dp(ctx, 11), dp(ctx, 16), dp(ctx, 11))
        }
        if (iconRes != 0) row.addView(setIcon(ctx, iconRes, iconBg))
        val tx = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (iconRes != 0) marginStart = dp(ctx, 12)
            }
        }
        tx.addView(text(ctx, title, 17f, GclTheme.label(ctx), 500))
        if (!sub.isNullOrBlank()) tx.addView(text(ctx, sub, 13f, GclTheme.secondary(ctx)).apply { setPadding(0, dp(ctx, 1), 0, 0) })
        row.addView(tx)
        val sw = GclSwitch(ctx).apply {
            setChecked(checked, animate = false, notify = false)
            onChanged = onChange
        }
        row.addView(sw, LinearLayout.LayoutParams(dp(ctx, 51), dp(ctx, 31)))
        row.isClickable = true
        row.setOnClickListener { sw.toggle() }
        return row
    }

    /** 版本行（.row：苦力怕图标 + 标题/副标题 + 已安装标记或「获取/安装」按钮） */
    fun versionRow(ctx: Context, item: GclData.VersionItem, subtitle: String, onClick: () -> Unit, onGet: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(ctx, 56)
            setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 10))
            isClickable = true
            setOnClickListener { onClick() }
        }
        // GV1.0.1：整合包实例用文件夹图标，普通/快照版本才用苦力怕脸图标（原来整合包也贴苦力怕，图标不对）
        if (item.type == 3) {
            row.addView(setIcon(ctx, R.drawable.ic_gcl_folder, GclTheme.blue(ctx), Color.WHITE, 42))
        } else {
            row.addView(creeper(ctx, 42))
        }
        val tx = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(ctx, 12) }
        }
        tx.addView(text(ctx, item.displayTitle(), 17f, GclTheme.label(ctx), 500))
        tx.addView(text(ctx, subtitle, 13f, GclTheme.secondary(ctx)).apply { setPadding(0, dp(ctx, 1), 0, 0) })
        row.addView(tx)
        if (item.installed) {
            val st = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, dp(ctx, 2), 0)
            }
            st.addView(icon(ctx, R.drawable.ic_gcl_check, 13, GclTheme.PRIMARY))
            st.addView(text(ctx, "已安装", 13.5f, GclTheme.PRIMARY, 500).apply { setPadding(dp(ctx, 3), 0, 0, 0) })
            row.addView(st)
        } else {
            val btn = text(ctx, if (item.type == 3) "安装" else "获取", 14f, GclTheme.ON_PRIMARY, 700).apply {
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 18), 0, dp(ctx, 18), 0)
                background = GclTheme.rounded(GclTheme.PRIMARY, GclTheme.dp(ctx, 15f))
                val h = dp(ctx, 30)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, h)
                minimumWidth = dp(ctx, 62)
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    onGet?.invoke()
                }
            }
            row.addView(btn)
        }
        return row
    }

    /** 玻璃容器：返回已挂好模糊背影与描边层的 FrameLayout */
    fun glassFrame(ctx: Context, radiusDp: Number = 16): FrameLayout {
        val f = FrameLayout(ctx)
        GclGlass.attach(f, radiusDp.toFloat())
        return f
    }

    /** 搜索框（真实 EditText，.searchbar / .site-search） */
    fun searchBox(ctx: Context, hint: String, glass: Boolean, onText: (String) -> Unit): Pair<View, EditText> {
        val height = dp(ctx, if (glass) 40 else 42)
        val container = if (glass) glassFrame(ctx, 14) else FrameLayout(ctx).apply {
            background = GclTheme.rounded(GclTheme.fill(ctx), GclTheme.dp(ctx, 14f))
        }
        val icon = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_gcl_search)
            GclTheme.tintIcon(this, GclTheme.tertiary(ctx))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        container.addView(icon, FrameLayout.LayoutParams(dp(ctx, 17), dp(ctx, 17), Gravity.START or Gravity.CENTER_VERTICAL).apply {
            marginStart = dp(ctx, 12)
        })
        val edit = EditText(ctx).apply {
            this.hint = hint
            setHintTextColor(GclTheme.tertiary(ctx))
            setTextColor(GclTheme.label(ctx))
            setTextSize(16f)
            background = null
            setSingleLine(true)
            includeFontPadding = false
            setPadding(0, 0, dp(ctx, 10), 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) = onText(s?.toString().orEmpty())
            })
        }
        container.addView(edit, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            marginStart = dp(ctx, 37)
        })
        container.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
            setMargins(dp(ctx, 16), dp(ctx, 6), dp(ctx, 16), dp(ctx, 12))
        }
        return container to edit
    }

    fun toast(ctx: Context, msg: String) {
        GclRouter.toast(msg)
    }
}

/** 苦力怕图标（viewBox 64：圆角 14 绿底 + 深绿五官） */
class GclCreeperView @JvmOverloads constructor(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val s = if (w in 1 until h && w > 0) w else h
        setMeasuredDimension(s, s)
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val k = s / 64f
        fill.color = GclTheme.PRIMARY
        val r = 14f * k
        canvas.drawRoundRect(RectF(0f, 0f, s, s), r, r, fill)
        fill.color = GclTheme.ON_PRIMARY
        canvas.drawRoundRect(14f * k, 20f * k, 26f * k, 32f * k, 1.5f * k, 1.5f * k, fill)
        canvas.drawRoundRect(38f * k, 20f * k, 50f * k, 32f * k, 1.5f * k, 1.5f * k, fill)
        canvas.drawRect(26f * k, 32f * k, 38f * k, 42f * k, fill)
        canvas.drawRect(18f * k, 42f * k, 28f * k, 56f * k, fill)
        canvas.drawRect(36f * k, 42f * k, 46f * k, 56f * k, fill)
    }
}

/** iOS 风格开关（.sw：51×31，开 = 薄荷绿，滑块白色带弹性） */
class GclSwitch @JvmOverloads constructor(context: Context) : View(context) {
    var isChecked: Boolean = false
        private set
    var onChanged: ((Boolean) -> Unit)? = null

    private var pos = 0f
    private var anim: ValueAnimator? = null
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density

    init {
        isClickable = true
        setOnClickListener { toggle() }
    }

    fun setChecked(v: Boolean, animate: Boolean = true, notify: Boolean = false) {
        if (isChecked == v) return
        isChecked = v
        if (notify) onChanged?.invoke(v)
        val target = if (v) 1f else 0f
        if (!animate) { pos = target; invalidate(); return }
        anim?.cancel()
        anim = ValueAnimator.ofFloat(pos, target).apply {
            duration = 240L
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener { pos = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    fun toggle() {
        performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        setChecked(!isChecked, true, true)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((51 * d).toInt(), (31 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val r = h / 2f
        track.color = blend(0x52787880, GclTheme.PRIMARY, pos)
        canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, track)
        val kr = h / 2f - 2 * d
        val cx = 2 * d + kr + (w - 4 * d - 2 * kr) * pos
        knob.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, h / 2f, kr, knob)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * tt).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * tt).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * tt).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * tt).toInt()
        )
    }
}
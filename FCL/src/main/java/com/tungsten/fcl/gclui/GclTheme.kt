package com.tungsten.fcl.gclui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.WindowInsetsControllerCompat

/**
 * GCL 1.8.0 界面令牌（v17 概念稿：黑玻璃 + 薄荷绿 #3DDC97，仅深色）。
 * - 主色 #3DDC97 / 按压 #2BB57A / 主色上的深字 #052E22 / 浅绿标签 #7DEBC2、#8CECC8
 * - 卡片 #1C1C1E / 二级卡 #2C2C2E / 分隔 rgba(84,84,88,.65) / 文本 #FFF、.60、.55
 * - 玻璃强度 glassLevel：0.30（透明）↔ 0.72（色调），由 GclGlass 统一换算
 * 仅用标准 View / Drawable / Canvas，不引入 Compose 或第三方库。
 */
object GclTheme {
    /** v17 主配色（旧绿 #30D158 作废） */
    const val PRIMARY = 0xFF3DDC97.toInt()
    const val PRESSED = 0xFF2BB57A.toInt()
    const val ON_PRIMARY = 0xFF052E22.toInt()
    const val TAG = 0xFF7DEBC2.toInt()
    const val TAG2 = 0xFF8CECC8.toInt()

    private const val CARD = 0xFF1C1C1E.toInt()
    private const val CARD_HI = 0xFF2C2C2E.toInt()
    private const val SEP = 0x2E545458.toInt()      // rgba(84,84,88,.65)
    private const val STROKE = 0x14FFFFFF            // rgba(255,255,255,.14)
    private const val LABEL = 0xFFFFFFFF.toInt()
    private const val LABEL2 = 0x99EBEBF5.toInt()    // .60
    private const val LABEL3 = 0x8CEBEBF5.toInt()    // .55
    private const val FILL = 0x3D767680              // rgba(118,118,128,.24)
    private const val FILL2 = 0x29767680             // rgba(118,118,128,.16)
    private const val RED = 0xFFFF453A.toInt()
    private const val ORANGE = 0xFFFF9F0A.toInt()
    private const val PURPLE = 0xFFBF5AF2.toInt()
    private const val TEAL = 0xFF64D2FF.toInt()
    private const val PINK = 0xFFFF375F.toInt()
    private const val YELLOW = 0xFFFFD60A.toInt()

    /** 玻璃强度：0.30 = 透明，0.72 = 色调（外观页滑块调节） */
    @Volatile
    var glassLevel: Float = 0.30f

    /** GV1.0：外观模式（dark / light / system）存 gcl_gv10 主题偏好，默认深色；深浅双主题令牌随之切换 */
    const val PREFS = "gcl_gv10"
    const val KEY_THEME = "theme_mode"
    @Volatile private var modeCache: String? = null
    @Volatile private var cachedDark: Boolean = true

    fun initTheme(ctx: Context) {
        modeCache = null
        dark(ctx)
    }

    fun setThemeMode(ctx: Context, mode: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, GclThemeMode.normalize(mode)).apply()
        modeCache = null
    }

    fun mode(ctx: Context): String {
        modeCache?.let { return it }
        val app = ctx.applicationContext
        val m = GclThemeMode.normalize(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, GclThemeMode.DARK))
        val sysDark = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        cachedDark = GclThemeMode.isDark(m, sysDark)
        modeCache = m
        return m
    }

    fun dark(ctx: Context): Boolean {
        mode(ctx)
        return cachedDark
    }

    fun bg(ctx: Context): Int = if (dark(ctx)) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    fun bgTop(ctx: Context): Int = if (dark(ctx)) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    fun card(ctx: Context): Int = if (dark(ctx)) CARD else 0xFFFFFFFF.toInt()
    fun cardHi(ctx: Context): Int = if (dark(ctx)) CARD_HI else 0xFFE5E5EA.toInt()
    fun glass(ctx: Context): Int = GclGlass.fillColor(glassLevel)
    fun stroke(ctx: Context): Int = if (dark(ctx)) STROKE else 0x1F000000
    fun separator(ctx: Context): Int = if (dark(ctx)) SEP else 0x2B3C3C43
    fun label(ctx: Context): Int = if (dark(ctx)) LABEL else 0xFF000000.toInt()
    fun secondary(ctx: Context): Int = if (dark(ctx)) LABEL2 else 0x993C3C43.toInt()
    fun tertiary(ctx: Context): Int = if (dark(ctx)) LABEL3 else 0x8C3C3C43.toInt()
    fun grouped(ctx: Context): Int = if (dark(ctx)) CARD else 0xFFFFFFFF.toInt()
    fun blue(ctx: Context): Int = label(ctx)
    fun blueDeep(): Int = ON_PRIMARY
    fun green(): Int = PRIMARY
    fun red(): Int = RED
    fun orange(): Int = ORANGE
    fun purple(): Int = PURPLE
    fun teal(): Int = TEAL
    fun pink(): Int = PINK
    fun yellow(): Int = YELLOW
    fun tabPill(ctx: Context): Int = if (dark(ctx)) 0x29FFFFFF else 0x1F000000
    fun tabSelected(ctx: Context): Int = if (dark(ctx)) 0x29FFFFFF else 0x1F000000
    fun field(ctx: Context): Int = FILL
    fun fill(ctx: Context): Int = FILL
    /** 选中态白底黑字 / 未选中半透明灰填充；薄荷绿仅留 GclSwitch 与状态小点 */
    fun chipSelectedBg(ctx: Context): Int = Color.WHITE
    fun chipSelectedFg(ctx: Context): Int = Color.BLACK
    fun chipNormalBg(ctx: Context): Int = FILL
    fun link(ctx: Context): Int = label(ctx)
    fun getBtnBg(ctx: Context): Int = FILL
    fun fill2(ctx: Context): Int = FILL2

    /** 设置项图标底：中性灰（#48484A / #3A3A3C） */
    fun iconBg(): Int = 0xFF3A3A3C.toInt()
    fun iconBg2(): Int = 0xFF3A3A3C.toInt()

    /** 系统字形：字重分 regular / medium / semibold / bold */
    fun typeface(weight: Int): Typeface = when {
        weight >= 700 -> Typeface.create("sans-serif", Typeface.BOLD)
        weight >= 500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

    fun dp(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density
    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun secondaryPill(ctx: Context, radiusDp: Number = 18): GradientDrawable =
        rounded(cardHi(ctx), dp(ctx, radiusDp.toFloat()))

    fun rounded(color: Int, radiusPx: Float): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radiusPx
    }

    fun roundedStroke(fill: Int, strokeColor: Int, strokeWidthPx: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = radiusPx
            setStroke(strokeWidthPx, strokeColor)
        }

    /** 标准卡片背景：圆角 22dp + 细描边 */
    fun cardBg(ctx: Context, radiusDp: Float = 18f): GradientDrawable =
        roundedStroke(card(ctx), stroke(ctx), dp(ctx, 1), dp(ctx, radiusDp))

    /** 分组列表容器：iOS Inset Grouped 圆角 22 */
    fun groupedBg(ctx: Context, radiusDp: Float = 18f): GradientDrawable =
        roundedStroke(grouped(ctx), stroke(ctx), dp(ctx, 1), dp(ctx, radiusDp))

    fun pill(color: Int): GradientDrawable = rounded(color, 1000f)

    fun ripple(content: Drawable, color: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(color), content, null)

    /** 兼容旧页面的渐变主卡：v17 起改为黑绿玻璃渐变 */
    fun heroGradient(radiusPx: Float): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xFF1C1C1E.toInt(), 0xFF141416.toInt(), 0xFF0A0A0B.toInt())
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
    }

    /** 启动按钮：白底圆角胶囊 */
    fun launchPill(ctx: Context): GradientDrawable = rounded(0xFFFFFFFF.toInt(), dp(ctx, 18f))

    
    fun setText(v: TextView, text: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false) {
        v.text = GclText.t(v.context, text)
        v.setTextSize(sizeSp)
        v.setTextColor(color)
        v.typeface = if (bold) typeface(700) else typeface(400)
        v.includeFontPadding = false
    }

    fun setText(v: TextView, text: CharSequence, sizeSp: Float, color: Int, weight: Int) {
        v.text = GclText.t(v.context, text)
        v.setTextSize(sizeSp)
        v.setTextColor(color)
        v.typeface = typeface(weight)
        v.includeFontPadding = false
    }

    fun tintIcon(view: ImageView, color: Int) {
        view.imageTintList = ColorStateList.valueOf(color)
    }

    /** 状态栏 / 导航栏：透明底 + 深色外观下用浅色图标 */
    fun applySystemBars(window: Window, ctx: Context) {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        val light = !dark(ctx)
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
    }

    /** 小圆点（状态灯）背景 */
    fun dot(ctx: Context, color: Int, sizeDp: Int = 8): GradientDrawable =
        rounded(color, dp(ctx, sizeDp.toFloat()) / 2f).apply {
            setSize(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }

    /** 圆角方块图标底 */
    fun iconTile(ctx: Context, color: Int, sizeDp: Int, radiusDp: Float = sizeDp * 0.28f): GradientDrawable =
        rounded(color, dp(ctx, radiusDp))

    fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun px(ctx: Context, dp: Float): Int = (dp(ctx, dp) + 0.5f).toInt()
}
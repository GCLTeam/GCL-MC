package com.tungsten.fcl.gclui

import android.content.Context
import android.content.res.ColorStateList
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
import com.tungsten.fcllibrary.component.theme.ThemeEngine

/**
 * GCL 1.3.0 界面令牌（V6 深色玻璃，经用户确认的 A 组概念稿）：
 * 石墨黑底 + 蓝色渐变主卡 + 底部悬浮胶囊四 tab；浅色模式跟随同一套令牌反转。
 * 仅用 FCL 自研 view 体系（标准 View / Drawable / 自定义 onDraw），不引入 Compose。
 */
object GclTheme {
    private const val BRAND_BLUE_DARK = 0xFF0A84FF.toInt()
    private const val BRAND_BLUE_LIGHT = 0xFF007AFF.toInt()
    private const val BRAND_BLUE_DEEP = 0xFF0B5CFF.toInt()
    private const val GREEN = 0xFF30D158.toInt()
    private const val RED = 0xFFFF453A.toInt()
    private const val ORANGE = 0xFFFF9F0A.toInt()
    private const val PURPLE = 0xFFBF5AF2.toInt()
    private const val TEAL = 0xFF64D2FF.toInt()

    fun dark(ctx: Context): Boolean = ThemeEngine.isNightMode(ctx)

    fun bg(ctx: Context): Int = if (dark(ctx)) 0xFF03050A.toInt() else 0xFFF2F2F7.toInt()
    fun bgTop(ctx: Context): Int = if (dark(ctx)) 0xFF0A1020.toInt() else 0xFFFAFBFF.toInt()
    fun card(ctx: Context): Int = if (dark(ctx)) 0xFF12151D.toInt() else 0xFFFFFFFF.toInt()
    fun cardHi(ctx: Context): Int = if (dark(ctx)) 0xFF1B1F2A.toInt() else 0xFFF7F8FB.toInt()
    fun glass(ctx: Context): Int = if (dark(ctx)) 0xE6141720.toInt() else 0xE6FFFFFF.toInt()
    fun stroke(ctx: Context): Int = if (dark(ctx)) 0x22FFFFFF else 0x14000000
    fun separator(ctx: Context): Int = if (dark(ctx)) 0x14FFFFFF else 0x12000000
    fun label(ctx: Context): Int = if (dark(ctx)) 0xFFFFFFFF.toInt() else 0xFF111318.toInt()
    fun secondary(ctx: Context): Int = if (dark(ctx)) 0xFF98A0AE.toInt() else 0xFF6B7280.toInt()
    fun tertiary(ctx: Context): Int = if (dark(ctx)) 0xFF5E6675.toInt() else 0xFF9CA3AF.toInt()
    fun blue(ctx: Context): Int = if (dark(ctx)) BRAND_BLUE_DARK else BRAND_BLUE_LIGHT
    fun blueDeep(): Int = BRAND_BLUE_DEEP
    fun green(): Int = GREEN
    fun red(): Int = RED
    fun orange(): Int = ORANGE
    fun purple(): Int = PURPLE
    fun teal(): Int = TEAL
    fun tabPill(ctx: Context): Int = if (dark(ctx)) 0x26FFFFFF else 0x14000000
    fun tabSelected(ctx: Context): Int = if (dark(ctx)) 0x260A84FF else 0x14007AFF
    fun field(ctx: Context): Int = if (dark(ctx)) 0xFF1A1D26.toInt() else 0xFFFFFFFF.toInt()

    fun dp(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density
    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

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

    /** 标准玻璃卡片背景：圆角 22dp + 1dp 半透明描边 */
    fun cardBg(ctx: Context, radiusDp: Float = 22f): GradientDrawable =
        roundedStroke(card(ctx), stroke(ctx), dp(ctx, 1), dp(ctx, radiusDp))

    fun pill(color: Int): GradientDrawable = rounded(color, 1000f)

    fun ripple(content: Drawable, color: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(color), content, null)

    /** 主蓝渐变：亮蓝 → 深蓝（V6 主卡与启动按钮） */
    fun heroGradient(radiusPx: Float): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xFF3AA0FF.toInt(), 0xFF0A7BFF.toInt(), 0xFF0B46E0.toInt())
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
    }

    /** 启动按钮：白底圆角胶囊（V6 概念稿主卡内白色大按钮） */
    fun launchPill(ctx: Context): GradientDrawable = rounded(0xFFFFFFFF.toInt(), dp(ctx, 18f))

    fun secondaryPill(ctx: Context): GradientDrawable =
        roundedStroke(if (dark(ctx)) 0x1FFFFFFF else 0x14000000, stroke(ctx), dp(ctx, 1), dp(ctx, 18f))

    fun setText(v: TextView, text: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false) {
        v.text = text
        v.setTextSize(sizeSp)
        v.setTextColor(color)
        v.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        v.includeFontPadding = false
    }

    fun tintIcon(view: ImageView, color: Int) {
        view.imageTintList = ColorStateList.valueOf(color)
    }

    /** 状态栏 / 导航栏：透明底 + 按亮暗切图标颜色 */
    fun applySystemBars(window: Window, ctx: Context) {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark(ctx)
        controller.isAppearanceLightNavigationBars = !dark(ctx)
    }

    /** 小圆点（状态灯）背景 */
    fun dot(ctx: Context, color: Int, sizeDp: Int = 8): GradientDrawable =
        rounded(color, dp(ctx, sizeDp.toFloat()) / 2f).apply {
            setSize(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }

    /** 圆角方块图标底：蓝色渐变（版本图标/功能入口） */
    fun iconTile(ctx: Context, color: Int, sizeDp: Int, radiusDp: Float = sizeDp * 0.28f): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, darken(color, 0.72f))).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp)
        }

    fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun px(ctx: Context, dp: Float): Int = (dp(ctx, dp) + 0.5f).toInt()
}
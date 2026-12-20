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
 * GCL 1.5.0 界面令牌（v5 概念：iOS 26 / Apple Games）。
 * 纯黑底、系统分组灰 #1C1C1E、系统蓝 #0A84FF、系统绿 #30D158；浅色模式按 iOS 系统色反转。
 * 仅用标准 View / Drawable / Canvas，不引入 Compose。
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
    private const val PINK = 0xFFFF375F.toInt()
    private const val YELLOW = 0xFFFFD60A.toInt()

    fun dark(ctx: Context): Boolean = ThemeEngine.isNightMode(ctx)

    fun bg(ctx: Context): Int = if (dark(ctx)) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    fun bgTop(ctx: Context): Int = if (dark(ctx)) 0xFF0A0A0B.toInt() else 0xFFFFFFFF.toInt()
    fun card(ctx: Context): Int = if (dark(ctx)) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
    fun cardHi(ctx: Context): Int = if (dark(ctx)) 0xFF2C2C2E.toInt() else 0xFFF2F2F7.toInt()
    fun glass(ctx: Context): Int = if (dark(ctx)) 0x991C1C1E.toInt() else 0xB8FFFFFF.toInt()
    fun stroke(ctx: Context): Int = if (dark(ctx)) 0x1FFFFFFF else 0x14000000
    fun separator(ctx: Context): Int = if (dark(ctx)) 0x1AFFFFFF else 0x1F000000
    fun label(ctx: Context): Int = if (dark(ctx)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    fun secondary(ctx: Context): Int = if (dark(ctx)) 0x99EBEBF5.toInt() else 0x993C3C43.toInt()
    fun tertiary(ctx: Context): Int = if (dark(ctx)) 0x4DEBEBF5 else 0x4D3C3C43
    fun blue(ctx: Context): Int = if (dark(ctx)) BRAND_BLUE_DARK else BRAND_BLUE_LIGHT
    fun blueDeep(): Int = BRAND_BLUE_DEEP
    fun green(): Int = GREEN
    fun red(): Int = RED
    fun orange(): Int = ORANGE
    fun purple(): Int = PURPLE
    fun teal(): Int = TEAL
    fun pink(): Int = PINK
    fun yellow(): Int = YELLOW
    fun tabPill(ctx: Context): Int = if (dark(ctx)) 0x26FFFFFF else 0x14000000
    fun tabSelected(ctx: Context): Int = if (dark(ctx)) 0x260A84FF else 0x14007AFF
    fun field(ctx: Context): Int = if (dark(ctx)) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
    fun grouped(ctx: Context): Int = if (dark(ctx)) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
    fun fill(ctx: Context): Int = if (dark(ctx)) 0x1F767680 else 0x1F767680

    /** Apple 系统字形：SF 缺失时回退到 Roboto / 思源，字重分 regular / medium / semibold / bold */
    fun typeface(weight: Int): Typeface = when {
        weight >= 700 -> Typeface.create("sans-serif", Typeface.BOLD)
        weight >= 500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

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

    /** 分组列表容器：iOS Inset Grouped 圆角 26 */
    fun groupedBg(ctx: Context, radiusDp: Float = 26f): GradientDrawable =
        roundedStroke(grouped(ctx), stroke(ctx), dp(ctx, 1), dp(ctx, radiusDp))

    fun pill(color: Int): GradientDrawable = rounded(color, 1000f)

    fun ripple(content: Drawable, color: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(color), content, null)

    /** 主蓝渐变：兼容旧页面的 V6 主卡与按钮，新页面优先使用黑底卡片与系统蓝文字 */
    fun heroGradient(radiusPx: Float): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xFF3AA0FF.toInt(), 0xFF0A7BFF.toInt(), 0xFF0B46E0.toInt())
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
    }

    /** 启动按钮：白底圆角胶囊 */
    fun launchPill(ctx: Context): GradientDrawable = rounded(0xFFFFFFFF.toInt(), dp(ctx, 18f))

    fun secondaryPill(ctx: Context): GradientDrawable =
        roundedStroke(if (dark(ctx)) 0x1FFFFFFF else 0x14000000, stroke(ctx), dp(ctx, 1), dp(ctx, 18f))

    fun setText(v: TextView, text: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false) {
        v.text = text
        v.setTextSize(sizeSp)
        v.setTextColor(color)
        v.typeface = if (bold) typeface(700) else typeface(400)
        v.includeFontPadding = false
    }

    fun setText(v: TextView, text: CharSequence, sizeSp: Float, color: Int, weight: Int) {
        v.text = text
        v.setTextSize(sizeSp)
        v.setTextColor(color)
        v.typeface = typeface(weight)
        v.includeFontPadding = false
        v.letterSpacing = when {
            sizeSp >= 28f -> -0.022f
            sizeSp >= 20f -> -0.012f
            else -> 0f
        }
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

    /** 圆角方块图标底：单色渐变（站点 / 版本图标） */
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
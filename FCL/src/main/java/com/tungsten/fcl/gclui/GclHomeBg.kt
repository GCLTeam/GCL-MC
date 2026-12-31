package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.tungsten.fcl.R
import java.io.File

/**
 * GV1.0.2 首页顶部大图（可自定义）：
 * - "default"：各轮播页自带的配图（原行为）
 * - "preset:N"：6 套官方现成背景（hero1..hero6）
 * - "file:<绝对路径>"：从相册选的一张图
 */
object GclHomeBg {
    private const val PREFS = "gcl_home_bg"
    private const val KEY = "value"
    private const val PRESETS = 6

    val presetRes = intArrayOf(
        R.drawable.hero1, R.drawable.hero2, R.drawable.hero3,
        R.drawable.hero4, R.drawable.hero5, R.drawable.hero6
    )

    fun value(ctx: Context): String = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "default") ?: "default"

    fun set(ctx: Context, v: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, v).commit()
    }

    fun reset(ctx: Context) = set(ctx, "default")

    fun presetIndex(ctx: Context): Int {
        val v = value(ctx)
        if (!v.startsWith("preset:")) return -1
        return (v.removePrefix("preset:").toIntOrNull() ?: 0).coerceIn(1, PRESETS) - 1
    }

    fun file(ctx: Context): File? {
        val v = value(ctx)
        if (!v.startsWith("file:")) return null
        val f = File(v.removePrefix("file:"))
        return if (f.exists()) f else null
    }

    /** 首页大图自定义背景：未自定义时返回 null（沿用轮播自带配图） */
    fun drawable(ctx: Context): Drawable? {
        val idx = presetIndex(ctx)
        if (idx >= 0) return runCatching { ctx.getDrawable(presetRes[idx]) }.getOrNull()
        val f = file(ctx) ?: return null
        return runCatching {
            val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return null
            BitmapDrawable(ctx.resources, bmp)
        }.getOrNull()
    }
}

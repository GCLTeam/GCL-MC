package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity

/**
 * 外观推入页（v17 #appearance · Liquid Glass 设置页）：
 * 外观（深色当前可选、浅色 1.8.0 后提供）、Liquid Glass（透明 / 色调）、玻璃强度滑块。
 * 调节结果实时作用于全应用玻璃面板（Tab 栏、搜索键、推入页返回钮、启动面板、键位预览），并持久化。
 */
class GclAppearancePage(activity: MainActivity) : GclPushPage(activity) {
    private val prefs = c.getSharedPreferences("gcl_v18_ui", Context.MODE_PRIVATE)
    private var level = GclTheme.glassLevel
    private var tickClear: ImageView? = null
    private var tickTint: ImageView? = null
    private var slider: GclGlassSlider? = null

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        level = prefs.getFloat("glass_level", GclTheme.glassLevel).coerceIn(0.30f, 0.72f)
        GclTheme.glassLevel = level
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

        // ---------- 外观 ----------
        col.addView(gf("外观", 6))
        val modeGroup = GclKit.group(c).apply { layoutParams = groupLp(2) }
        val modes = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(20), dp(16), dp(16))
        }
        // GV1.0：浅色 / 深色 / 自动 三种外观模式，切换即保存并重建主界面让整套令牌生效
        val curMode = GclTheme.mode(c)
        val darkNow = GclTheme.dark(c)
        modes.addView(ModeTile("浅色", true, !darkNow) {
            if (curMode == GclThemeMode.LIGHT) GclRouter.toast("当前已是浅色外观")
            else { GclTheme.setThemeMode(c, GclThemeMode.LIGHT); activity.recreate() }
        })
        modes.addView(View(c), LinearLayout.LayoutParams(dp(34), 1))
        modes.addView(ModeTile("深色", false, darkNow) {
            if (curMode == GclThemeMode.DARK) GclRouter.toast("当前已是深色外观")
            else { GclTheme.setThemeMode(c, GclThemeMode.DARK); activity.recreate() }
        })
        modeGroup.addView(modes)
        modeGroup.addView(GclKit.divider(c, 16))
        modeGroup.addView(GclKit.row(c, "自动", "跟随系统切换浅色 / 深色（当前：${GclThemeMode.label(curMode)}）", chevron = false, minHeightDp = 50) {
            if (curMode == GclThemeMode.SYSTEM) GclRouter.toast("当前已是自动")
            else { GclTheme.setThemeMode(c, GclThemeMode.SYSTEM); activity.recreate() }
        })
        col.addView(modeGroup)

        // ---------- Liquid Glass ----------
        col.addView(gf("Liquid Glass"))
        val preview = FrameLayout(c).apply {
            layoutParams = groupLp(0).apply {
                setMargins(dp(16), 0, dp(16), 0)
                height = dp(172)
            }
            clipToOutline = true
            background = GclTheme.rounded(0xFF141416.toInt(), dp(24).toFloat())
        }
        preview.addView(ImageView(c).apply {
            setImageResource(R.drawable.hero1)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val chipbar = GclKit.glassFrame(c, 21)
        val chipRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        listOf(R.drawable.ic_gcl_folder, R.drawable.ic_gcl_cube, R.drawable.ic_gcl_reply).forEachIndexed { i, res ->
            chipRow.addView(GclKit.icon(c, res, 21, GclTheme.label(c)).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }.let { iv ->
                val f = FrameLayout(c).apply {
                    addView(iv, FrameLayout.LayoutParams(dp(37), dp(37), Gravity.CENTER))
                }
                f
            }, LinearLayout.LayoutParams(dp(37), dp(37)).apply { if (i > 0) marginStart = dp(12) })
        }
        chipbar.addView(chipRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(47)))
        preview.addView(chipbar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(47), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(14)
        })
        col.addView(preview)

        val glassGroup = GclKit.group(c).apply { layoutParams = groupLp(12) }
        val rowClear = tickRow("透明") { setLevel(0.30f) }
        val rowTint = tickRow("色调") { setLevel(0.72f) }
        tickClear = rowClear.second
        tickTint = rowTint.second
        glassGroup.addView(rowClear.first)
        glassGroup.addView(GclKit.divider(c, 16))
        glassGroup.addView(rowTint.first)
        col.addView(glassGroup)
        col.addView(GclKit.footnote(c, "真折射液态玻璃（GV1.0.1）：面板边缘按圆角透镜折射背景、带轻微色散与上亮下暗的玻璃高光，不再是一层糊上去的假毛玻璃。“透明”更通透；“色调”提高不透明度与对比度。"))

        // ---------- 玻璃强度 ----------
        col.addView(gf("玻璃强度"))
        val sliderGroup = GclKit.group(c).apply { layoutParams = groupLp(2) }
        val holder = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        val lab = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        lab.addView(GclKit.text(c, "透明", 13f, GclTheme.secondary(c)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        lab.addView(GclKit.text(c, "色调", 13f, GclTheme.secondary(c)))
        holder.addView(lab)
        val s = GclGlassSlider(c).apply {
            fraction = (level - 0.30f) / (0.72f - 0.30f)
            onFraction = { f ->
                level = 0.30f + f * (0.72f - 0.30f)
                applyLevel(save = false)
            }
            onReleased = { applyLevel(save = true) }
        }
        slider = s
        holder.addView(s, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply { topMargin = dp(8) })
        sliderGroup.addView(holder)
        col.addView(sliderGroup)
        col.addView(GclKit.footnote(c, "往左更通透、更接近纯玻璃；往右色调更实、对比度更高。拖动时整页玻璃实时变化。"))
        col.addView(GclKit.footnote(c, "外观设置会应用到整个 GCL 界面，包括底部 Tab 栏、按钮与弹出面板。"))

        // ---------- 界面缩放（合入 FCL 的 UiScale 六档，GV1.0.1）----------
        col.addView(gf("界面缩放"))
        val scaleGroup = GclKit.group(c).apply { layoutParams = groupLp(2) }
        val curScale = runCatching { com.tungsten.fcllibrary.util.UiScale.getScale(c) }.getOrDefault(100)
        scaleGroup.addView(GclKit.row(c, "界面缩放", "整体放大或缩小界面与文字，六档可调", value = "$curScale%") {
            val vals = com.tungsten.fcllibrary.util.UiScale.SCALES
            val labels = vals.map { "$it%" }
            val sel = vals.indexOf(curScale).coerceAtLeast(0)
            GclDialog.list(c, "界面缩放", labels, sel) { which ->
                val v = vals.getOrNull(which) ?: return@list
                com.tungsten.fcllibrary.util.UiScale.setScale(c, v)
                GclRouter.toast("界面缩放：$v%，正在重建界面…")
                runCatching { activity.recreate() }
            }
        })
        col.addView(scaleGroup)
        col.addView(GclKit.footnote(c, "档位：75% / 100% / 125% / 150% / 175% / 200%，切换后界面会重建生效。"))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))

        paintTicks()
        return frameWithHeader("外观", "返回", col)
    }

    private fun gf(text: String, topDp: Int = 22): TextView = GclKit.text(c, text, 13f, GclTheme.secondary(c)).apply {
        setPadding(dp(32), dp(topDp), dp(20), dp(7))
    }

    private fun groupLp(topDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(topDp), dp(16), 0)
        }

    private fun tickRow(label: String, onClick: () -> Unit): Pair<View, ImageView> {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            isClickable = true
            setOnClickListener { onClick() }
        }
        row.addView(GclKit.text(c, label, 17f, GclTheme.label(c), 400), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val tick = GclKit.icon(c, R.drawable.ic_gcl_check, 20, GclTheme.PRIMARY)
        row.addView(tick)
        return row to tick
    }

    private fun paintTicks() {
        tickClear?.alpha = if (level < (0.30f + 0.72f) / 2f) 1f else 0f
        tickTint?.alpha = if (level >= (0.30f + 0.72f) / 2f) 1f else 0f
        slider?.fraction = (level - 0.30f) / (0.72f - 0.30f)
    }

    private fun setLevel(v: Float) {
        level = v.coerceIn(0.30f, 0.72f)
        if (slider != null) slider!!.fraction = (level - 0.30f) / (0.72f - 0.30f)
        applyLevel(save = true)
    }

    private fun applyLevel(save: Boolean) {
        GclTheme.glassLevel = level
        paintTicks()
        GclGlass.refreshNow()
        if (save) prefs.edit().putFloat("glass_level", level).apply()
    }

    /** 浅 / 深色预览小样（v17 .ap-mode） */
    @SuppressLint("ViewConstructor")
    private inner class ModeTile(private val label: String, private val light: Boolean, private val on: Boolean, private val onClick: () -> Unit) : LinearLayout(c) {
        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            setOnClickListener { onClick() }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (childCount > 0) return
            val mb = FrameLayout(c).apply {
                clipToOutline = true
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    if (light) intArrayOf(0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), 0xFFD1D1D6.toInt())
                    else intArrayOf(0xFF3A3A3C.toInt(), 0xFF141416.toInt(), 0xFF000000.toInt())
                ).apply {
                    cornerRadius = dp(15).toFloat()
                    if (on) setStroke(dp(2), GclTheme.PRIMARY)
                }
            }
            mb.addView(GclKit.text(c, "9:41", 10f, if (light) 0xFF1D1D1F.toInt() else 0xE6FFFFFF.toInt(), 700).apply {
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply {
                topMargin = dp(8)
            })
            mb.addView(View(c).apply {
                background = GclTheme.roundedStroke(0x38FFFFFF, 0x80FFFFFF.toInt(), dp(1), dp(8).toFloat())
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16), Gravity.BOTTOM).apply {
                leftMargin = dp(8); rightMargin = dp(8); bottomMargin = dp(14)
            })
            addView(mb, LayoutParams(dp(78), dp(158)))
            val radioWrap = FrameLayout(c).apply {
                clipToOutline = true
                background = if (on) GclTheme.rounded(GclTheme.PRIMARY, dp(11).toFloat())
                else GclTheme.roundedStroke(0x00000000, 0x59EBEBF5, dp(2), dp(11).toFloat())
            }
            if (on) {
                val ic = ImageView(c).apply {
                    setImageResource(R.drawable.ic_gcl_check)
                    GclTheme.tintIcon(this, Color.WHITE)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                radioWrap.addView(ic, FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER))
            }
            addView(radioWrap, LayoutParams(dp(22), dp(22)).apply { topMargin = dp(9) })
            addView(GclKit.text(c, label, 13.5f, if (on) GclTheme.label(c) else GclTheme.secondary(c), if (on) 600 else 400).apply {
                gravity = Gravity.CENTER
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
    }
}

/** 玻璃强度滑块（透明 ↔ 色调）：轨道 4dp，薄荷绿已选段 + 白色圆钮 24dp */
class GclGlassSlider @JvmOverloads constructor(context: Context) : View(context) {
    var fraction: Float = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var onFraction: ((Float) -> Unit)? = null
    var onReleased: (() -> Unit)? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private val pad = 14f * d

    init {
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cy = h / 2f
        val left = pad; val right = w - pad
        val th = 4f * d
        trackPaint.color = 0x52787880
        canvas.drawRoundRect(RectF(left, cy - th / 2, right, cy + th / 2), th / 2, th / 2, trackPaint)
        val kx = left + (right - left) * fraction
        fillPaint.color = GclTheme.PRIMARY
        canvas.drawRoundRect(RectF(left, cy - th / 2, kx, cy + th / 2), th / 2, th / 2, fillPaint)
        knobPaint.color = Color.WHITE
        canvas.drawCircle(kx, cy, 11f * d, knobPaint)
        knobPaint.color = 0x22000000
        canvas.drawCircle(kx, cy, 16f * d, knobPaint)
        knobPaint.color = Color.WHITE
        canvas.drawCircle(kx, cy, 11f * d, knobPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val left = pad; val right = width - pad
        if (right <= left) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val f = ((event.x - left) / (right - left)).coerceIn(0f, 1f)
                fraction = f
                onFraction?.invoke(f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                onReleased?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
package com.tungsten.fcl.gclui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.mio.skin.CrouchAnimation
import com.mio.skin.IdleAnimation
import com.mio.skin.PlayerAnimation
import com.mio.skin.RunningAnimation
import com.mio.skin.SitAnimation
import com.mio.skin.SkinRenderer
import com.mio.skin.SkinViewer
import com.mio.skin.WalkingAnimation
import com.mio.skin.WaveAnimation
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.WebActivity
import com.tungsten.fcl.gclui.GclV16.LookType
import com.tungsten.fcl.setting.Profiles
import java.io.File

/**
 * 「外观与贴图」推入页（GV1.0.2 重做）：
 * - 顶部 3D 预览卡：皮肤 / 披风用 SkinViewer 实时渲染（单指拖动旋转、双指缩放、松手回正），
 *   图腾 / 鞘翅 / 潜影盒显示 2D 贴图预览；
 * - 六动作按钮：站立 / 走路 / 奔跑 / 潜行 / 坐下 / 挥手（对齐概念稿与口径第 13 条）；
 * - 五类贴图库：皮肤 / 披风 / 图腾 / 鞘翅 / 潜影盒，点列表设为当前；
 * - 「3D 绘制」白胶囊主按钮进入绘制页；「导入图片」「生成资源包」玻璃胶囊次按钮。
 */
class GclLookPage(activity: MainActivity) : GclPushPage(activity) {
    private lateinit var chipRow: LinearLayout
    private lateinit var listCol: LinearLayout
    private lateinit var hint: TextView
    private lateinit var stage: FrameLayout
    private lateinit var actScroll: HorizontalScrollView
    private lateinit var actRow: LinearLayout
    private var current: LookType = LookType.SKIN

    private var renderer: SkinRenderer? = null
    private var viewer: SkinViewer? = null
    private var previewType: LookType? = null
    private var flatPreview: ImageView? = null

    private val ACTIONS = arrayOf("站立", "走路", "奔跑", "潜行", "坐下", "挥手")
    private var actionName = "站立"
    private val actChips = HashMap<String, TextView>()

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val wrap = frameWithHeader("外观与贴图", "我的", col)

        col.addView(GclKit.text(c, "自定义皮肤、图腾、披风、鞘翅与潜影盒贴图：可 3D 绘制或导入图片，按类别切换生效。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            maxLines = 3
        })

        // ---------- 3D 预览卡 ----------
        stage = FrameLayout(c).apply {
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(0xFF141416.toInt())
                setStroke(dp(1), GclTheme.stroke(c))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(312)).apply {
                setMargins(dp(16), dp(12), dp(16), 0)
            }
        }
        col.addView(stage)

        // ---------- 六动作按钮 ----------
        actScroll = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), 0)
        }
        actRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        actScroll.addView(actRow)
        col.addView(actScroll)
        buildActionChips()

        // ---------- 类别切换 ----------
        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(2))
        }
        chipRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(chipRow)
        col.addView(hs)

        // ---------- 操作按钮：白胶囊主按钮 + 两个玻璃胶囊 ----------
        val actions = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(primaryBtn("3D 绘制") { openPaint() })
        actions.addView(glassBtn("导入图片") { activity.pickLookImage(current.key) })
        actions.addView(glassBtn("生成资源包") { buildPack() })
        // GV1.0.2：皮肤站入口已挪到「我的 → 社区与站点 → 皮肤站网页」
        val hs2 = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), 0)
        }
        hs2.addView(actions)
        col.addView(hs2)

        hint = GclKit.text(c, "", 12f, GclTheme.tertiary(c), maxLines = 4).apply {
            setPadding(dp(20), dp(10), dp(20), 0)
        }
        col.addView(hint)

        listCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(120))
        }
        col.addView(listCol)

        rebuildChips()
        refresh()
        return wrap
    }

    override fun onWillPop(): Boolean = true

    // ======================== 预览卡 ========================

    private fun animOf(name: String): PlayerAnimation = when (name) {
        "走路" -> WalkingAnimation()
        "奔跑" -> RunningAnimation()
        "潜行" -> CrouchAnimation(showProgress = true, runOnce = true)
        "坐下" -> SitAnimation()
        "挥手" -> WaveAnimation()
        else -> IdleAnimation()
    }

    private fun buildActionChips() {
        actChips.clear()
        actRow.removeAllViews()
        for (a in ACTIONS) {
            val tv = TextView(c).apply {
                text = a
                textSize = 13.5f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    actionName = a
                    renderer?.playAnimation(animOf(a))
                    refreshActionChips()
                }
            }
            actChips[a] = tv
            actRow.addView(tv)
        }
        refreshActionChips()
    }

    private fun refreshActionChips() {
        for ((name, tv) in actChips) {
            val sel = name == actionName
            tv.background = GclTheme.rounded(if (sel) Color.WHITE else GclTheme.cardHi(c), dp(18).toFloat())
            tv.setTextColor(if (sel) Color.BLACK else GclTheme.label(c))
            tv.setTypeface(if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
        }
    }

    /** 按当前类别重建预览卡内容（只在类别变化时重建，避免每次刷新重开 GL 线程） */
    private fun ensurePreview() {
        if (previewType == current) return
        previewType = current
        viewer?.onPause()
        viewer = null
        renderer = null
        flatPreview = null
        stage.removeAllViews()
        val t = current
        if (t == LookType.SKIN || t == LookType.CAPE) {
            val r = SkinRenderer(c).apply {
                overlayEnabled = true
                playAnimation(animOf(actionName))
            }
            val v = SkinViewer(c).apply {
                setRenderer(r, resources.displayMetrics.density)
                paintMode = false
            }
            stage.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            renderer = r
            viewer = v
            if (isAttachedToWindow) v.onResume()
            // 左上角标签
            stage.addView(tag(tagText()).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.TOP or Gravity.START
                    setMargins(dp(14), dp(14), 0, 0)
                }
            })
            // 左下角手势提示
            stage.addView(GclKit.text(c, "拖动旋转 · 双指缩放", 11.5f, GclTheme.tertiary(c)).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.BOTTOM or Gravity.START
                    setMargins(dp(16), 0, 0, dp(12))
                }
            })
            // 右上角正视复位
            stage.addView(TextView(c).apply {
                text = "正视"
                textSize = 12.5f
                setTextColor(GclTheme.label(c))
                includeFontPadding = false
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GclTheme.roundedStroke(GclTheme.cardHi(c), GclTheme.stroke(c), dp(1), dp(14).toFloat())
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.TOP or Gravity.END
                    setMargins(0, dp(12), dp(12), 0)
                }
                setOnClickListener {
                    renderer?.resetRotation()
                    renderer?.setScale(1f)
                }
            })
        } else {
            val iv = ImageView(c).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(40), dp(36), dp(40), dp(36))
            }
            stage.addView(iv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            flatPreview = iv
            stage.addView(tag(tagText()).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.TOP or Gravity.START
                    setMargins(dp(14), dp(14), 0, 0)
                }
            })
        }
    }

    private fun tagText(): String = when (current) {
        LookType.SKIN -> "3D 预览 · 皮肤"
        LookType.CAPE -> "3D 预览 · 披风"
        else -> "贴图预览 · ${current.title}"
    }

    private fun tag(text: String): TextView = TextView(c).apply {
        this.text = text
        textSize = 11.5f
        setTextColor(GclTheme.PRIMARY)
        includeFontPadding = false
        setPadding(dp(10), dp(5), dp(10), dp(5))
        background = GclTheme.rounded(GclTheme.withAlpha(GclTheme.green(), 0x22), dp(11).toFloat())
    }

    /** 当前类别的贴图更新到预览（3D 走 GL 渲染器，2D 走 ImageView） */
    private fun updatePreviewContent() {
        val t = current
        val activeName = GclV16.activeName(c, t)
        val files = GclV16.listLook(c, t)
        val activeFile = files.firstOrNull { it.name == activeName } ?: files.firstOrNull()
        val r = renderer
        if (r != null) {
            val skin = activeBitmap(LookType.SKIN)
            val cape = activeBitmap(LookType.CAPE)
            r.updateTexture(skin, cape, null)
        } else {
            val bmp = activeFile?.let { GclV16.loadBitmap(it) }
            flatPreview?.setImageBitmap(bmp)
            flatPreview?.visibility = if (bmp == null) View.GONE else View.VISIBLE
        }
    }

    private fun activeBitmap(t: LookType): Bitmap? {
        val name = GclV16.activeName(c, t) ?: return null
        val f = File(GclV16.lookDir(c, t), name)
        if (!f.isFile) return null
        val b = GclV16.loadBitmap(f) ?: return null
        return if (b.width == t.w && b.height == t.h) b else Bitmap.createScaledBitmap(b, t.w, t.h, false)
    }

    // ======================== 类别 / 按钮 ========================

    private fun rebuildChips() {
        chipRow.removeAllViews()
        for (t in LookType.values()) {
            val sel = t == current
            val tv = TextView(c).apply {
                text = t.title
                textSize = 14f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) GclTheme.ON_PRIMARY else GclTheme.label(c))
                includeFontPadding = false
                background = GclTheme.rounded(if (sel) GclTheme.PRIMARY else GclTheme.cardHi(c), dp(18).toFloat())
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    current = t
                    rebuildChips()
                    refresh()
                }
            }
            chipRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            })
        }
    }

    private fun primaryBtn(label: String, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.rounded(Color.WHITE, dp(19).toFloat())
            setPadding(dp(18), dp(9), dp(18), dp(9))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }

    private fun glassBtn(label: String, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = label; textSize = 13.5f
            setTextColor(GclTheme.label(c)); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.roundedStroke(GclTheme.cardHi(c), GclTheme.stroke(c), dp(1), dp(18).toFloat())
            setPadding(dp(14), dp(9), dp(14), dp(9))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }

    private fun openPaint() {
        val i = Intent(c, GclPaintActivity::class.java).putExtra("type", current.key)
        activity.startActivity(i)
    }

    private fun openSkinStation() {
        runCatching {
            c.startActivity(Intent(c, WebActivity::class.java).putExtra("url", "https://littleskin.cn/"))
        }.onFailure { Toast.makeText(c, "无法打开皮肤站网页", Toast.LENGTH_SHORT).show() }
    }

    // 期 F 云手机实测修（U23）：从「3D 绘制」页保存返回后列表不刷新（要切类别才出现新贴图）——回到窗口可见时重读列表
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (!::listCol.isInitialized) return
        if (visibility == View.VISIBLE && isAttachedToWindow) {
            viewer?.onResume()
            refresh()
        } else {
            viewer?.onPause()
        }
    }

    override fun onDetachedFromWindow() {
        viewer?.onPause()
        super.onDetachedFromWindow()
    }

    private fun refresh() {
        if (!::listCol.isInitialized) return
        val t = current
        hint.text = when (t) {
            LookType.SKIN -> "皮肤：64×64，在 3D 模型上直接画（经典/纤细模型、六动作切换），保存即设为当前，账号外观库使用。"
            LookType.CAPE -> "披风：64×32，在 3D 模型披风上直接画，保存即设为当前。"
            LookType.TOTEM -> "图腾：16×16，立体贴图板上绘制；生成资源包后写入物品不死图腾贴图，放到 .minecraft/resourcepacks/。"
            LookType.ELYTRA -> "鞘翅：64×32，立体贴图板上绘制；生成资源包后写入鞘翅实体贴图。"
            LookType.SHULKER -> "潜影盒：64×64，立体贴图板上绘制；生成资源包后写入潜影盒贴图（默认替换紫色潜影盒）。"
        }
        actScroll.visibility = if (t == LookType.SKIN || t == LookType.CAPE) View.VISIBLE else View.GONE
        ensurePreview()
        updatePreviewContent()

        listCol.removeAllViews()
        val files = GclV16.listLook(c, t)
        val active = GclV16.activeName(c, t)
        if (files.isEmpty()) {
            listCol.addView(GclKit.text(c, "还没有贴图。点「3D 绘制」自己画一张，或点「导入图片」。尺寸：${t.w}×${t.h}", 14f, GclTheme.secondary(c), maxLines = 3))
            return
        }
        for (f in files) listCol.addView(buildRow(t, f, f.name == active))
    }

    private fun buildRow(t: LookType, f: File, selected: Boolean): View {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(10), dp(10))
            background = GclTheme.groupedBg(c, 18f)
            isClickable = true
            setOnClickListener {
                GclV16.setActive(c, t, f.name)
                refresh()
                Toast.makeText(c, "已设为当前${t.title}：${f.name}", Toast.LENGTH_SHORT).show()
            }
        }
        val preview = ImageView(c).apply {
            setBackground(GclTheme.roundedStroke(GclTheme.cardHi(c), GclTheme.stroke(c), dp(1), dp(10).toFloat()))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(GclV16.loadBitmap(f))
        }
        row.addView(preview, LinearLayout.LayoutParams(dp(52), dp(52)))
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        col.addView(GclKit.text(c, f.name.removeSuffix(".png"), 15f, GclTheme.label(c), 500))
        col.addView(GclKit.text(c, (if (selected) "当前使用 · " else "") + GclUi.formatBytes(f.length()), 12f,
            if (selected) GclTheme.PRIMARY else GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(col)
        val del = GclKit.text(c, "删除", 13f, GclTheme.red()).apply {
            setPadding(dp(12), dp(8), dp(6), dp(8))
            setOnClickListener {
                val wasActive = GclV16.activeName(c, t) == f.name
                f.delete()
                if (wasActive) GclV16.setActive(c, t, null)
                refresh()
            }
        }
        row.addView(del)
        val wrap = LinearLayout(c).apply { setPadding(0, 0, 0, dp(8)) }
        wrap.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return wrap
    }

    private fun buildPack() {
        val profile = Profiles.getSelectedProfile()
        val gameDir = profile?.repository?.baseDirectory
        if (gameDir == null) {
            Toast.makeText(c, "未找到游戏目录，请先选一个本地版本。", Toast.LENGTH_SHORT).show()
            return
        }
        val (file, packed) = GclV16.buildLookPack(c, gameDir)
        if (packed.isEmpty()) {
            Toast.makeText(c, "尚未给图腾/鞘翅/潜影盒设定当前贴图，没有可打包内容。", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(c, "已生成资源包（${packed.joinToString("、")}）：${file.absolutePath}", Toast.LENGTH_LONG).show()
    }
}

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
    private lateinit var listCol: LinearLayout
    private lateinit var stage: FrameLayout
    private lateinit var typeSeg: GclSegmentedView
    private lateinit var actSeg: GclSegmentedView
    private var current: LookType = LookType.SKIN

    private var renderer: SkinRenderer? = null
    private var viewer: SkinViewer? = null
    private var previewType: LookType? = null
    private var flatPreview: ImageView? = null

    private val ACTIONS = arrayOf("站立", "走路", "奔跑", "潜行", "坐下", "挥手")
    private var actionName = "站立"

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val wrap = frameWithHeader("外观与贴图", "我的", col)

        // ---------- 3D 预览卡（去贴纸角标与操作提示，只留右上角「正视」复位） ----------
        stage = FrameLayout(c).apply {
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(0xFF141416.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(292)).apply {
                setMargins(dp(16), dp(10), dp(16), 0)
            }
        }
        col.addView(stage)

        // ---------- 类别分段（统一 GclSegmentedView） ----------
        val types = LookType.values()
        typeSeg = GclSegmentedView(c).apply {
            setLabels(types.map { it.title })
            listener = object : GclSegmentedView.Listener {
                override fun onSegmentSelected(index: Int) {
                    if (index < 0 || index >= types.size) return
                    current = types[index]
                    refresh()
                }
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply {
                setMargins(dp(16), dp(12), dp(16), 0)
            }
        }
        col.addView(typeSeg)

        // ---------- 动作分段（皮肤/披风显示，统一 GclSegmentedView） ----------
        actSeg = GclSegmentedView(c).apply {
            setLabels(ACTIONS.toList())
            listener = object : GclSegmentedView.Listener {
                override fun onSegmentSelected(index: Int) {
                    if (index < 0 || index >= ACTIONS.size) return
                    actionName = ACTIONS[index]
                    renderer?.playAnimation(animOf(actionName))
                }
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply {
                setMargins(dp(16), dp(8), dp(16), 0)
            }
        }
        col.addView(actSeg)

        // ---------- 操作按钮：三等宽胶囊（一个白主按钮 + 两个实色次按钮，不横滑） ----------
        val actions = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(primaryBtn("3D 绘制") { openPaint() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        actions.addView(glassBtn("导入图片") { activity.pickLookImage(current.key) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        actions.addView(glassBtn("生成资源包") { buildPack() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        val btnRowWrap = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        btnRowWrap.addView(actions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        val btnOuter = FrameLayout(c).apply {
            setPadding(dp(16), dp(12), dp(16), 0)
            addView(btnRowWrap, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        }
        col.addView(btnOuter)

        listCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(120))
        }
        col.addView(listCol)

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
            // 右上角正视复位
            stage.addView(TextView(c).apply {
                text = "正视"
                textSize = 12.5f
                setTextColor(GclTheme.label(c))
                includeFontPadding = false
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GclTheme.rounded(GclTheme.cardHi(c), dp(14).toFloat())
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
        }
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


    private fun primaryBtn(label: String, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = GclText.t(c, label); textSize = 14.5f; typeface = GclTheme.typeface(600)
            setTextColor(Color.BLACK); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.rounded(Color.WHITE, dp(22).toFloat())
            setOnClickListener { onClick() }
        }

    private fun glassBtn(label: String, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = GclText.t(c, label); textSize = 14.5f; typeface = GclTheme.typeface(500)
            setTextColor(GclTheme.label(c)); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.rounded(GclTheme.cardHi(c), dp(22).toFloat())
            setOnClickListener { onClick() }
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
        if (::typeSeg.isInitialized) typeSeg.setSelectedIndex(t.ordinal, false)
        if (::actSeg.isInitialized) {
            actSeg.visibility = if (t == LookType.SKIN || t == LookType.CAPE) View.VISIBLE else View.GONE
            actSeg.setSelectedIndex(ACTIONS.indexOf(actionName).coerceAtLeast(0), false)
        }
        ensurePreview()
        updatePreviewContent()

        listCol.removeAllViews()
        val files = GclV16.listLook(c, t)
        val active = GclV16.activeName(c, t)
        if (files.isEmpty()) {
            val empty = GclKit.text(c, "", 14f, GclTheme.secondary(c), maxLines = 2).apply {
                gravity = Gravity.CENTER
                text = GclText.t(c, "暂无贴图（${t.w}×${t.h}）")
                setPadding(dp(16), dp(24), dp(16), dp(24))
                background = GclTheme.rounded(GclTheme.grouped(c), dp(16).toFloat())
            }
            listCol.addView(empty)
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
        col.addView(GclKit.text(c, GclUi.formatBytes(f.length()), 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(col)
        if (selected) {
            row.addView(GclKit.icon(c, R.drawable.ic_gcl_check, 18, GclTheme.label(c)))
        }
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

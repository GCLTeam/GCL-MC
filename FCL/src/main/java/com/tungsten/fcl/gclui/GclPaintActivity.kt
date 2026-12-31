package com.tungsten.fcl.gclui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.mio.skin.CrouchAnimation
import com.mio.skin.SitAnimation
import com.mio.skin.IdleAnimation
import com.mio.skin.RunningAnimation
import com.mio.skin.SkinRenderer
import com.mio.skin.SkinViewer
import com.mio.skin.WalkingAnimation
import com.mio.skin.WaveAnimation
import com.tungsten.fcl.gclui.GclV16.LookType
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * GCL 1.8「3D 绘画」（期 F 全方位重构版）：
 * - 皮肤 / 披风：3D 模型上直接涂（单指涂画、双指拖动旋转），贴图实时回写；
 *   拾取改为渲染线程离屏帧缓冲直读（同帧同矩阵，不再依赖旧拾取快照，修期 E 缺陷 D4）；
 * - 图腾 / 鞘翅 / 潜影盒：可旋转的立体贴图板（单指涂画、双指旋转、正视复位）；
 * - 统一 v17 深色 + 薄荷绿风格：工具/粗细/色板/经典纤细/动作全部有选中态（修 D5/D6）；
 * - 默认空白模板（纯灰 + 网格提示，不带图）；贴图与模板没有任何差异时禁止保存（保存必须有像素）。
 */
class GclPaintActivity : Activity() {
    private lateinit var type: LookType
    private lateinit var bmp: Bitmap
    private lateinit var template: IntArray
    private lateinit var root: FrameLayout
    private var renderer: SkinRenderer? = null
    private var viewer: SkinViewer? = null
    private var slab: SlabPaintView? = null

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int): Int = (v * density + 0.5f).toInt()
    private fun dpf(v: Number): Float = v.toFloat() * density

    private var color: Int = 0xFFFFFFFF.toInt()
    private var eraser = false
    private var picker = false
    private var brush = 2
    private var slim = false
    private var capePreview: Bitmap? = null
    private var strokeActive = false
    private var lastTex = -1
    private var animName = "站立"

    private var hasLoadedActive = false

    private val undo = ArrayDeque<IntArray>()
    private val redo = ArrayDeque<IntArray>()

    // 需要刷新选中态的控件集合
    private val toolChips = HashMap<Int, TextView>()   // 0 画笔 / 1 橡皮 / 2 吸管
    private val paletteViews = ArrayList<View>()       // 16 色
    private var colorPreview: View? = null
    private var sizeSeek: SeekBar? = null
    private var sizeLabel: TextView? = null
    private var slimChips: List<TextView> = emptyList()
    private var animChip: TextView? = null
    private var statusLine: TextView? = null

    private val anims = arrayOf("站立", "走路", "奔跑", "潜行", "坐下", "挥手")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = LookType.of(intent.getStringExtra("type"))
        GclTheme.applySystemBars(window, this)
        animName = getSharedPreferences("gcl_paint", MODE_PRIVATE).getString("anim", "站立") ?: "站立"
        if (animName !in anims) animName = "站立"

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)

        bmp = openBitmap(type)
        template = snapshot()
        if (type != LookType.CAPE) capePreview = loadActive(LookType.CAPE)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        col.addView(buildTopBar(), LinearLayout.LayoutParams(-1, -2))

        // 画布区
        val stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        col.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        if (type == LookType.SKIN || type == LookType.CAPE) {
            val r = SkinRenderer(this).apply {
                overlayEnabled = false
                playAnimation(animByName(animName))
                // 像素网格：皮肤 64×64、披风 64×32，按贴图像素在模型表面画格线
                gridEnabled = true
                gridW = bmp.width.toFloat()
                gridH = bmp.height.toFloat()
            }
            val v = SkinViewer(this)
            v.setRenderer(r, density)
            v.paintMode = true
            v.onPaintTouch = { nx, ny, action -> onModelTouch(nx, ny, action) }
            stage.addView(v, FrameLayout.LayoutParams(-1, -1))
            renderer = r
            viewer = v
            if (type == LookType.CAPE) r.paintUpdate(null, bmp, slim) else r.paintUpdate(bmp, capePreview, slim)
            stage.addView(GridOverlayView(this), FrameLayout.LayoutParams(-1, -1))
        } else {
            val s = SlabPaintView(this, bmp)
            s.onStrokeStart = { pushUndo(); lastTex = -1 }
            s.onPaint = { tx, ty -> applyAt(tx, ty) }
            stage.addView(s, FrameLayout.LayoutParams(-1, -1))
            slab = s
        }

        col.addView(buildBottomPanel(), LinearLayout.LayoutParams(-1, -2))
        refreshTools()
    }

    override fun onResume() {
        super.onResume()
        viewer?.onResume()
    }

    override fun onPause() {
        viewer?.onPause()
        super.onPause()
    }

    // ======================== 顶栏 ========================

    private fun buildTopBar(): View {
        val sbTop = runCatching {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
        }.getOrDefault(dp(24))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), sbTop + dp(10), dp(8), dp(6))
        }
        bar.addView(iconBtn("‹", 30f) { finish() })
        bar.addView(TextView(this).apply {
            text = "${type.title} · 3D 绘画"
            setTextColor(Color.WHITE); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(2) }
        })
        bar.addView(iconBtn("撤销") { doUndo() })
        bar.addView(iconBtn("重做") { doRedo() })
        bar.addView(TextView(this).apply {
            text = "保存"
            textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = dpf(17); setColor(Color.WHITE) }
            setPadding(dp(20), dp(9), dp(20), dp(9))
            setOnClickListener { save() }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4) }
        })
        return bar
    }

    private fun iconBtn(text: String, size: Float = 14f, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = size
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { onClick() }
        }

    // ======================== 底部面板 ========================

    private fun buildBottomPanel(): View {
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(0xFF111113.toInt())
                setCornerRadii(floatArrayOf(dpf(22), dpf(22), dpf(22), dpf(22), 0f, 0f, 0f, 0f))
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        // 第一行：分段工具条（画笔 / 橡皮 / 吸管）＋ 当前色大圆点
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { cornerRadius = dpf(19); setColor(0xFF1C1C1E.toInt()) }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        seg.addView(toolChip("画笔", 0) { eraser = false; picker = false; refreshTools() })
        seg.addView(toolChip("橡皮", 1) { eraser = true; picker = false; refreshTools() })
        seg.addView(toolChip("吸管", 2) { picker = true; eraser = false; refreshTools() })
        tools.addView(seg, LinearLayout.LayoutParams(0, -2, 1f))
        colorPreview = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(color); setStroke(dp(2), 0x55FFFFFF)
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginStart = dp(10) }
        }
        tools.addView(colorPreview)
        bottom.addView(tools)

        // 第二行：粗细滑杆（1–8，iOS 画笔粗细条）＋ 笔尖预览
        val sizeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), 0)
        }
        sizeRow.addView(TextView(this).apply {
            text = "粗细"; setTextColor(0xFF8E8E93.toInt()); textSize = 13f; includeFontPadding = false
        })
        val seek = SeekBar(this).apply {
            max = 7
            progress = brush - 1
            splitTrack = false
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(8), 0, dp(8), 0) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    brush = value.coerceIn(0, 7) + 1
                    refreshTools()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        sizeSeek = seek
        sizeRow.addView(seek)
        sizeLabel = TextView(this).apply {
            text = "${brush}×"; setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false; gravity = Gravity.CENTER
            minimumWidth = dp(30)
        }
        sizeRow.addView(sizeLabel)
        bottom.addView(sizeRow)

        // 第三行：16 色色板（横向滚动，36dp 大圆点，选中白色描边放大）
        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, dp(10), 0, 0)
        }
        val pal = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in PALETTE) {
            val v = View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
                setOnClickListener {
                    color = c
                    picker = false; eraser = false
                    refreshTools()
                }
            }
            paletteViews.add(v)
            pal.addView(v)
        }
        hs.addView(pal)
        bottom.addView(hs)

        // 第四行：经典 / 纤细（皮肤）＋ 六动作循环 ＋ 正视复位
        val opts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        if (type == LookType.SKIN) {
            val c0 = optionChip("经典") { slim = false; refreshTools(); applySlim() }
            val c1 = optionChip("纤细") { slim = true; refreshTools(); applySlim() }
            slimChips = listOf(c0, c1)
            opts.addView(c0); opts.addView(c1)
        }
        if (type == LookType.SKIN || type == LookType.CAPE) {
            animChip = optionChip("动作：$animName") { cycleAnimation() }
            opts.addView(animChip)
        }
        opts.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        // 「正视」未参与选中态循环，必须显式给白字，否则沿用主题默认深字在黑底上几乎看不见
        opts.addView(optionChip("正视") {
            renderer?.resetRotation()
            slab?.resetView()
        }.apply { setTextColor(Color.WHITE) })
        bottom.addView(opts)

        statusLine = TextView(this).apply {
            setTextColor(0xFF8E8E93.toInt()); textSize = 12f
            setPadding(dp(4), dp(8), dp(4), 0)
        }
        bottom.addView(statusLine)
        return bottom
    }

    private fun toolChip(label: String, id: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13.5f
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(-2, -2)
            toolChips[id] = this
        }

    private fun optionChip(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13.5f
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
        }

    private fun refreshTools() {
        // 工具选中态：选中 = 薄荷绿底 + 深字；未选中 = 透明底 + 白字（底色由分段条提供）
        for ((id, tv) in toolChips) {
            val selected = when (id) {
                0 -> !eraser && !picker
                1 -> eraser
                else -> picker
            }
            styleChip(tv, selected)
        }
        sizeSeek?.let { if (it.progress != brush - 1) it.progress = brush - 1 }
        sizeLabel?.text = "${brush}×"
        for (i in paletteViews.indices) {
            val v = paletteViews[i]
            val selected = color == PALETTE[i]
            (v.background as? GradientDrawable)?.setStroke(dp(2), if (selected) Color.WHITE else 0x00000000)
            v.scaleX = if (selected) 1.16f else 1f
            v.scaleY = if (selected) 1.16f else 1f
        }
        (colorPreview?.background as? GradientDrawable)?.setColor(if (picker) 0xFF555555.toInt() else color)
        slimChips.getOrNull(0)?.let { styleChip(it, !slim) }
        slimChips.getOrNull(1)?.let { styleChip(it, slim) }
        animChip?.let { tv -> tv.text = "动作：$animName"; styleChip(tv, false) }
        statusLine?.text = buildString {
            append("单指涂画 · 双指拖动旋转")
            append("  |  ")
            append(when { picker -> "吸管（点贴图取色）"; eraser -> "橡皮 粗细$brush"; else -> "画笔 粗细$brush" })
        }
    }

    private fun styleChip(tv: TextView, selected: Boolean) {
        if (selected) {
            tv.background = GclTheme.rounded(GclTheme.PRIMARY, dpf(15))
            tv.setTextColor(GclTheme.ON_PRIMARY)
            tv.setTypeface(Typeface.DEFAULT_BOLD)
        } else {
            tv.background = GclTheme.rounded(0x00000000, dpf(15))
            tv.setTextColor(Color.WHITE)
            tv.setTypeface(Typeface.DEFAULT)
        }
    }

    // ======================== 动作 / 模型 ========================

    private fun animByName(name: String) = when (name) {
        "走路" -> WalkingAnimation()
        "奔跑" -> RunningAnimation()
        "潜行" -> CrouchAnimation(showProgress = true, runOnce = true)
        "坐下" -> SitAnimation()
        "挥手" -> WaveAnimation()
        else -> IdleAnimation()
    }

    private fun cycleAnimation() {
        val idx = anims.indexOf(animName).let { if (it < 0) 0 else it }
        animName = anims[(idx + 1) % anims.size]
        getSharedPreferences("gcl_paint", MODE_PRIVATE).edit().putString("anim", animName).apply()
        renderer?.playAnimation(animByName(animName))
        refreshTools()
    }

    /** 经典 / 纤细切换后立刻重建渲染（修 D6：旧实现只改字段不刷新） */
    private fun applySlim() {
        val r = renderer ?: return
        if (type == LookType.CAPE) r.paintUpdate(null, bmp, slim) else r.paintUpdate(bmp, capePreview, slim)
    }

    // ======================== 皮肤 / 披风：模型上涂 ========================

    /** 期 F 云手机实测修（U24）：拾取是异步 GL 回调，轻点抬手时回调才回来，旧逻辑以 strokeActive 拦截导致轻点永不落笔、保存被判「无改动」；改按手势代号过滤过期回调 */
    private var strokeGen = 0

    private fun onModelTouch(nx: Float, ny: Float, action: Int) {
        val r = renderer ?: return
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                pushUndo()
                strokeGen++
                strokeActive = true
                lastTex = -1
                requestPick(r, nx, ny, strokeGen)
            }
            MotionEvent.ACTION_MOVE -> if (strokeActive) requestPick(r, nx, ny, strokeGen)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> strokeActive = false
        }
    }

    private fun requestPick(r: SkinRenderer, nx: Float, ny: Float, gen: Int) {
        r.requestPick(nx, ny) { target, x, y ->
            if (gen != strokeGen) return@requestPick
            if (target < 0) return@requestPick
            if (type == LookType.CAPE) {
                if (target != 1) return@requestPick
            } else {
                if (target != 0) return@requestPick
            }
            if (lastTex >= 0) dabLine(lastTex, x, y) else applyAt(x, y)
            lastTex = y * 64 + x
        }
    }

    /** 两次拾取之间按 Bresenham 补点，拖动不断线 */
    private fun dabLine(fromCode: Int, x1: Int, y1: Int) {
        var x0 = fromCode % 64
        var y0 = fromCode / 64
        var dx = abs(x1 - x0); var sx = if (x0 < x1) 1 else -1
        var dy = -abs(y1 - y0); var sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        var guard = 0
        while (guard++ < 128) {
            applyAt(x0, y0)
            if (x0 == x1 && y0 == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x0 += sx }
            if (e2 <= dx) { err += dx; y0 += sy }
        }
    }

    // ======================== 涂色核心 ========================

    /** 在贴图像素 (x,y) 落一笔：吸管取色 / 画笔上色 / 橡皮擦透；所有模式都按当前粗细 */
    private fun applyAt(x: Int, y: Int) {
        if (x !in 0 until bmp.width || y !in 0 until bmp.height) return
        if (picker) {
            val px = bmp.getPixel(x, y)
            if (Color.alpha(px) != 0) {
                color = px or 0xFF000000.toInt()
                picker = false
                refreshTools()
                Toast.makeText(this, "已取色", Toast.LENGTH_SHORT).show()
                pushPreview()
            }
            return
        }
        val c = if (eraser) Color.TRANSPARENT else (color or 0xFF000000.toInt())
        val r = (brush - 1) / 2
        for (dy in -r..r) for (dx in -r..r) {
            val xx = x + dx; val yy = y + dy
            if (xx in 0 until bmp.width && yy in 0 until bmp.height) bmp.setPixel(xx, yy, c)
        }
        pushPreview()
    }

    private var lastPreviewPush = 0L

    private fun pushPreview(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPreviewPush < 16) return
        lastPreviewPush = now
        renderer?.let { r ->
            if (type == LookType.CAPE) r.paintUpdate(null, bmp, slim) else r.paintUpdate(bmp, capePreview, slim)
        }
        slab?.invalidate()
    }

    // ======================== 撤销 / 重做 / 保存 ========================

    private fun snapshot(): IntArray {
        val arr = IntArray(bmp.width * bmp.height)
        bmp.getPixels(arr, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return arr
    }

    private fun pushUndo() {
        undo.addLast(snapshot())
        if (undo.size > 40) undo.removeFirst()
        redo.clear()
    }

    private fun restore(arr: IntArray) {
        bmp.setPixels(arr, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        pushPreview(force = true)
    }

    private fun doUndo() {
        if (undo.isEmpty()) { toast("没有可撤销的步骤"); return }
        redo.addLast(snapshot())
        restore(undo.removeLast())
        refreshTools()
    }

    private fun doRedo() {
        if (redo.isEmpty()) { toast("没有可重做的步骤"); return }
        undo.addLast(snapshot())
        restore(redo.removeLast())
        refreshTools()
    }

    /** 与进入时的模板相比是否有任何像素被改过（保存必须有像素） */
    private fun changedPixels(): Int {
        val cur = snapshot()
        var n = 0
        for (i in cur.indices) if (cur[i] != template[i]) n++
        return n
    }

    private fun save() {
        if (changedPixels() == 0) {
            toast("还没有改动画面，不能保存")
            return
        }
        val name = "${type.key}_${System.currentTimeMillis() % 10000000}.png"
        val f = runCatching { GclV16.saveLookBitmap(this, type, name, bmp) }.getOrNull()
        if (f == null) {
            toast("保存失败：无法写入贴图库")
            return
        }
        GclV16.setActive(this, type, f.name)
        toast("已保存并设为当前：${f.name}（${type.w}×${type.h}）")
        setResult(RESULT_OK)
        finish()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ======================== 画布载入 / 空白模板 ========================

    private fun loadActive(t: LookType): Bitmap? {
        val name = GclV16.activeName(this, t) ?: return null
        val f = File(GclV16.lookDir(this, t), name)
        if (!f.isFile) return null
        return GclV16.loadBitmap(f)?.let { normalize(it, t.w, t.h) }
    }

    private fun normalize(src: Bitmap, w: Int, h: Int): Bitmap {
        return if (src.width == w && src.height == h) src.copy(Bitmap.Config.ARGB_8888, true)
        else Bitmap.createScaledBitmap(src, w, h, false).copy(Bitmap.Config.ARGB_8888, true)
    }

    /**
     * 打开画布：有当前贴图就接着画；没有就生成空白模板（纯灰打底，不带图，网格由视图叠画）。
     * 皮肤：整张铺浅灰，避免空透模型看不见；披风/鞘翅/潜影盒：在对应盒式 UV 区铺浅灰底。
     */
    private fun openBitmap(t: LookType): Bitmap {
        loadActive(t)?.let { hasLoadedActive = true; return it }
        val b = Bitmap.createBitmap(t.w, t.h, Bitmap.Config.ARGB_8888)
        when (t) {
            // 皮肤空白模板只铺第一层（底图）的 UV 区域，第二层（帽子/外套）UV 保持透明：
            // 若整张涂满不透明底灰，外观页的体素第二层会把底图整个罩住，画在底层的颜色看不见。
            LookType.SKIN -> fillSkinBaseTemplate(b, 0xFFD8D8D8.toInt())
            LookType.TOTEM -> b.eraseColor(0xFFD8D8D8.toInt())
            LookType.CAPE -> Canvas(b).also { c -> c.drawRect(0f, 0f, 22f, 17f, Paint().apply { color = 0xFFB0B0B0.toInt() }) }
            LookType.ELYTRA -> Canvas(b).also { c -> c.drawRect(0f, 0f, 24f, 22f, Paint().apply { color = 0xFFB0B0B0.toInt() }) }
            LookType.SHULKER -> Canvas(b).also { c -> c.drawRect(0f, 0f, 64f, 32f, Paint().apply { color = 0xFFB080C0.toInt() }) }
        }
        return b
    }

    /** 在 64×64 皮肤图上按 MC 盒式 UV 铺第一层六部件底色（右臂按经典 4 宽铺，纤细 3 宽也覆盖） */
    private fun fillSkinBaseTemplate(b: Bitmap, color: Int) {
        val p = Paint().apply { this.color = color; style = Paint.Style.FILL }
        val c = Canvas(b)
        // [u, v, w, h, d]
        val parts = arrayOf(
            intArrayOf(0, 0, 8, 8, 8),     // 头
            intArrayOf(16, 16, 8, 12, 4),  // 躯干
            intArrayOf(40, 16, 4, 12, 4),  // 右臂（经典）
            intArrayOf(32, 48, 4, 12, 4),  // 左臂
            intArrayOf(0, 16, 4, 12, 4),   // 右腿
            intArrayOf(16, 48, 4, 12, 4)   // 左腿
        )
        for (q in parts) {
            val u = q[0].toFloat(); val v = q[1].toFloat()
            val w = q[2].toFloat(); val h = q[3].toFloat(); val d = q[4].toFloat()
            // 四周侧面带
            c.drawRect(u, v + d, u + 2 * w + 2 * d, v + d + h, p)
            // 顶面 / 底面
            c.drawRect(u + d, v, u + d + w, v + d, p)
            c.drawRect(u + w + d, v, u + w + d + w, v + d, p)
        }
    }

    companion object {
        val PALETTE = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFF1C1C1E.toInt(), 0xFF8B8B8B.toInt(), 0xFF6B3FA0.toInt(),
            0xFF2E8B57.toInt(), 0xFFD4AF37.toInt(), 0xFFB22222.toInt(), 0xFF3A7BD5.toInt(),
            0xFFE67E22.toInt(), 0xFF40C4FF.toInt(), 0xFFB0E57C.toInt(), 0xFFFF7EB3.toInt(),
            0xFF3DDC97.toInt(), 0xFF8B5A2B.toInt(), 0xFFF2D0B0.toInt(), 0xFF4048C8.toInt()
        )
    }
}

/** 网格提示：在画布上叠一层细网格（不拦截触摸），呼应「默认空白 + 网格」 */
class GridOverlayView(context: Context) : View(context) {
    private val paint = Paint().apply { color = 0x14FFFFFF; strokeWidth = 1f }
    private val step = 26f * context.resources.displayMetrics.density
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (step <= 1f) return
        var x = 0f
        while (x < width) { canvas.drawLine(x, 0f, x, height.toFloat(), paint); x += step }
        var y = 0f
        while (y < height) { canvas.drawLine(0f, y, width.toFloat(), y, paint); y += step }
    }
}

/**
 * 立体贴图板（Canvas 伪 3D，期 F 重写）：整张贴图贴在带厚度的板上，双指拖动可旋转翻面。
 * 单指涂画：把触点在屏幕上的坐标经透视仿射反变换回贴图像素；棋盘格显示透明区。
 */
class SlabPaintView(context: Context, private val bmp: Bitmap) : View(context) {
    var onStrokeStart: () -> Unit = {}
    var onPaint: (Int, Int) -> Unit = { _, _ -> }
    private var yaw = -18f
    private var pitch = 8f
    private var downX = 0f; private var downY = 0f
    private var lastYaw = -18f; private var lastPitch = 8f
    private var drawing = false
    private var rotating = false
    private var prevMidX = 0f; private var prevMidY = 0f
    private var cursorX = -1; private var cursorY = -1
    private var cursorFace: Face? = null

    private class Face(val src: FloatArray, val dst: FloatArray, val depth: Float, val poly: Path)

    private var faces: List<Face> = emptyList()
    private val texPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x55FFFFFF }
    private val gridPaint = Paint().apply { color = 0x33000000; strokeWidth = 1f }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xFF3DDC97.toInt() }
    private val checkerA = Paint().apply { color = 0xFF151517.toInt() }
    private val checkerB = Paint().apply { color = 0xFF1D1D21.toInt() }

    fun resetView() {
        yaw = -18f; pitch = 8f
        invalidate()
    }

    private fun project(x: Float, y: Float, z: Float, cx: Float, cy: Float, s: Float): FloatArray {
        val ry = Math.toRadians(yaw.toDouble()); val rx = Math.toRadians(pitch.toDouble())
        val x1 = (x * cos(ry) + z * sin(ry)).toFloat()
        val z1 = (-x * sin(ry) + z * cos(ry)).toFloat()
        val y2 = (y * cos(rx) - z1 * sin(rx)).toFloat()
        val z2 = (y * sin(rx) + z1 * cos(rx)).toFloat()
        val f = 6f / (6f - z2)
        return floatArrayOf(cx + x1 * s * f, cy - y2 * s * f, z2)
    }

    private fun buildFaces(w: Float, h: Float): List<Face> {
        val texW = bmp.width; val texH = bmp.height
        val modelW = texW / 16f; val modelH = texH / 16f; val d = 0.09f
        val s = min(w / (modelW * 1.75f), h / (modelH * 1.75f))
        val cx = w / 2f; val cy = h / 2f
        val hw = modelW / 2f; val hh = modelH / 2f
        val back = arrayOf(floatArrayOf(hw, hh, -d), floatArrayOf(-hw, hh, -d), floatArrayOf(-hw, -hh, -d))
        val front = arrayOf(floatArrayOf(-hw, hh, d), floatArrayOf(hw, hh, d), floatArrayOf(hw, -hh, d))
        val out = ArrayList<Pair<Float, Face>>()
        for ((pts, isFront) in listOf(Pair(back, false), Pair(front, true))) {
            val p0 = project(pts[0][0], pts[0][1], pts[0][2], cx, cy, s)
            val p1 = project(pts[1][0], pts[1][1], pts[1][2], cx, cy, s)
            val p2 = project(pts[2][0], pts[2][1], pts[2][2], cx, cy, s)
            val p3x = p0[0] + p2[0] - p1[0]; val p3y = p0[1] + p2[1] - p1[1]
            val src = if (isFront) floatArrayOf(0f, 0f, texW.toFloat(), 0f, texW.toFloat(), texH.toFloat())
            else floatArrayOf(texW.toFloat(), 0f, 0f, 0f, 0f, texH.toFloat())
            val poly = Path().apply {
                moveTo(p0[0], p0[1]); lineTo(p1[0], p1[1]); lineTo(p2[0], p2[1]); lineTo(p3x, p3y); close()
            }
            val dst = floatArrayOf(p0[0], p0[1], p1[0], p1[1], p2[0], p2[1])
            out.add(Pair((p0[2] + p1[2] + p2[2]) / 3f, Face(src, dst, (p0[2] + p1[2] + p2[2]) / 3f, poly)))
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        // 深色棋盘格背景
        val cs = 22f * resources.displayMetrics.density
        var yy = 0f; var r = 0
        while (yy < h) {
            var xx = 0f; var col = r
            while (xx < w) {
                canvas.drawRect(xx, yy, min(xx + cs, w), min(yy + cs, h), if ((col and 1) == 0) checkerA else checkerB)
                xx += cs; col++
            }
            yy += cs; r++
        }
        faces = buildFaces(w, h)
        for (f in faces) {
            val m = Matrix()
            if (!m.setPolyToPoly(f.src, 0, f.dst, 0, 3)) continue
            canvas.drawBitmap(bmp, m, texPaint)
            canvas.drawPath(f.poly, border)
            // 贴图空间网格：每 8 个贴图像素一条线（贴图坐标经 m 投到屏幕）
            val step = 8
            var gx = 0
            while (gx <= bmp.width) {
                val pts = floatArrayOf(gx.toFloat(), 0f, gx.toFloat(), bmp.height.toFloat())
                m.mapPoints(pts)
                canvas.drawLine(pts[0], pts[1], pts[2], pts[3], gridPaint)
                gx += step
            }
            var gy = 0
            while (gy <= bmp.height) {
                val pts = floatArrayOf(0f, gy.toFloat(), bmp.width.toFloat(), gy.toFloat())
                m.mapPoints(pts)
                canvas.drawLine(pts[0], pts[1], pts[2], pts[3], gridPaint)
                gy += step
            }
        }
        // 当前笔尖所在贴图像素的高亮框（落在最近一次命中的那一面上）
        val curFace = cursorFace
        if (curFace != null && cursorX in 0 until bmp.width && cursorY in 0 until bmp.height) {
            val m = Matrix()
            if (m.setPolyToPoly(curFace.src, 0, curFace.dst, 0, 3)) {
                val p = floatArrayOf(cursorX.toFloat(), cursorY.toFloat(), cursorX + 1f, cursorY.toFloat(),
                    cursorX + 1f, cursorY + 1f, cursorX.toFloat(), cursorY + 1f)
                m.mapPoints(p)
                val path = Path().apply {
                    moveTo(p[0], p[1]); lineTo(p[2], p[3]); lineTo(p[4], p[5]); lineTo(p[6], p[7]); close()
                }
                canvas.drawPath(path, cursorPaint)
            }
        }
    }

    /** 屏幕坐标 → 命中面 + 贴图像素；未命中返回 null */
    private fun toTexel(x: Float, y: Float): Pair<Face, IntArray>? {
        for (f in faces.asReversed()) {
            val m = Matrix()
            if (!m.setPolyToPoly(f.src, 0, f.dst, 0, 3)) continue
            val inv = Matrix()
            if (!m.invert(inv)) continue
            val p = floatArrayOf(x, y)
            inv.mapPoints(p)
            if (p[0] >= -0.5f && p[0] <= bmp.width + 0.5f && p[1] >= -0.5f && p[1] <= bmp.height + 0.5f) {
                val tx = p[0].toInt().coerceIn(0, bmp.width - 1)
                val ty = p[1].toInt().coerceIn(0, bmp.height - 1)
                return Pair(f, intArrayOf(tx, ty))
            }
        }
        return null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                lastYaw = yaw; lastPitch = pitch
                prevMidX = event.x; prevMidY = event.y
                drawing = false; rotating = false
                val hit = toTexel(event.x, event.y)
                if (hit != null) {
                    drawing = true
                    onStrokeStart()
                    cursorFace = hit.first
                    cursorX = hit.second[0]; cursorY = hit.second[1]
                    onPaint(cursorX, cursorY)
                    invalidate()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // 第二指落下：切换为旋转手势（只转不画）
                drawing = false
                rotating = true
                prevMidX = midX(event); prevMidY = midY(event)
                lastYaw = yaw; lastPitch = pitch
            }
            MotionEvent.ACTION_MOVE -> {
                if (rotating && event.pointerCount >= 2) {
                    val mx = midX(event); val my = midY(event)
                    yaw = lastYaw + (mx - prevMidX) * 0.45f
                    pitch = (lastPitch + (my - prevMidY) * 0.45f).coerceIn(-80f, 80f)
                    invalidate()
                } else if (drawing) {
                    toTexel(event.x, event.y)?.let { hit ->
                        cursorFace = hit.first
                        cursorX = hit.second[0]; cursorY = hit.second[1]
                        onPaint(cursorX, cursorY)
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                rotating = false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drawing = false; rotating = false
            }
        }
        return true
    }

    private fun midX(e: MotionEvent): Float = (e.getX(0) + e.getX(1)) / 2f
    private fun midY(e: MotionEvent): Float = (e.getY(0) + e.getY(1)) / 2f
}
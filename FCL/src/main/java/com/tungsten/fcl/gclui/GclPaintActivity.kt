package com.tungsten.fcl.gclui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.mio.skin.FlyingAnimation
import com.mio.skin.IdleAnimation
import com.mio.skin.RunningAnimation
import com.mio.skin.SkinRenderer
import com.mio.skin.SkinViewer
import com.mio.skin.WalkingAnimation
import com.mio.skin.WaveAnimation
import com.tungsten.fcl.gclui.GclV16.LookType
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * GCL 1.8「3D 贴图绘画」：
 * - 皮肤 / 披风：在自带 3D 玩家模型上直接点涂（经典/纤细、披风、动作切换），贴图实时回写；
 * - 图腾 / 鞘翅 / 潜影盒：真实尺寸画布，画在可旋转的立体贴图板上；
 * 支持画笔/橡皮/吸管、笔刷粗细、撤销/重做，保存后写入本地贴图库并设为当前。
 */
class GclPaintActivity : Activity() {
    private lateinit var type: LookType
    private lateinit var bmp: Bitmap
    private lateinit var root: FrameLayout
    private var renderer: SkinRenderer? = null
    private var viewer: SkinViewer? = null
    private var slab: SlabPaintView? = null

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int): Int = (v * density + 0.5f).toInt()

    private var color: Int = 0xFFFFFFFF.toInt()
    private var eraser = false
    private var picker = false
    private var brush = 1
    private var rotateMode = false
    private var slim = false
    private var capePreview: Bitmap? = null
    private var strokeActive = false

    private val undo = ArrayDeque<IntArray>()
    private val redo = ArrayDeque<IntArray>()

    private var modeBtn: TextView? = null
    private var animLabel: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = LookType.of(intent.getStringExtra("type"))
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        bmp = openBitmap(type)
        if (type == LookType.CAPE) capePreview = null else capePreview = loadActive(LookType.CAPE)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        // 顶栏
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(6))
        }
        top.addView(barBtn("返回") { finish() })
        top.addView(TextView(this).apply {
            text = "3D 绘画 · ${type.title}"
            setTextColor(Color.WHITE); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) }
        })
        modeBtn = barBtn("旋转") { setRotateMode(!rotateMode) }
        top.addView(modeBtn)
        top.addView(barBtn("撤销") { doUndo() })
        top.addView(barBtn("重做") { doRedo() })
        top.addView(barBtn("保存", GclTheme.PRIMARY) { save() })
        col.addView(top, LinearLayout.LayoutParams(-1, -2))

        // 画布区
        val stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        col.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        if (type == LookType.SKIN || type == LookType.CAPE) {
            val r = SkinRenderer(this).apply {
                overlayEnabled = false
                playAnimation(IdleAnimation())
            }
            val v = SkinViewer(this)
            v.setRenderer(r, density)
            v.paintMode = true
            v.onPaintTouch = { nx, ny, action -> onModelTouch(nx, ny, action) }
            stage.addView(v, FrameLayout.LayoutParams(-1, -1))
            renderer = r
            viewer = v
            slim = false
            if (type == LookType.CAPE) {
                r.paintUpdate(null, bmp, slim)
            } else {
                r.paintUpdate(bmp, capePreview, slim)
            }
        } else {
            val s = SlabPaintView(this, bmp, { pushUndo() }) { tx, ty, erase, pick -> slabPaint(tx, ty, erase, pick) }
            stage.addView(s, FrameLayout.LayoutParams(-1, -1))
            slab = s
        }

        // 底部工具区
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF111113.toInt())
            setPadding(dp(8), dp(8), dp(8), dp(14))
        }
        col.addView(bottom, LinearLayout.LayoutParams(-1, -2))

        // 工具行
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tools.addView(toolChip("画笔") { picker = false; eraser = false; refreshTools() })
        tools.addView(toolChip("橡皮") { picker = false; eraser = true; refreshTools() })
        tools.addView(toolChip("吸管") { picker = true; eraser = false; refreshTools() })
        tools.addView(space(dp(8)))
        tools.addView(toolChip("粗细 1") { brush = 1; refreshTools() })
        tools.addView(toolChip("2") { brush = 2; refreshTools() })
        tools.addView(toolChip("4") { brush = 4; refreshTools() })
        bottom.addView(tools)

        // 颜色行
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val pal = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        for (c in PALETTE) {
            pal.addView(View(this).apply {
                setBackgroundColor(c)
                setOnClickListener { color = c; picker = false; eraser = false; refreshTools() }
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(6) }
            })
        }
        hs.addView(pal)
        bottom.addView(hs)

        if (type == LookType.SKIN || type == LookType.CAPE) {
            val opts = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            opts.addView(toolChip("经典") { slim = false; refreshTools() })
            opts.addView(toolChip("纤细") { slim = true; refreshTools() })
            opts.addView(space(dp(8)))
            animLabel = TextView(this).apply {
                setTextColor(Color.WHITE); textSize = 13f
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener { cycleAnimation() }
            }
            opts.addView(animLabel)
            bottom.addView(opts)
        }
        if (type == LookType.CAPE || type == LookType.SKIN) {
            bottom.addView(TextView(this).apply {
                text = if (type == LookType.CAPE) "单指在披风上涂色；点右上角「旋转」后可拖动模型换角度。贴图 64×32。"
                else "单指在模型上涂色；点右上角「旋转」后可拖动模型换角度。贴图 64×64，支持经典/纤细模型。"
                setTextColor(0xFFA0A0A8.toInt()); textSize = 12f
                setPadding(dp(4), dp(8), dp(4), 0)
            })
        } else {
            bottom.addView(TextView(this).apply {
                text = "${type.title}：${type.w}×${type.h}，单指在立体贴图板上涂色；「旋转」后可翻面，背面同样可画。"
                setTextColor(0xFFA0A0A8.toInt()); textSize = 12f
                setPadding(dp(4), dp(8), dp(4), 0)
            })
        }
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

    private fun space(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(w, 1) }

    private fun barBtn(text: String, colorInt: Int = Color.WHITE, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(colorInt)
            textSize = 14f
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
        }

    private fun toolChip(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setBackgroundColor(0xFF2C2C2E.toInt())
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
    }

    private fun refreshTools() {
        modeBtn?.text = if (rotateMode) "绘制" else "旋转"
        viewer?.paintMode = !rotateMode
        slab?.rotateMode = rotateMode
        slab?.erase = eraser
        slab?.pick = picker
        animLabel?.let { tv ->
            val sp = getSharedPreferences("gcl_paint", MODE_PRIVATE)
            tv.text = "模型预览：${sp.getString("anim", "站立")} · 点击切换"
        }
    }

    private fun setRotateMode(on: Boolean) {
        if (rotateMode == on) return
        rotateMode = on
        // 退出旋转模式时把模型转回正面，方便继续画
        refreshTools()
    }

    private fun cycleAnimation() {
        val sp = getSharedPreferences("gcl_paint", MODE_PRIVATE)
        val cur = sp.getString("anim", "站立") ?: "站立"
        val next = when (cur) {
            "站立" -> "走路"; "走路" -> "奔跑"; "奔跑" -> "挥手"; "挥手" -> "飞翔"; else -> "站立"
        }
        sp.edit().putString("anim", next).apply()
        renderer?.playAnimation(
            when (next) {
                "走路" -> WalkingAnimation()
                "奔跑" -> RunningAnimation()
                "挥手" -> WaveAnimation()
                "飞翔" -> FlyingAnimation()
                else -> IdleAnimation()
            }
        )
        refreshTools()
    }

    // ---------------- 皮肤/披风：3D 模型上直接涂 ----------------

    private var lastPreviewPush = 0L

    private fun onModelTouch(nx: Float, ny: Float, action: Int) {
        val r = renderer ?: return
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                pushUndo()
                strokeActive = true
                paintFromPick(r, nx, ny)
            }
            MotionEvent.ACTION_MOVE -> if (strokeActive) paintFromPick(r, nx, ny)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                strokeActive = false
                pushPreview(r, force = true)
            }
        }
    }

    private fun paintFromPick(r: SkinRenderer, nx: Float, ny: Float) {
        val hit = r.pick(nx, ny) ?: return
        if (type == LookType.CAPE) {
            if (hit.target != 1) return
        } else {
            if (hit.target != 0) return
        }
        if (picker) {
            val px = bmp.getPixel(hit.x.coerceIn(0, bmp.width - 1), hit.y.coerceIn(0, bmp.height - 1))
            if (Color.alpha(px) != 0) {
                color = px
                picker = false
                refreshTools()
                Toast.makeText(this, "已取色", Toast.LENGTH_SHORT).show()
            }
            return
        }
        dab(hit.x, hit.y)
        pushPreview(r, force = false)
    }

    private fun pushPreview(r: SkinRenderer, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPreviewPush < 16) return
        lastPreviewPush = now
        if (type == LookType.CAPE) r.paintUpdate(null, bmp, slim) else r.paintUpdate(bmp, capePreview, slim)
    }

    private fun dab(x: Int, y: Int) {
        val c = if (eraser) Color.TRANSPARENT else (color or 0xFF000000.toInt())
        val r = (brush - 1) / 2
        for (dy in -r..r) for (dx in -r..r) {
            val xx = x + dx; val yy = y + dy
            if (xx in 0 until bmp.width && yy in 0 until bmp.height) bmp.setPixel(xx, yy, c)
        }
        if (eraser || picker) {
            // 橡皮擦出的透明像素在模型上不可见：保持原样即可（透明即镂空）
        }
    }

    // ---------------- 图腾/鞘翅/潜影盒：立体贴图板 ----------------

    private fun slabPaint(tx: Int, ty: Int, erase: Boolean, pick: Boolean) {
        if (tx !in 0 until bmp.width || ty !in 0 until bmp.height) return
        if (pick) {
            val px = bmp.getPixel(tx, ty)
            if (Color.alpha(px) != 0) {
                color = px
                picker = false
                refreshTools()
                Toast.makeText(this, "已取色", Toast.LENGTH_SHORT).show()
            }
            return
        }
        val c = if (erase) Color.TRANSPARENT else (color or 0xFF000000.toInt())
        val r = (brush - 1) / 2
        for (dy in -r..r) for (dx in -r..r) {
            val xx = tx + dx; val yy = ty + dy
            if (xx in 0 until bmp.width && yy in 0 until bmp.height) bmp.setPixel(xx, yy, c)
        }
        slab?.invalidate()
    }

    // ---------------- 撤销 / 重做 / 保存 ----------------

    private fun snapshot(): IntArray {
        val arr = IntArray(bmp.width * bmp.height)
        bmp.getPixels(arr, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return arr
    }

    private fun pushUndo() {
        undo.addLast(snapshot())
        if (undo.size > 30) undo.removeFirst()
        redo.clear()
    }

    private fun restore(arr: IntArray) {
        bmp.setPixels(arr, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        renderer?.let { pushPreview(it, force = true) }
        slab?.invalidate()
    }

    private fun doUndo() {
        if (undo.isEmpty()) { Toast.makeText(this, "没有可撤销的步骤", Toast.LENGTH_SHORT).show(); return }
        redo.addLast(snapshot())
        restore(undo.removeLast())
    }

    private fun doRedo() {
        if (redo.isEmpty()) { Toast.makeText(this, "没有可重做的步骤", Toast.LENGTH_SHORT).show(); return }
        undo.addLast(snapshot())
        restore(redo.removeLast())
    }

    private fun save() {
        val name = "${type.key}_${System.currentTimeMillis() % 10000000}.png"
        val f = runCatching { GclV16.saveLookBitmap(this, type, name, bmp) }.getOrNull()
        if (f == null) {
            Toast.makeText(this, "保存失败：无法写入贴图库", Toast.LENGTH_SHORT).show()
            return
        }
        GclV16.setActive(this, type, f.name)
        Toast.makeText(this, "已保存并设为当前：${f.name}（${type.w}×${type.h}）", Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK)
        finish()
    }

    // ---------------- 画布载入 / 空白模板 ----------------

    private fun loadActive(t: LookType): Bitmap? {
        val name = GclV16.activeName(this, t) ?: return null
        val f = File(GclV16.lookDir(this, t), name)
        if (!f.isFile) return null
        return GclV16.loadBitmap(f)?.let { normalize(it, t.w, t.h) }
    }

    private fun normalize(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = if (src.width == w && src.height == h) src.copy(Bitmap.Config.ARGB_8888, true)
        else Bitmap.createScaledBitmap(src, w, h, false).copy(Bitmap.Config.ARGB_8888, true)
        return out
    }

    private fun openBitmap(t: LookType): Bitmap {
        loadActive(t)?.let { return it }
        // 无已有贴图：生成可绘的空白模板（尺寸为真实尺寸）
        val b = Bitmap.createBitmap(t.w, t.h, Bitmap.Config.ARGB_8888)
        when (t) {
            LookType.SKIN -> {
                // 默认皮肤模板（经典 Steve 布局），避免空透模型不可见
                val def = runCatching {
                    @Suppress("DEPRECATION")
                    val res = resources.getIdentifier("steve", "drawable", packageName)
                    if (res != 0) Bitmap.createScaledBitmap(
                        android.graphics.BitmapFactory.decodeResource(resources, res), 64, 64, false
                    ) else null
                }.getOrNull()
                if (def != null) {
                    b.recycle()
                    return def.copy(Bitmap.Config.ARGB_8888, true)
                }
                // 兜底：整体铺浅灰，保证模型可见可画
                b.eraseColor(0xFFD8D8D8.toInt())
            }
            LookType.CAPE -> {
                // 披风盒式 UV：宽 10 高 16 深 1 → 占 x0..22, y0..17
                val c = Canvas(b); val p = Paint().apply { color = 0xFFB0B0B0.toInt() }
                c.drawRect(0f, 0f, 22f, 17f, p)
            }
            LookType.ELYTRA -> {
                // 鞘翅盒式 UV：宽 10 高 20 深 2 → 占 x0..24, y0..22
                val c = Canvas(b); val p = Paint().apply { color = 0xFFB0B0B0.toInt() }
                c.drawRect(0f, 0f, 24f, 22f, p)
            }
            LookType.SHULKER -> {
                // 潜影盒盒式 UV：16×16×16 顶左起 → 占 x0..64, y0..32
                val c = Canvas(b); val p = Paint().apply { color = 0xFFB080C0.toInt() }
                c.drawRect(0f, 0f, 64f, 32f, p)
            }
            LookType.TOTEM -> b.eraseColor(0xFFD8D8D8.toInt())
        }
        if (t == LookType.SKIN && b.width == 64 && b.height == 64 && b.getPixel(32, 0) == 0 && b.getPixel(8, 8) == 0) {
            b.eraseColor(0xFFD8D8D8.toInt())
        }
        return b
    }

    companion object {
        private val PALETTE = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFF1C1C1E.toInt(), 0xFF8B8B8B.toInt(), 0xFF6B3FA0.toInt(),
            0xFF2E8B57.toInt(), 0xFFD4AF37.toInt(), 0xFFB22222.toInt(), 0xFF3A7BD5.toInt(),
            0xFFE67E22.toInt(), 0xFF40C4FF.toInt(), 0xFFB0E57C.toInt(), 0xFFFF7EB3.toInt(),
            0xFF3DDC97.toInt(), 0xFF8B5A2B.toInt(), 0xFFF2D0B0.toInt(), 0xFF4048C8.toInt()
        )
    }
}

/**
 * 立体贴图板（Canvas 伪 3D）：把整张纹理贴在带厚度的板上，可旋转翻面，正面/背面点涂。
 * 用于图腾（16×16）、鞘翅（64×32）、潜影盒（64×64）这类 2D 贴图。
 */
class SlabPaintView(
    context: Context,
    private val bmp: Bitmap,
    private val onStrokeStart: () -> Unit,
    private val onPaint: (tx: Int, ty: Int, erase: Boolean, pick: Boolean) -> Unit
) : View(context) {
    var rotateMode = false
    var erase = false
    var pick = false
    private var yaw = -18f
    private var pitch = 8f
    private var downX = 0f; private var downY = 0f
    private var lastYaw = 0f; private var lastPitch = 0f
    private var dragging = false

    private class Face(
        val src: Array<FloatArray>,   // 3 个源点（左上/右上/左下）
        val dst: Array<FloatArray>,   // 投影后的 3 个目标点
        val depth: Float,
        val poly: Path
    )

    private var faces: List<Face> = emptyList()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x66FFFFFF }

    private fun project(x: Float, y: Float, z: Float, cx: Float, cy: Float, s: Float): FloatArray {
        val ry = Math.toRadians(yaw.toDouble()); val rx = Math.toRadians(pitch.toDouble())
        // 绕 Y 轴
        val x1 = (x * cos(ry) + z * sin(ry)).toFloat()
        val z1 = (-x * sin(ry) + z * cos(ry)).toFloat()
        // 绕 X 轴
        val y2 = (y * cos(rx) - z1 * sin(rx)).toFloat()
        val z2 = (y * sin(rx) + z1 * cos(rx)).toFloat()
        val f = 6f / (6f - z2)
        return floatArrayOf(cx + x1 * s * f, cy - y2 * s * f, z2)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val texW = bmp.width; val texH = bmp.height
        val modelW = texW / 16f; val modelH = texH / 16f; val d = 0.09f
        val s = min(w / (modelW * 1.9f), h / (modelH * 1.9f))
        val cx = w / 2f; val cy = h / 2f
        val hw = modelW / 2f; val hh = modelH / 2f

        // 背面（法线 -Z）与正面（法线 +Z）
        val back = arrayOf(
            floatArrayOf(hw, hh, -d), floatArrayOf(-hw, hh, -d), floatArrayOf(-hw, -hh, -d)
        )
        val front = arrayOf(
            floatArrayOf(-hw, hh, d), floatArrayOf(hw, hh, d), floatArrayOf(hw, -hh, d)
        )
        val list = ArrayList<Pair<Float, Face>>()
        for ((pts, isFront) in listOf(Pair(back, false), Pair(front, true))) {
            val p0 = project(pts[0][0], pts[0][1], pts[0][2], cx, cy, s)
            val p1 = project(pts[1][0], pts[1][1], pts[1][2], cx, cy, s)
            val p2 = project(pts[2][0], pts[2][1], pts[2][2], cx, cy, s)
            val src = if (isFront) arrayOf(
                floatArrayOf(0f, 0f), floatArrayOf(texW.toFloat(), 0f), floatArrayOf(texW.toFloat(), texH.toFloat())
            ) else arrayOf(
                floatArrayOf(texW.toFloat(), 0f), floatArrayOf(0f, 0f), floatArrayOf(0f, texH.toFloat())
            )
            val poly = Path().apply {
                moveTo(p0[0], p0[1]); lineTo(p1[0], p1[1]); lineTo(p2[0], p2[1])
                // 第四点由平行四边形补齐（3D 平面中心投影近似，足够命中与绘制）
                val p3x = p0[0] + p2[0] - p1[0]; val p3y = p0[1] + p2[1] - p1[1]
                lineTo(p3x, p3y); close()
            }
            val depth = ((p0[2] + p1[2] + p2[2]) / 3f)
            list.add(Pair(depth, Face(src, arrayOf(p0, p1, p2), depth, poly)))
        }
        // 先画远的
        faces = list.sortedBy { it.first }.map { it.second }
        for (f in faces) {
            val m = Matrix()
            val srcPts = floatArrayOf(f.src[0][0], f.src[0][1], f.src[1][0], f.src[1][1], f.src[2][0], f.src[2][1])
            val dstPts = floatArrayOf(f.dst[0][0], f.dst[0][1], f.dst[1][0], f.dst[1][1], f.dst[2][0], f.dst[2][1])
            m.setPolyToPoly(srcPts, 0, dstPts, 0, 3)
            canvas.drawBitmap(bmp, m, paint)
            canvas.drawPath(f.poly, border)
        }
    }

    private fun toTexel(x: Float, y: Float): Pair<Face, FloatArray>? {
        // 命中点：测试两个面的四边形（第四点按平行四边形补齐）
        var hit: Face? = null
        var hitUv: FloatArray? = null
        for (f in faces.asReversed()) {
            val srcPts = floatArrayOf(f.src[0][0], f.src[0][1], f.src[1][0], f.src[1][1], f.src[2][0], f.src[2][1])
            val dstPts = floatArrayOf(f.dst[0][0], f.dst[0][1], f.dst[1][0], f.dst[1][1], f.dst[2][0], f.dst[2][1])
            val m = Matrix()
            if (!m.setPolyToPoly(srcPts, 0, dstPts, 0, 3)) continue
            val inv = Matrix()
            if (!m.invert(inv)) continue
            val p = floatArrayOf(x, y)
            inv.mapPoints(p)
            if (p[0] >= -1f && p[0] <= bmp.width + 1f && p[1] >= -1f && p[1] <= bmp.height + 1f) {
                hit = f; hitUv = p; break
            }
        }
        val f = hit ?: return null
        return Pair(f, hitUv!!)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                lastYaw = yaw; lastPitch = pitch
                dragging = false
                if (!rotateMode) {
                    if (toTexel(event.x, event.y) != null) {
                        onStrokeStart()
                        toTexel(event.x, event.y)?.let { (_, uv) ->
                            onPaint(uv[0].toInt(), uv[1].toInt(), erase, pick)
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (rotateMode) {
                    if (!dragging && (Math.abs(event.x - downX) > 4 || Math.abs(event.y - downY) > 4)) dragging = true
                    if (dragging) {
                        yaw = lastYaw + (event.x - downX) * 0.5f
                        pitch = (lastPitch + (event.y - downY) * 0.5f).coerceIn(-80f, 80f)
                        invalidate()
                    }
                } else {
                    toTexel(event.x, event.y)?.let { (_, uv) ->
                        onPaint(uv[0].toInt(), uv[1].toInt(), erase, pick)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {}
        }
        return true
    }
}
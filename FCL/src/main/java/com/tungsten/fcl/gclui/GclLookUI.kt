package com.tungsten.fcl.gclui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.gclui.GclV16.LookType
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import java.io.File

/**
 * GCL 1.6.0「外观与贴图」页：皮肤 / 图腾 / 披风 / 鞘翅 / 潜影盒五类自定义贴图。
 * 本地贴图库 + 像素画板绘制 + 导入图片 + 生成资源包；皮肤/披风为账号外观库，图腾/鞘翅/潜影盒走资源包。
 */
class GclLookUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var chipRow: LinearLayout
    private lateinit var listCol: LinearLayout
    private lateinit var hint: TextView
    private var current: LookType = LookType.SKIN

    private val c: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity
    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    interface ImportReceiver {
        fun onLookImport(typeKey: String, fileName: String, bytes: ByteArray)
    }

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        val scroll = ScrollView(c).apply {
            isFillViewport = true; clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 顶部返回 + 标题
        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), 0)
        }
        top.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            scaleX = -1f
            GclTheme.tintIcon(this, GclTheme.secondary(c))
            setOnClickListener { main?.backToPreviousTab() }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        })
        top.addView(GclUi.text(c, "外观与贴图", 32f, GclTheme.label(c), true))
        col.addView(top)
        col.addView(GclUi.text(c, "自定义皮肤、图腾、披风、鞘翅与潜影盒贴图：可自绘或导入，按类别切换生效。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            maxLines = 3
        })

        // 类别 chips
        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false; clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(2))
        }
        chipRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(chipRow)
        col.addView(hs)

        // 操作按钮行
        val actions = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), 0)
        }
        actions.addView(actionBtn("新建并绘制", GclTheme.blue(c)) { openEditor() })
        actions.addView(actionBtn("导入图片", GclTheme.green()) { main?.pickLookImage(current.key) })
        actions.addView(actionBtn("生成资源包", GclTheme.orange()) { buildPack() })
        actions.addView(actionBtn("上传皮肤站", GclTheme.purple()) { openSkinStation() })
        col.addView(actions)

        hint = GclUi.text(c, "", 12f, GclTheme.tertiary(c)).apply {
            setPadding(dp(20), dp(10), dp(20), 0); maxLines = 4
        }
        col.addView(hint)

        listCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(120))
        }
        col.addView(listCol)

        rebuildChips()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::listCol.isInitialized) refresh()
    }

    private fun rebuildChips() {
        chipRow.removeAllViews()
        for (t in LookType.values()) {
            val sel = t == current
            val tv = TextView(c).apply {
                text = t.title
                textSize = 14f
                typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (sel) Color.WHITE else GclTheme.label(c))
                includeFontPadding = false
                background = GclTheme.rounded(if (sel) GclTheme.blue(c) else GclTheme.cardHi(c), dp(18).toFloat())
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

    private fun actionBtn(label: String, color: Int, onClick: () -> Unit): TextView =
        TextView(c).apply {
            text = label; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(color); includeFontPadding = false; gravity = Gravity.CENTER
            background = GclTheme.roundedStroke(GclTheme.withAlpha(color, 0x22), GclTheme.withAlpha(color, 0x66), dp(1), dp(16).toFloat())
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }

    private fun openSkinStation() {
        if (current != LookType.SKIN) { Toast.makeText(c, "先切到「皮肤」再上传", Toast.LENGTH_SHORT).show(); return }
        val sp = c.getSharedPreferences("gcl_skin_station", Context.MODE_PRIVATE)
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        fun input(hintText: String, value: String, isPwd: Boolean = false): android.widget.EditText =
            android.widget.EditText(c).apply {
                hint = hintText; setText(value); textSize = 14f
                if (isPwd) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
        val eBase = input("皮肤站地址，如 https://littleskin.cn", sp.getString("base", "https://littleskin.cn") ?: "")
        val eMail = input("账号（邮箱）", sp.getString("email", "") ?: "")
        val ePwd = input("密码", "", true)
        val eName = input("角色名", sp.getString("player", "") ?: "")
        listOf(eBase, eMail, ePwd, eName).forEach { box.addView(it) }
        AlertDialog.Builder(c).setTitle("上传皮肤到皮肤站").setView(box)
            .setPositiveButton("上传") { _, _ ->
                val files = GclV16.listLook(c, LookType.SKIN)
                val active = GclV16.activeName(c, LookType.SKIN)
                val f = files.firstOrNull { it.name == active } ?: files.firstOrNull()
                if (f == null) { Toast.makeText(c, "当前没有皮肤贴图，请先新建或导入", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                sp.edit().putString("base", eBase.text.toString()).putString("email", eMail.text.toString()).putString("player", eName.text.toString()).apply()
                Toast.makeText(c, "正在上传…", Toast.LENGTH_SHORT).show()
                Thread {
                    val msg = GclV16.uploadSkinToStation(eBase.text.toString(), eMail.text.toString(), ePwd.text.toString(), eName.text.toString(), f)
                    (main ?: c as? android.app.Activity)?.runOnUiThread { Toast.makeText(c, msg, Toast.LENGTH_LONG).show() }
                }.start()
            }
            .setNegativeButton("取消", null).show()
    }

    fun refresh() {
        if (!::listCol.isInitialized) return
        val t = current
        hint.text = when (t) {
            LookType.SKIN -> "皮肤：64×64，账号外观库使用（可在账号页/皮肤站使用；不走资源包）。画板为 16×16 像素格，保存时自动放大到 64×64。"
            LookType.CAPE -> "披风：64×32，账号外观库使用（需账号皮肤服务支持；不走资源包）。画板 16×16 像素格，保存自动放大。"
            LookType.TOTEM -> "图腾：16×16，生成资源包后写入物品不死图腾贴图，放到 .minecraft/resourcepacks/。"
            LookType.ELYTRA -> "鞘翅：64×32，生成资源包后写入鞘翅实体内皮贴图。画板 16×16 像素格，保存自动放大。"
            LookType.SHULKER -> "潜影盒：64×64，生成资源包后写入潜影盒贴图（默认替换紫色潜影盒）。"
        }
        listCol.removeAllViews()
        val files = GclV16.listLook(c, t)
        val active = GclV16.activeName(c, t)
        if (files.isEmpty()) {
            listCol.addView(GclUi.text(c, "还没有贴图。点「新建并绘制」自己画一张，或点「导入图片」。" + "${if (t == LookType.TOTEM || t == LookType.SHULKER) "" else ""} 尺寸：${t.w}×${t.h}", 14f, GclTheme.secondary(c)).apply {
                maxLines = 3
            })
            return
        }
        for (f in files) {
            listCol.addView(buildRow(t, f, f.name == active))
        }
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
        col.addView(GclUi.text(c, f.name.removeSuffix(".png"), 15f, GclTheme.label(c), true))
        col.addView(GclUi.text(c, (if (selected) "当前使用 · " else "") + GclUi.formatBytes(f.length()), 12f, if (selected) GclTheme.blue(c) else GclTheme.secondary(c)).apply {
            setPadding(0, dp(3), 0, 0)
        })
        row.addView(col)
        val del = GclUi.text(c, "删除", 13f, GclTheme.red()).apply {
            setPadding(dp(12), dp(8), dp(6), dp(8))
            setOnClickListener {
                val wasActive = GclV16.activeName(c, t) == f.name
                f.delete()
                if (wasActive) GclV16.setActive(c, t, null)
                refresh()
            }
        }
        row.addView(del)
        return row.let { v ->
            val wrap = LinearLayout(c).apply { setPadding(0, 0, 0, dp(8)) }
            wrap.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            wrap
        }
    }

    private fun openEditor() {
        val board = GclPixelBoardView(c)
        val layout = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(4))
        }
        layout.addView(GclUi.text(c, "画一张${current.title}（16×16 像素格，保存后自动缩放到 ${current.w}×${current.h}）", 13f, GclTheme.secondary(c)).apply { maxLines = 2 })
        layout.addView(board, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)).apply {
            topMargin = dp(10); bottomMargin = dp(8)
        })
        val palette = intArrayOf(
            Color.WHITE, 0xFF1C1C1E.toInt(), 0xFF8B8B8B.toInt(), 0xFF6B3FA0.toInt(),
            0xFF2E8B57.toInt(), 0xFFD4AF37.toInt(), 0xFFB22222.toInt(), 0xFF3A7BD5.toInt(),
            0xFFE67E22.toInt(), 0xFF40C4FF.toInt(), 0xFFB0E57C.toInt(), 0xFFFF7EB3.toInt()
        )
        val palRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        for (color in palette) {
            palRow.addView(View(c).apply {
                background = GclTheme.roundedStroke(color, GclTheme.stroke(c), dp(1), dp(8).toFloat())
                setOnClickListener { board.pickColor(color) }
                layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f).apply { marginEnd = dp(4) }
            })
        }
        layout.addView(palRow)

        val dlg = AlertDialog.Builder(c).setView(layout).create()
        val btnRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            setPadding(dp(18), dp(6), dp(18), dp(10))
        }
        btnRow.addView(TextView(c).apply {
            text = "清空"; setTextColor(GclTheme.red()); setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { board.clear() }
        })
        btnRow.addView(TextView(c).apply {
            text = "保存"; setTextColor(GclTheme.blue(c)); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener {
                val name = "canvas_${System.currentTimeMillis() % 1000000}.png"
                val bmp = board.toBitmap()
                val f = GclV16.saveLookBitmap(c, current, name, bmp)
                GclV16.setActive(c, current, f.name)
                dlg.dismiss()
                refresh()
                Toast.makeText(c, "已保存并设为当前：${f.name}", Toast.LENGTH_SHORT).show()
            }
        })
        layout.addView(btnRow)
        dlg.show()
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

/** 16×16 像素画板：拖动上色，导出为 16×16 Bitmap（由 GclV16 缩放到目标尺寸） */
class GclPixelBoardView(context: Context) : View(context) {
    private val n = 16
    private val cells = Array(n) { IntArray(n) }
    private var color: Int = Color.WHITE
    private var drawing = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000; strokeWidth = 1f }

    init {
        for (i in 0 until n) for (j in 0 until n) cells[i][j] = Color.TRANSPARENT
    }

    fun pickColor(c: Int) { color = c }

    fun clear() {
        for (i in 0 until n) for (j in 0 until n) cells[i][j] = Color.TRANSPARENT
        invalidate()
    }

    fun toBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        for (y in 0 until n) for (x in 0 until n) bmp.setPixel(x, y, cells[y][x])
        return bmp
    }

    private fun cellSize(): Float = minOf(width, height).toFloat() / n
    private fun originX(): Float = (width - cellSize() * n) / 2f
    private fun originY(): Float = (height - cellSize() * n) / 2f

    private fun paintAt(x: Float, y: Float) {
        val s = cellSize()
        val cx = ((x - originX()) / s).toInt()
        val cy = ((y - originY()) / s).toInt()
        if (cx in 0 until n && cy in 0 until n) {
            if (cells[cy][cx] != color) {
                cells[cy][cx] = color
                invalidate()
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { drawing = true; paintAt(event.x, event.y); return true }
            MotionEvent.ACTION_MOVE -> if (drawing) { paintAt(event.x, event.y); return true }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { drawing = false; performClick(); return true }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = cellSize()
        val ox = originX()
        val oy = originY()
        // 棋盘底（表示透明）
        for (y in 0 until n) for (x in 0 until n) {
            paint.style = Paint.Style.FILL
            paint.color = if ((x + y) % 2 == 0) 0xFFD8D8D8.toInt() else 0xFFF2F2F2.toInt()
            canvas.drawRect(ox + x * s, oy + y * s, ox + (x + 1) * s, oy + (y + 1) * s, paint)
            if (cells[y][x] != Color.TRANSPARENT) {
                paint.color = cells[y][x]
                canvas.drawRect(ox + x * s, oy + y * s, ox + (x + 1) * s, oy + (y + 1) * s, paint)
            }
        }
        for (i in 0..n) {
            canvas.drawLine(ox + i * s, oy, ox + i * s, oy + n * s, grid)
            canvas.drawLine(ox, oy + i * s, ox + n * s, oy + i * s, grid)
        }
    }
}
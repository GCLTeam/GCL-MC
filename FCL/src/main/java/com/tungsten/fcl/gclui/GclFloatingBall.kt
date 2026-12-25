package com.tungsten.fcl.gclui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.setting.Profiles
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.io.ByteArrayInputStream

/**
 * GCL 1.7.0 悬浮球（不打扰、可拖动、贴右侧边）：
 * 圆球只占一小块区域，点开才显示：存档状态、是否已启动游戏、内存、已走过的区块小地图。
 * 小地图直接解析存档 region 目录下的 .mca 文件：按区块存在与否＋生物群系主色绘制 32×32 区块缩略图。
 */
object GclFloatingBall {
    private var view: View? = null
    private var wm: WindowManager? = null

    fun canShow(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    fun show(ctx: Context) {
        if (view != null) return
        if (!canShow(ctx)) return
        val app = ctx.applicationContext
        val manager = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val ball = buildBall(app)
        val dm = app.resources.displayMetrics
        val x = GclV17.ballX(app).takeIf { it >= 0 } ?: (dm.widthPixels - dp(app, 24) - dp(app, 48))
        val y = GclV17.ballY(app).takeIf { it >= 0 } ?: (dm.heightPixels / 3)
        val lp = WindowManager.LayoutParams(
            dp(app, 48), dp(app, 48),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        runCatching { manager.addView(ball, lp) }.onSuccess {
            view = ball; wm = manager
        }
    }

    fun hide(ctx: Context) {
        val v = view ?: return
        runCatching { wm?.removeView(v) }
        view = null
        wm = null
    }

    fun isShowing(): Boolean = view != null

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun buildBall(ctx: Context): View {
        val ball = TextView(ctx).apply {
            text = "GCL"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xE61C1C1E.toInt())
                setStroke(dp(ctx, 1), 0x44FFFFFF)
            }
            alpha = 0.92f
            isClickable = true
        }
        var startX = 0; var startY = 0; var touchX = 0; var touchY = 0; var moved = false
        ball.setOnTouchListener { v, ev ->
            val lp = v.layoutParams as? WindowManager.LayoutParams
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp?.x ?: 0; startY = lp?.y ?: 0
                    touchX = ev.rawX.toInt(); touchY = ev.rawY.toInt(); moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX.toInt() - touchX; val dy = ev.rawY.toInt() - touchY
                    if (Math.abs(dx) > dp(ctx, 6) || Math.abs(dy) > dp(ctx, 6)) moved = true
                    lp?.let { p ->
                        val dm = ctx.resources.displayMetrics
                        p.x = (startX + dx).coerceIn(0, dm.widthPixels - v.width)
                        p.y = (startY + dy).coerceIn(0, dm.heightPixels - v.height)
                        runCatching { wm?.updateViewLayout(v, p) }
                        GclV17.setBallPos(ctx, p.x, p.y)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    // 松手贴右侧边（或左侧，取更近的一边）
                    if (!moved) openPanel(ctx) else lp?.let { p ->
                        val dm = ctx.resources.displayMetrics
                        val nearRight = p.x > dm.widthPixels / 2
                        p.x = if (nearRight) dm.widthPixels - v.width - dp(ctx, 8) else dp(ctx, 8)
                        runCatching { wm?.updateViewLayout(v, p) }
                        GclV17.setBallPos(ctx, p.x, p.y)
                    }
                    true
                }
                else -> false
            }
        }
        return ball
    }

    private fun openPanel(ctx: Context) {
        val data = GclV17.ballData(ctx)
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 20), dp(ctx, 12), dp(ctx, 20), dp(ctx, 4))
        }
        fun line(s: String) = wrap.addView(TextView(ctx).apply {
            text = s; textSize = 14f; setTextColor(0xFF111111.toInt()); setPadding(0, dp(ctx, 3), 0, dp(ctx, 3))
        })
        line("游戏状态：${if (data.gameRunning) "已启动 / 正在运行" else "未启动"}")
        line("当前版本：${data.version ?: "未选择"}")
        line("最近存档：${data.saveName ?: "暂无存档"}")
        if (data.savePlayed > 0) {
            line("最后游玩：${SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(data.savePlayed))}")
        }
        line("内存占用：${data.memUsedMb} MB / ${data.memTotalMb} MB")
        val bmp = GclRegionMap.render(ctx, 256)
        if (bmp != null) {
            wrap.addView(TextView(ctx).apply {
                text = "已走过的区块小地图（${bmp.width}×${bmp.height} 区块）"; textSize = 13f; setTextColor(0xFF666666.toInt())
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 4))
            })
            wrap.addView(ImageView(ctx).apply {
                setImageBitmap(bmp)
                adjustViewBounds = true
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 220), dp(ctx, 220))
            })
        } else {
            wrap.addView(TextView(ctx).apply {
                text = "还没有可解析的区块数据（进入游戏并探索后会生成）。"; textSize = 13f; setTextColor(0xFF666666.toInt())
                setPadding(0, dp(ctx, 8), 0, 0)
            })
        }
        AlertDialog.Builder(ctx).setTitle("GCL 悬浮球").setView(wrap).setPositiveButton("关闭", null).show()
    }
}

/** 存档 region 目录下的 .mca 文件 解析：区块存在性 + 生物群系主色 */
object GclRegionMap {
    private fun colorOf(name: String): Int = when {
        name.contains("ocean") -> 0xFF2E5AAC.toInt()
        name.contains("river") -> 0xFF3F76E4.toInt()
        name.contains("desert") -> 0xFFE8D08B.toInt()
        name.contains("snow") || name.contains("frozen") || name.contains("ice") -> 0xFFE9F2F7.toInt()
        name.contains("beach") -> 0xFFE6DCA6.toInt()
        name.contains("swamp") -> 0xFF5B6E3C.toInt()
        name.contains("jungle") -> 0xFF2E8B2E.toInt()
        name.contains("taiga") -> 0xFF4E7A5A.toInt()
        name.contains("birch") -> 0xFF7CA86B.toInt()
        name.contains("forest") || name.contains("dark") -> 0xFF3F7B2A.toInt()
        name.contains("plains") || name.contains("meadow") -> 0xFF7BB661.toInt()
        name.contains("savanna") -> 0xFFB7B36A.toInt()
        name.contains("mesa") || name.contains("badlands") -> 0xFFB9774A.toInt()
        name.contains("mushroom") -> 0xFF9B7A9B.toInt()
        name.contains("nether") -> 0xFF8B2E2E.toInt()
        name.contains("end") -> 0xFFE0D8B0.toInt()
        name.contains("mountain") || name.contains("hill") || name.contains("peak") -> 0xFF8A8F8A.toInt()
        else -> 0xFF6E8B5A.toInt()
    }

    private val BIOME_RE = Regex("minecraft:[a-z_]+")

    /** 渲染当前选中实例最近存档的区块小地图；无数据返回 null */
    fun render(ctx: Context, maxSize: Int): Bitmap? {
        val profile = Profiles.getSelectedProfile() ?: return null
        val runDir = runCatching { profile.repository.getRunDirectory(profile.selectedVersion) }.getOrNull() ?: return null
        val saves = File(runDir, "saves").listFiles { f -> f.isDirectory } ?: return null
        val save = saves.maxByOrNull { it.lastModified() } ?: return null
        val regionDir = File(save, "region")
        val files = regionDir.listFiles { f -> f.name.endsWith(".mca") }?.take(4) ?: return null
        if (files.isEmpty()) return null
        // 32×32 区块网格，每个格子 maxSize/32 像素（居中留白）
        val cells = 32
        val cellPx = (maxSize / cells).coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(cells * cellPx, cells * cellPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF1C1C1E.toInt())
        val paint = Paint().apply { isAntiAlias = false }
        for (f in files) {
            val colors = parseRegion(f, cells)
            colors.forEach { (idx, color) ->
                val cx = idx % cells; val cy = idx / cells
                paint.color = color
                canvas.drawRect((cx * cellPx).toFloat(), (cy * cellPx).toFloat(),
                    ((cx + 1) * cellPx).toFloat(), ((cy + 1) * cellPx).toFloat(), paint)
            }
        }
        return bmp
    }

    /** 返回 区块序号 → 颜色；只解析有限数量区块避免卡顿 */
    private fun parseRegion(file: File, cells: Int): Map<Int, Int> {
        val out = HashMap<Int, Int>()
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(4096)
                if (raf.read(header) < 4096) return out
                var parsed = 0
                for (i in 0 until 1024) {
                    if (parsed >= 64) break
                    val off = ((header[i * 4].toInt() and 0xFF) shl 16 or
                        (header[i * 4 + 1].toInt() and 0xFF) shl 8 or
                        (header[i * 4 + 2].toInt() and 0xFF))
                    val sectors = header[i * 4 + 3].toInt() and 0xFF
                    if (off == 0 || sectors == 0) continue
                    parsed++
                    val pos = off.toLong() * 4096L
                    if (pos + 5 > raf.length()) continue
                    raf.seek(pos)
                    val len = raf.readInt()
                    val comp = raf.readUnsignedByte()
                    if (len <= 1 || len > 4 * 1024 * 1024) continue
                    val raw = ByteArray(len - 1)
                    raf.readFully(raw)
                    val nbt = when (comp) {
                        2 -> inflate(raw)
                        1 -> GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
                        3 -> raw
                        else -> null
                    } ?: continue
                    val head = String(nbt, 0, minOf(nbt.size, 1024), Charsets.ISO_8859_1)
                    val biome = BIOME_RE.find(head)?.value ?: ""
                    out[i] = colorOf(biome)
                }
            }
        }
        return out
    }

    private fun inflate(raw: ByteArray): ByteArray? = runCatching {
        val inf = Inflater()
        inf.setInput(raw)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && inf.needsInput()) break
            out.write(buf, 0, n)
        }
        inf.end()
        out.toByteArray()
    }.getOrNull()
}
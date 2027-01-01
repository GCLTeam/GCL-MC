package com.tungsten.fcl.gclui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.control.data.BaseInfoData
import com.tungsten.fcl.control.data.ControlViewGroup
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * GV1.0.1 第六批：键位布局页内真实拖拽编辑器（替代原来只能看的静态示意图）。
 * 直接把当前控制器布局（[ControlViewGroup.viewData]）里的按键与方向键按与游戏内一致的
 * 几何规则（x/y 为可移动范围的千分比，宽高按屏幕宽高千分比或绝对 dp）画在画布上：
 * - 按住按键拖动 = 改位置（写回 baseInfo.xPosition / yPosition）
 * - 拖右下角圆点手柄 = 改大小（写回 percentageWidth / percentageHeight，统一按画面宽高千分比）
 * - 松手时经 [onChanged] 触发保存（调用方负责 controller.saveToDisk()）
 */
class GclKeyEditorView(
    context: Context,
    group: ControlViewGroup,
    private val onChanged: () -> Unit
) : FrameLayout(context) {

    private class Item(
        val base: BaseInfoData,
        val label: String,
        var view: FrameLayout? = null,
        var handle: View? = null,
        var labelSp: Float = 0f
    )

    private val items = ArrayList<Item>()
    private var selected: Item? = null

    private var mode = 0 // 1 = 移动，2 = 改大小
    private var startRawX = 0f
    private var startRawY = 0f
    private var startX = 0f
    private var startY = 0f
    private var startW = 0
    private var startH = 0
    private var moved = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        clipToOutline = true
        background = GclTheme.roundedStroke(Color.BLACK, 0x1AFFFFFF, GclTheme.dp(context, 1), GclTheme.dp(context, 22).toFloat())
        addView(ImageView(context).apply {
            setImageResource(R.drawable.gcl_art_cover)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.5f
            isClickable = false
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        setOnClickListener { select(null) }
        val data = runCatching { group.viewData }.getOrNull()
        data?.buttonList()?.forEach { b ->
            val label = b.text?.takeIf { it.isNotBlank() } ?: "按键"
            items.add(Item(b.baseInfo, label))
        }
        data?.directionList()?.forEach { d ->
            items.add(Item(d.baseInfo, "方向"))
        }
        // GV1.0.21 修：子按键在构造期就建好（和背景图一样是普通子视图），
        // 由 onLayout 按画布真实宽高直接定尺寸、定位置；不再等 onSizeChanged 里动态 addView
        //（layout 过程中 addView 的子视图当次量不到尺寸，画布会整块空白）。
        items.forEach { addItemView(it) }
    }

    fun hasItems(): Boolean = items.isNotEmpty()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        // 画布比例尽量贴近游戏画面比例（横屏用实际屏幕宽高比，竖屏按 16:10 示意），
        // 保证千分比位置与游戏内看到的位置一致
        val dm = resources.displayMetrics
        val ratio = if (dm.widthPixels > 0 && dm.heightPixels > 0 && dm.widthPixels >= dm.heightPixels) {
            dm.heightPixels.toFloat() / dm.widthPixels.toFloat()
        } else {
            10f / 16f
        }
        val h = (w * ratio).roundToInt().coerceAtLeast(GclTheme.dp(context, 180))
        setMeasuredDimension(w, h)
        // GV1.0.21 修：本类重写了 onMeasure 不调 super，背景 ImageView 会量成 0×0 不显示，
        // 这里显式按画布尺寸量它
        val bg = getChildAt(0)
        if (bg is ImageView) {
            bg.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return
        val canvasH = height
        items.forEach { item ->
            val v = item.view ?: return@forEach
            val (kw, kh) = sizePx(item.base, w, canvasH)
            val x = GclKeyGeometry.offsetPx(item.base.xPosition, w, kw)
            val y = GclKeyGeometry.offsetPx(item.base.yPosition, canvasH, kh)
            if (v.left != x || v.top != y || v.width != kw || v.height != kh) {
                // 先按按键新尺寸重量子树（文字、右下角手柄随盒大小排版），否则子视图沿用整块画布时的旧尺寸会被裁掉
                v.measure(
                    MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY)
                )
                v.layout(x, y, x + kw, y + kh)
                fitLabel(item, v, kw)
            }
        }
    }

    /** 按键文字按盒子宽度自动缩字号：单行不换行，最小 6sp，避免“BackSp”被拆行或裁掉。 */
    private fun fitLabel(item: Item, v: FrameLayout, kw: Int) {
        val tv = v.getChildAt(0) as? TextView ?: return
        val avail = kw - GclTheme.dp(context, 12)
        if (avail <= 0) return
        val paint = tv.paint
        paint.textSize = 12f * resources.displayMetrics.scaledDensity
        val full = paint.measureText(item.label)
        val sp = if (full > avail) (12f * avail / full).coerceAtLeast(6f) else 12f
        if (abs(sp - item.labelSp) > 0.05f) {
            item.labelSp = sp
            tv.textSize = sp
        }
    }

    private fun sizePx(b: BaseInfoData, w: Int, h: Int): Pair<Int, Int> {
        if (b.sizeType == BaseInfoData.SizeType.ABSOLUTE) {
            return GclTheme.dp(context, b.absoluteWidth) to GclTheme.dp(context, b.absoluteHeight)
        }
        val pw = b.percentageWidth
        val ph = b.percentageHeight
        val width = if (pw.reference == BaseInfoData.PercentageSize.Reference.SCREEN_WIDTH) {
            w * (pw.size / 1000f)
        } else {
            h * (pw.size / 1000f)
        }
        val height = if (ph.reference == BaseInfoData.PercentageSize.Reference.SCREEN_WIDTH) {
            w * (ph.size / 1000f)
        } else {
            h * (ph.size / 1000f)
        }
        return width.roundToInt().coerceAtLeast(GclTheme.dp(context, 20)) to height.roundToInt().coerceAtLeast(GclTheme.dp(context, 20))
    }

    private fun applyItem(item: Item) {
        val v = item.view ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val (kw, kh) = sizePx(item.base, w, h)
        val x = GclKeyGeometry.offsetPx(item.base.xPosition, w, kw)
        val y = GclKeyGeometry.offsetPx(item.base.yPosition, h, kh)
        val lp = v.layoutParams as LayoutParams
        lp.width = kw
        lp.height = kh
        lp.leftMargin = x
        lp.topMargin = y
        v.layoutParams = lp
    }

    private fun addItemView(item: Item) {
        val box = FrameLayout(context)
        val label = TextView(context).apply {
            text = item.label
            textSize = 12f
            typeface = GclTheme.typeface(700)
            setTextColor(0xF0FFFFFF.toInt())
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(GclTheme.dp(context, 2), 0, GclTheme.dp(context, 8), GclTheme.dp(context, 6))
        }
        box.addView(label, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // 右下角改大小手柄（触控区 22dp，始终可见方便发现；选中时高亮）
        val handle = View(context).apply {
            background = GclTheme.rounded(0xFFFFFFFF.toInt(), GclTheme.dp(context, 8).toFloat())
            isClickable = true
        }
        // GV1.0.21 修：手柄由 22dp 收到 16dp，少挡小按键的文字
        box.addView(handle, LayoutParams(GclTheme.dp(context, 16), GclTheme.dp(context, 16), Gravity.END or Gravity.BOTTOM).apply {
            rightMargin = GclTheme.dp(context, -4)
            bottomMargin = GclTheme.dp(context, -4)
        })
        box.setOnTouchListener { _, ev -> onItemTouch(item, ev, false) }
        handle.setOnTouchListener { _, ev -> onItemTouch(item, ev, true) }
        item.view = box
        item.handle = handle
        addView(box)
        paintSelection()
    }

    private fun paintSelection() {
        val ctx = context
        items.forEach { item ->
            val sel = item === selected
            item.view?.background = if (sel) {
                GclTheme.roundedStroke(0x33FFFFFF, 0xFFFFFFFF.toInt(), GclTheme.dp(ctx, 2), GclTheme.dp(ctx, 14).toFloat())
            } else {
                GclTheme.roundedStroke(0x4D000000, 0x80FFFFFF.toInt(), GclTheme.dp(ctx, 1), GclTheme.dp(ctx, 12).toFloat())
            }
            item.handle?.alpha = if (sel) 1f else 0.75f
        }
    }

    private fun select(item: Item?) {
        if (selected === item) return
        selected = item
        paintSelection()
    }

    private fun onItemTouch(item: Item, ev: MotionEvent, resize: Boolean): Boolean {
        val v = item.view ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                select(item)
                mode = if (resize) 2 else 1
                startRawX = ev.rawX
                startRawY = ev.rawY
                val lp = v.layoutParams as LayoutParams
                startX = lp.leftMargin.toFloat()
                startY = lp.topMargin.toFloat()
                startW = lp.width
                startH = lp.height
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - startRawX
                val dy = ev.rawY - startRawY
                if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) moved = true
                if (!moved) return true
                val w = width
                val h = height
                if (w <= 0 || h <= 0) return true
                if (mode == 1) {
                    val maxX = max(0, w - startW).toFloat()
                    val maxY = max(0, h - startH).toFloat()
                    val nx = (startX + dx).coerceIn(0f, maxX)
                    val ny = (startY + dy).coerceIn(0f, maxY)
                    item.base.xPosition = GclKeyGeometry.posPermilleFromOffset(nx, w, startW)
                    item.base.yPosition = GclKeyGeometry.posPermilleFromOffset(ny, h, startH)
                } else {
                    val minS = GclTheme.dp(context, 24).toFloat()
                    val maxW = max(minS, w - startX)
                    val maxH = max(minS, h - startY)
                    val nw = (startW + dx).coerceIn(minS, maxW)
                    val nh = (startH + dy).coerceIn(minS, maxH)
                    // 改写为百分比尺寸（宽按屏幕宽千分比、高按屏幕高千分比），与游戏内几何算法一致
                    item.base.sizeType = BaseInfoData.SizeType.PERCENTAGE
                    item.base.percentageWidth.reference = BaseInfoData.PercentageSize.Reference.SCREEN_WIDTH
                    item.base.percentageWidth.size = GclKeyGeometry.sizePermilleFromPx(nw, w)
                    item.base.percentageHeight.reference = BaseInfoData.PercentageSize.Reference.SCREEN_HEIGHT
                    item.base.percentageHeight.size = GclKeyGeometry.sizePermilleFromPx(nh, h)
                }
                applyItem(item)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (moved) {
                    moved = false
                    onChanged()
                }
                return true
            }
        }
        return false
    }
}

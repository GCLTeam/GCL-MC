package com.tungsten.fcl.gclui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.WebActivity
import com.tungsten.fcl.gclui.GclV16.LookType
import com.tungsten.fcl.setting.Profiles
import java.io.File

/**
 * 「外观与贴图」推入页（v17）：皮肤 / 披风 / 图腾 / 鞘翅 / 潜影盒五类本地贴图库。
 * 与原 GclLookUI（旧 ViewPager2 第 10 页）同功能，改走 GclRouter 推入页，
 * 全屏显示、可从边缘右滑返回（修期 E 缺陷 D2「只占左半屏」）。
 */
class GclLookPage(activity: MainActivity) : GclPushPage(activity) {
    private lateinit var chipRow: LinearLayout
    private lateinit var listCol: LinearLayout
    private lateinit var hint: TextView
    private var current: LookType = LookType.SKIN

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val wrap = frameWithHeader("外观与贴图", "我的", col)

        col.addView(GclKit.text(c, "自定义皮肤、图腾、披风、鞘翅与潜影盒贴图：可 3D 绘制或导入图片，按类别切换生效。", 13f, GclTheme.secondary(c)).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            maxLines = 3
        })

        val hs = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(2))
        }
        chipRow = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(chipRow)
        col.addView(hs)

        val actions = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionBtn("3D 绘制", GclTheme.PRIMARY) { openPaint() })
        actions.addView(actionBtn("导入图片", GclTheme.green()) { activity.pickLookImage(current.key) })
        actions.addView(actionBtn("生成资源包", GclTheme.orange()) { buildPack() })
        actions.addView(actionBtn("皮肤站网页", GclTheme.purple()) { openSkinStation() })
        val hs2 = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(16), dp(10), dp(16), 0)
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
        if (visibility == android.view.View.VISIBLE && isAttachedToWindow) refresh()
    }

    private fun refresh() {
        if (!::listCol.isInitialized) return
        val t = current
        hint.text = when (t) {
            LookType.SKIN -> "皮肤：64×64，在 3D 模型上直接画（经典/纤细模型、动作切换），保存即设为当前，账号外观库使用。"
            LookType.CAPE -> "披风：64×32，在 3D 模型披风上直接画，保存即设为当前。"
            LookType.TOTEM -> "图腾：16×16，立体贴图板上绘制；生成资源包后写入物品不死图腾贴图，放到 .minecraft/resourcepacks/。"
            LookType.ELYTRA -> "鞘翅：64×32，立体贴图板上绘制；生成资源包后写入鞘翅实体贴图。"
            LookType.SHULKER -> "潜影盒：64×64，立体贴图板上绘制；生成资源包后写入潜影盒贴图（默认替换紫色潜影盒）。"
        }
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
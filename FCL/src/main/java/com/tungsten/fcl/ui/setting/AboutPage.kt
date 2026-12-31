package com.tungsten.fcl.ui.setting

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mio.util.openLink
import com.tungsten.fcl.R
import com.tungsten.fcl.gclui.GclMotion
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.gclui.GclUi
import com.tungsten.fcl.util.LegalAgreement
import com.tungsten.fclcore.task.Schedulers
import com.tungsten.fclcore.util.Logging
import com.tungsten.fcllibrary.component.dialog.FCLAlertDialog
import com.tungsten.fcllibrary.component.ui.FCLPage
import java.io.IOException
import java.util.logging.Level
import kotlin.system.exitProcess

/**
 * 关于 GCL（1.5.0）：完整关于页 + Apple 范式动效。
 * 内容：应用图标与版本、玻璃统计卡（数字滚动与流光）、1.5.0 更新亮点、项目与开源许可、
 * 致谢与第三方声明、法律文档（保留撤回入口）。动效：入场弹簧、滚动视差、可按压、触觉反馈，
 * 尊重系统「移除动画」设置。
 */
class AboutPage(context: Context?, id: Int) : FCLPage(context, id, R.layout.page_setting_list) {
    private var glass: GlassPanel? = null
    private var statCodeView: TextView? = null
    private var shimmer: ValueAnimator? = null
    private var revealViews: MutableList<View> = mutableListOf()
    private var revealed = false
    private lateinit var versionText: TextView
    private lateinit var heroImage: ImageView
    private lateinit var heroTitle: TextView
    private lateinit var heroIcon: ImageView

    private val c: Context get() = context!!
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun dpf(v: Float): Float = GclTheme.dp(c, v)

    init {
        create()
    }

    private fun versionName(): String = runCatching {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "1.5.0"
    }.getOrDefault("1.5.0")

    @Suppress("DEPRECATION")
    private fun versionCode(): Long = runCatching {
        val info = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(15000L)

    private fun create() {
        val root = contentView as? ViewGroup ?: return
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        root.addView(buildScroll(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (!revealed) {
                    revealed = true
                    playEntrance()
                }
                startShimmer()
            }
            override fun onViewDetachedFromWindow(v: View) {
                shimmer?.cancel(); shimmer = null
            }
        })
        if (root.isAttachedToWindow) startShimmer()
    }

    private fun playEntrance() {
        revealViews.forEachIndexed { index, view ->
            GclMotion.springIn(view, 35L + index * 55L, 20f)
        }
        statCodeView?.let {
            GclMotion.countUp(it, versionCode().toFloat(), 0, "", 1050L)
        }
    }

    private fun startShimmer() {
        val panel = glass ?: return
        if (GclMotion.reduceMotion(c)) {
            panel.phase = 0.42f
            panel.invalidate()
            return
        }
        shimmer?.cancel()
        shimmer = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = DecelerateInterpolator(1.2f)
            addUpdateListener { panel.phase = it.animatedValue as Float; panel.invalidate() }
            start()
        }
    }

    private fun buildScroll(): ScrollView {
        val scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        col.addView(buildHero(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(318)))

        // 玻璃统计卡
        val panel = GlassPanel(c).apply { clipToOutline = false }
        val panelContent = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        panelContent.addView(GclUi.text(c, c.getString(R.string.gcl_about_tagline), 16f, GclTheme.label(c), true))
        panelContent.addView(GclUi.text(c, c.getString(R.string.gcl_about_sub), 13f, GclTheme.secondary(c)).apply {
            setPadding(0, dp(6), 0, dp(14))
        })
        panelContent.addView(statsRow())
        panel.addView(panelContent, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        glass = panel
        col.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(14), dp(16), 0)
        })
        revealViews.add(panel)

        // 更新亮点
        val whatsNew = buildWhatsNew()
        col.addView(sectionTitle(c.getString(R.string.gcl_about_whats_new)))
        col.addView(whatsNew, cardLp())
        revealViews.add(whatsNew)

        // 项目信息
        col.addView(sectionTitle(c.getString(R.string.gcl_about_project)))
        val project = buildProjectGroup()
        col.addView(project, cardLp())
        revealViews.add(project)

        // 致谢与声明
        col.addView(sectionTitle(c.getString(R.string.gcl_about_credits)))
        val credits = buildCredits()
        col.addView(credits, cardLp())
        revealViews.add(credits)

        // 法律文档
        col.addView(sectionTitle(c.getString(R.string.gcl_about_legal)))
        val legal = buildLegalGroup()
        col.addView(legal, cardLp())
        revealViews.add(legal)

        col.addView(GclUi.text(c, c.getString(R.string.gcl_about_footer, versionName(), versionCode().toInt()), 11.5f, GclTheme.tertiary(c)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(24), dp(20), dp(118))
        })
        return scroll
    }

    private fun buildHero(): FrameLayout {
        val hero = FrameLayout(c).apply { clipChildren = true }
        heroImage = ImageView(c).apply {
            setImageResource(R.drawable.gcl_art_cover)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(318) + dp(120)).apply {
                gravity = Gravity.TOP; topMargin = -dp(60)
            }
        }
        hero.addView(heroImage)
        hero.addView(AboutScrim(c, true), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)).apply { gravity = Gravity.TOP })
        hero.addView(AboutScrim(c, false), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val content = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP
            }
        }
        heroIcon = ImageView(c).apply {
            setImageResource(R.drawable.gcl_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            clipToOutline = true
            background = GclTheme.rounded(Color.WHITE, dpf(22f))
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpf(22f))
                }
            }
            layoutParams = LinearLayout.LayoutParams(dp(92), dp(92))
            elevation = dpf(12f)
        }
        content.addView(heroIcon)
        heroTitle = GclUi.text(c, "GCL", 32f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.01f
            setPadding(0, dp(12), 0, 0)
            setShadowLayer(8f, 0f, 1f, 0x80000000.toInt())
        }
        content.addView(heroTitle)
        versionText = GclUi.text(c, c.getString(R.string.gcl_about_version_label) + " " + versionName() + " (" + versionCode() + ")", 13.5f, 0xCCFFFFFF.toInt(), false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }
        content.addView(versionText)
        // 最新发行版绿色胶囊
        val pill = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.pill(0x2630D158)
            setPadding(dp(10), dp(5), dp(12), dp(5))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        pill.addView(View(c).apply {
            background = GclTheme.dot(c, GclTheme.green(), 6)
            layoutParams = LinearLayout.LayoutParams(dp(6), dp(6))
        })
        pill.addView(GclUi.text(c, c.getString(R.string.gcl_about_latest), 11.5f, 0xFF30D158.toInt(), true).apply {
            setPadding(dp(6), 0, 0, 0)
        })
        content.addView(pill)
        hero.addView(content)

        // 淡入的顶部「关于」标签
        val label = GclUi.text(c, c.getString(R.string.gcl_about_title), 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP; topMargin = dp(14)
            }
            setShadowLayer(6f, 0f, 1f, 0x80000000.toInt())
        }
        // GV1.0.2：关于页现在由 GclAboutPage 套统一顶栏「关于 GCL」，hero 内原来的「关于」小标题与之重复叠放，隐藏
        label.visibility = View.GONE
        hero.addView(label)

        revealViews.add(heroIcon); revealViews.add(heroTitle); revealViews.add(versionText)
        return hero
    }

    private fun statsRow(): View {
        val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(statCell(versionName(), c.getString(R.string.gcl_about_version_label)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(statDivider())
        row.addView(statCell("", c.getString(R.string.gcl_about_stats_platforms), isCode = true, numeric = versionCode().toFloat()), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(statDivider())
        row.addView(statCell("GPL-3.0", c.getString(R.string.gcl_about_license)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun statCell(value: String, label: String, isCode: Boolean = false, numeric: Float? = null): View {
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val tv = TextView(c).apply {
            GclTheme.setText(this, value, 17f, GclTheme.label(c), 700)
            gravity = Gravity.CENTER
            if (numeric != null) text = "0"
        }
        if (isCode) statCodeView = tv
        col.addView(tv)
        col.addView(GclUi.text(c, label, 11f, GclTheme.secondary(c)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0)
        })
        return col
    }

    private fun statDivider(): View = View(c).apply {
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(30)).apply { gravity = Gravity.CENTER_VERTICAL }
        setBackgroundColor(GclTheme.separator(c))
    }

    private fun sectionTitle(text: String): TextView = TextView(c).apply {
        GclTheme.setText(this, text, 13f, GclTheme.secondary(c), 600)
        setPadding(dp(32), dp(24), dp(20), 0)
    }

    private fun cardLp() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(dp(16), dp(8), dp(16), 0)
    }

    private fun card(): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = GclTheme.groupedBg(c, 24f)
        clipToOutline = true
    }

    private fun buildWhatsNew(): View {
        val card = card().apply { setPadding(dp(16), dp(14), dp(16), dp(14)) }
        val items = listOf(
            R.string.gcl_about_new_1, R.string.gcl_about_new_2, R.string.gcl_about_new_3, R.string.gcl_about_new_4
        )
        items.forEachIndexed { index, res ->
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, if (index == 0) 0 else dp(10), 0, 0)
            }
            val dot = View(c).apply {
                background = GclTheme.dot(c, GclTheme.blue(c), 6)
                layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { topMargin = dp(6) }
            }
            row.addView(dot)
            row.addView(TextView(c).apply {
                GclTheme.setText(this, c.getString(res), 13.5f, GclTheme.label(c), 400)
                setPadding(dp(10), 0, 0, 0)
                setLineSpacing(dpf(3f), 1.08f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            card.addView(row)
        }
        return card
    }

    private fun buildProjectGroup(): View {
        val group = card()
        addLinkRow(group, R.drawable.ic_gcl_globe, GclTheme.secondary(c), c.getString(R.string.gcl_about_github), "https://github.com/GCLTeam/GCL-MC")
        group.addView(GclUi.dividerInset(c, 56))
        addLinkRow(group, R.drawable.ic_gcl_globe, GclTheme.blue(c), c.getString(R.string.gcl_about_website), "https://gclteam.github.io/GCL-MC")
        group.addView(GclUi.dividerInset(c, 56))
        addActionRow(group, R.drawable.ic_gcl_person, GclTheme.green(), c.getString(R.string.gcl_about_group), c.getString(R.string.gcl_about_group_value)) { joinQQGroup(QQ_GROUP_KEY) }
        group.addView(GclUi.dividerInset(c, 56))
        addLinkRow(group, R.drawable.ic_gcl_versions, GclTheme.purple(), c.getString(R.string.gcl_about_license), "https://www.gnu.org/licenses/gpl-3.0.html", c.getString(R.string.gcl_about_license_value))
        return group
    }

    private fun buildCredits(): View {
        val card = card().apply { setPadding(dp(16), dp(14), dp(16), dp(14)) }
        card.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_about_credits_body), 13f, GclTheme.label(c), 400)
            setLineSpacing(dpf(3f), 1.08f)
        })
        card.addView(GclUi.text(c, c.getString(R.string.gcl_about_trademark), 12.5f, GclTheme.secondary(c)).apply {
            setPadding(0, dp(10), 0, 0)
            setLineSpacing(dpf(2f), 1.06f)
        })
        card.addView(GclUi.text(c, c.getString(R.string.gcl_about_art_credit), 12.5f, GclTheme.secondary(c)).apply {
            setPadding(0, dp(8), 0, 0)
            setLineSpacing(dpf(2f), 1.06f)
        })
        return card
    }

    private fun buildLegalGroup(): View {
        val group = card()
        addActionRow(group, R.drawable.ic_gcl_shield, GclTheme.blue(c), c.getString(R.string.gcl_about_eula), null) {
            showLegalDocument(LegalAgreement.Document.EULA)
        }
        group.addView(GclUi.dividerInset(c, 56))
        addActionRow(group, R.drawable.ic_gcl_shield, GclTheme.orange(), c.getString(R.string.gcl_about_privacy), null) {
            showLegalDocument(LegalAgreement.Document.PRIVACY_POLICY)
        }
        return group
    }

    private fun addLinkRow(group: LinearLayout, iconRes: Int, tint: Int, title: String, url: String, sub: String? = null) {
        addActionRow(group, iconRes, tint, title, sub) { openLink(c, url) }
    }

    private fun addActionRow(group: LinearLayout, iconRes: Int, tint: Int, title: String, sub: String?, onClick: () -> Unit) {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(12), dp(11))
            isClickable = true
        }
        val icon = ImageView(c).apply {
            background = GclTheme.rounded(tint, dpf(7f))
            setImageResource(iconRes)
            GclTheme.tintIcon(this, Color.WHITE)
            val p = dp(6)
            setPadding(p, p, p, p)
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(30), dp(30)))
        val texts = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        texts.addView(GclUi.text(c, title, 15.5f, GclTheme.label(c)).apply { typeface = GclTheme.typeface(500) })
        if (sub != null) {
            texts.addView(GclUi.text(c, sub, 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        }
        row.addView(texts)
        row.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, GclTheme.tertiary(c))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15))
        })
        GclMotion.press(row)
        GclMotion.tap(row) { onClick() }
        group.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** 查看随安装包分发的用户协议 / 隐私政策；隐私政策提供撤回同意的入口 */
    private fun showLegalDocument(document: LegalAgreement.Document) {
        val ctx = c
        Schedulers.io().execute {
            val text = try {
                LegalAgreement.load(ctx, document)
            } catch (e: IOException) {
                Logging.LOG.log(Level.WARNING, "Failed to load legal document $document", e)
                ctx.getString(R.string.legal_load_failed)
            }
            Schedulers.androidUIThread().execute {
                FCLAlertDialog.Builder(ctx).apply {
                    setAlertLevel(FCLAlertDialog.AlertLevel.INFO)
                    setTitle(ctx.getString(document.titleRes))
                    setMessage(text)
                    useAutoLink()
                    setPositiveButton(null)
                    if (document == LegalAgreement.Document.PRIVACY_POLICY) {
                        setNeutralButton(ctx.getString(R.string.legal_withdraw)) { confirmWithdraw() }
                    }
                    create().show()
                }
            }
        }
    }

    /** 撤回同意：清除同意记录后立即退出，下次启动重新走确认页；不删除本机数据 */
    private fun confirmWithdraw() {
        val ctx = c
        FCLAlertDialog.Builder(ctx).apply {
            setAlertLevel(FCLAlertDialog.AlertLevel.ALERT)
            setMessage(ctx.getString(R.string.legal_withdraw_confirm))
            setPositiveButton(ctx.getString(R.string.legal_withdraw_positive)) {
                LegalAgreement.withdraw(ctx)
                activity?.finishAffinity()
                exitProcess(0)
            }
            setNegativeButton(null)
            create().show()
        }
    }

    private fun joinQQGroup(key: String) {
        val intent = Intent().apply {
            data = Uri.parse(
                "mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D" + key
            )
        }
        try {
            c.startActivity(intent)
        } catch (ignored: Exception) {
        }
    }

    /** 关于页玻璃面板：圆角玻璃底 + 描边 + 周期流光高光 */
    class GlassPanel(ctx: Context) : FrameLayout(ctx) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val density = resources.displayMetrics.density
        var phase: Float = 0.15f

        init { setWillNotDraw(false) }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val radius = 24f * density
            val shade = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(if (GclTheme.dark(context)) 0xFF26262A.toInt() else 0xF2FFFFFF.toInt(),
                    if (GclTheme.dark(context)) 0xFF1A1A1D.toInt() else 0xE6FFFFFF.toInt()),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            fillPaint.shader = shade
            strokePaint.strokeWidth = 1f * density
            strokePaint.color = if (GclTheme.dark(context)) 0x2BFFFFFF else 0x14000000
            rect.set(0f, 0f, w.toFloat(), h.toFloat())
            shinePaint.shader = LinearGradient(0f, 0f, w * 0.65f, h.toFloat(),
                intArrayOf(Color.TRANSPARENT, if (GclTheme.dark(context)) 0x22FFFFFF else 0x66FFFFFF, Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            val r = 24f * density
            canvas.drawRoundRect(rect, r, r, fillPaint)
            canvas.drawRoundRect(rect, r, r, strokePaint)
            // 流光：斜向高光带随 phase 从左扫到右，裁切在圆角内
            val save = canvas.save()
            val clip = android.graphics.Path().apply { addRoundRect(rect, r, r, android.graphics.Path.Direction.CW) }
            canvas.clipPath(clip)
            val w = width.toFloat()
            val shift = (phase * 2f - 0.55f) * w
            canvas.translate(shift, 0f)
            canvas.drawRect(rect, shinePaint)
            canvas.restoreToCount(save)
        }
    }

    /** 顶部或底部渐变压暗遮罩 */
    private class AboutScrim(ctx: Context, private val top: Boolean) : View(ctx) {
        private val paint = Paint()
        init { setWillNotDraw(false) }
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return
            paint.shader = if (top) {
                LinearGradient(0f, 0f, 0f, h.toFloat(), 0x99000000.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            } else {
                LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0x33000000, 0x99000000.toInt(), 0xF2000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            }
        }
        override fun onDraw(canvas: Canvas) {
            paint.shader = paint.shader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    companion object {
        private const val QQ_GROUP_KEY = "9_Mnxe5x1l6L7giLuRYQyBh0iWBgCUbw"
    }
}

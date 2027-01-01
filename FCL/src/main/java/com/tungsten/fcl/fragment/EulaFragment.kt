package com.tungsten.fcl.fragment

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.util.Linkify
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.text.method.LinkMovementMethodCompat
import androidx.fragment.app.Fragment
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.SplashActivity
import com.tungsten.fcl.gclui.GclBackgroundView
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.gclui.GclUi
import com.tungsten.fcl.util.LegalAgreement
import java.io.IOException

/**
 * 用户协议与隐私政策确认页（GV1.0.2 改版：深色 GCL 风格，替换旧 FCL 蓝紫分栏页）。
 * 启动流程的第一步（首次启动或协议版本更新后显示）：同意前不申请权限、不联网；
 * 同意后交回 [SplashActivity] 继续存储权限说明与初始化，不同意则退出。
 */
class EulaFragment : Fragment() {

    private val documents = LegalAgreement.Document.values()
    private val contents = arrayOfNulls<String>(documents.size)
    private var selected = 0

    private var progress: ProgressBar? = null
    private var docText: TextView? = null
    private var docScroll: ScrollView? = null
    private var tabViews: List<TextView> = emptyList()
    private var agree: TextView? = null
    private var disagree: TextView? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val c = requireContext()
        val root = FrameLayout(c)
        root.addView(
            GclBackgroundView(c),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(GclTheme.dp(c, 16), GclTheme.dp(c, 22), GclTheme.dp(c, 16), GclTheme.dp(c, 16))
        }
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 顶部：绿色图标块 + 标题/说明（与运行环境页同一套头部语言）
        val header = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tile = ImageView(c).apply {
            setBackground(GclTheme.iconTile(c, GclTheme.iconBg(), 52, 15f))
            setImageResource(R.drawable.ic_gcl_cube)
            GclTheme.tintIcon(this, GclTheme.ON_PRIMARY)
            val pad = GclTheme.dp(c, 13)
            setPadding(pad, pad, pad, pad)
        }
        header.addView(tile, LinearLayout.LayoutParams(GclTheme.dp(c, 52), GclTheme.dp(c, 52)))
        val titleCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = GclTheme.dp(c, 14)
            }
        }
        titleCol.addView(GclUi.text(c, c.getString(R.string.splash_title), 26f, GclTheme.label(c), true))
        titleCol.addView(GclUi.text(c, c.getString(R.string.gcl_eula_subtitle), 12f, GclTheme.secondary(c)).apply {
            maxLines = 2
            setLineSpacing(GclTheme.dp(c, 2).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 4)
            }
        })
        header.addView(titleCol)
        col.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 文档切换：胶囊分段（用户协议 / 隐私政策），选中 = 薄荷绿底深字
        val tabsWrap = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 16)
            }
        }
        val seg = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GclTheme.rounded(0xFF1C1C1E.toInt(), GclTheme.dp(c, 19f))
            setPadding(GclTheme.dp(c, 4), GclTheme.dp(c, 4), GclTheme.dp(c, 4), GclTheme.dp(c, 4))
        }
        tabViews = documents.mapIndexed { index, doc ->
            TextView(c).apply {
                text = c.getString(doc.titleRes)
                textSize = 14f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(GclTheme.dp(c, 18), GclTheme.dp(c, 8), GclTheme.dp(c, 18), GclTheme.dp(c, 8))
                setOnClickListener { selectTab(index) }
            }.also { seg.addView(it) }
        }
        tabsWrap.addView(seg)
        col.addView(tabsWrap)

        // 文档正文：深色玻璃卡片 + 可滚动
        val card = FrameLayout(c).apply {
            background = GclTheme.cardBg(c, 22f)
        }
        col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = GclTheme.dp(c, 10)
        })
        docScroll = ScrollView(c).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        docText = TextView(c).apply {
            textSize = 13.5f
            setTextColor(GclTheme.label(c))
            setLineSpacing(GclTheme.dp(c, 4).toFloat(), 1f)
            setPadding(GclTheme.dp(c, 16), GclTheme.dp(c, 14), GclTheme.dp(c, 16), GclTheme.dp(c, 14))
            setLinkTextColor(GclTheme.PRIMARY)
            movementMethod = LinkMovementMethodCompat.getInstance()
        }
        docScroll!!.addView(docText, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(docScroll!!, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        progress = ProgressBar(c).apply { visibility = View.VISIBLE }
        card.addView(progress, FrameLayout.LayoutParams(GclTheme.dp(c, 32), GclTheme.dp(c, 32), Gravity.CENTER))

        // 底部：左「不同意并退出」文字键，右「同意并继续」白胶囊主按钮
        val bottom = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = GclTheme.dp(c, 12)
            }
        }
        disagree = TextView(c).apply {
            text = c.getString(R.string.legal_disagree)
            textSize = 15f
            setTextColor(GclTheme.secondary(c))
            includeFontPadding = false
            gravity = Gravity.CENTER
            setPadding(GclTheme.dp(c, 14), GclTheme.dp(c, 12), GclTheme.dp(c, 14), GclTheme.dp(c, 12))
            setOnClickListener {
                if (activity is SplashActivity) activity?.finish()
            }
        }
        bottom.addView(disagree)
        bottom.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
        agree = TextView(c).apply {
            text = c.getString(R.string.legal_agree)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextColor(0xFF000000.toInt())
            background = GclTheme.ripple(GclTheme.launchPill(c), 0x33000000)
            setPadding(GclTheme.dp(c, 24), GclTheme.dp(c, 13), GclTheme.dp(c, 24), GclTheme.dp(c, 13))
            isEnabled = false
            alpha = 0.45f
            setOnClickListener {
                val act = activity
                if (act is SplashActivity) {
                    LegalAgreement.accept(act)
                    act.onLegalAgreementAccepted()
                }
            }
        }
        bottom.addView(agree)
        col.addView(bottom)

        selectTab(0)
        loadDocuments()
        return root
    }

    private fun selectTab(position: Int) {
        if (position !in documents.indices) return
        selected = position
        tabViews.forEachIndexed { i, tv ->
            val on = i == position
            tv.background = GclTheme.rounded(if (on) GclTheme.PRIMARY else 0x00000000, GclTheme.dp(requireContext(), 15f))
            tv.setTextColor(if (on) GclTheme.ON_PRIMARY else GclTheme.label(requireContext()))
            tv.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val text = contents[position]
        if (text != null) {
            docText?.text = text
            Linkify.addLinks(docText!!, Linkify.WEB_URLS)
            docScroll?.scrollTo(0, 0)
        }
    }

    private fun loadDocuments() {
        val context = context?.applicationContext ?: return
        Thread {
            val loaded = arrayOfNulls<String>(documents.size)
            for (i in documents.indices) {
                loaded[i] = try {
                    LegalAgreement.load(context, documents[i])
                } catch (e: IOException) {
                    context.getString(R.string.legal_load_failed)
                }
            }
            val act: Activity? = activity
            if (act != null) {
                act.runOnUiThread {
                    if (view == null) return@runOnUiThread
                    System.arraycopy(loaded, 0, contents, 0, contents.size)
                    progress?.visibility = View.GONE
                    agree?.isEnabled = true
                    agree?.alpha = 1f
                    selectTab(selected)
                }
            }
        }.start()
    }
}

package com.tungsten.fcl.gclui

import android.view.View
import android.view.ViewGroup
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.ui.setting.AboutPage

/**
 * GV1.0.1「关于 GCL」推入页（缺陷 U-05/U-06）：直接承载已经重做过的深色 AboutPage 内容
 * （图标＋版本＋玻璃统计卡＋更新亮点＋开源许可＋致谢＋法律文档），
 * 不再进旧 FCL 设置壳的四个横排 tab —— 旧壳的大标题裁切、「关于」叠字与底栏遮挡随之消失。
 */
class GclAboutPage(activity: MainActivity) : GclPushPage(activity) {
    override fun createView(): View {
        val page = runCatching { AboutPage(c, 0x9C40) }.getOrNull()
        val content = page?.contentView
        if (content != null) {
            (content.parent as? ViewGroup)?.removeView(content)
            // GV1.0.1 第四批：关于页不再裸贴 AboutPage 内容（横屏下标题/图标顶进状态栏、被裁切）；
            // 统一加不透明深色顶栏（同一个 pushHeader），内容从顶栏下方开始，状态栏区留黑底
            val sb = statusBarH()
            val barH = GclKit.dp(c, 54)
            val wrap = android.widget.FrameLayout(c).apply { setBackgroundColor(android.graphics.Color.BLACK) }
            wrap.addView(content, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                topMargin = sb + barH
            })
            wrap.addView(pushHeader("关于 GCL"), android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, GclKit.dp(c, 52)).apply {
                topMargin = sb + GclKit.dp(c, 2)
            })
            return wrap
        }
        // 兜底：AboutPage 构造失败时给一个不空的说明，不留白屏
        return frameWithHeader("关于 GCL", "返回", android.widget.LinearLayout(c).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(GclKit.footnote(c, "关于页加载失败，请返回重试。", 20))
        })
    }
}
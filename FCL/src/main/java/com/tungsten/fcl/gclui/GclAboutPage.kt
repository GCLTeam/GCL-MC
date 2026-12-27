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
            // 状态栏区域留一条与页面同色的底，避免 hero 图贴到状态栏下面
            val sb = statusBarH()
            val wrap = android.widget.FrameLayout(c)
            wrap.addView(View(c).apply { setBackgroundColor(android.graphics.Color.BLACK) },
                android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sb))
            wrap.addView(content, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { topMargin = sb })
            return wrap
        }
        // 兜底：AboutPage 构造失败时给一个不空的说明，不留白屏
        return frameWithHeader("关于 GCL", "返回", android.widget.LinearLayout(c).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(GclKit.footnote(c, "关于页加载失败，请返回重试。", 20))
        })
    }
}
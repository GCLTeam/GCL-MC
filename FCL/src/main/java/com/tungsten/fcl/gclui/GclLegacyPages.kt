package com.tungsten.fcl.gclui

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.ui.multiplayer.MultiplayerUI
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * 期 F 遗留⑤（1.8.0）：5 个旧 FCL 页（文件夹管理 / 版本与模组 / 全版本 / 联机 / 设置主页）迁入 v17 推入页。
 * 做法：推入页只做宿主——实例化旧页、执行其 onCreate、把旧页 contentView 整块挂进来；
 * 顶部标题与返回箭头仍用旧页自己的（箭头在 GclRouter 栈非空时改为 pop 回来处），
 * 主界面 0–14 页注册表与页索引不动（承重墙），旧入口函数保留但改为走推入页。
 */
abstract class GclLegacyPushPage(activity: MainActivity) : GclPushPage(activity) {
    protected abstract fun makeLegacy(): FCLCommonUI
    private var legacy: FCLCommonUI? = null

    override fun createView(): View {
        val ui = makeLegacy()
        legacy = ui
        runCatching { ui.onCreate() }
        val content = ui.contentView
        (content.parent as? ViewGroup)?.removeView(content)
        val wrap = FrameLayout(c)
        wrap.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return wrap
    }

    override fun onWillPop(): Boolean {
        runCatching { legacy?.onPause() }
        return true
    }
}

class GclFoldersLegacyPage(activity: MainActivity) : GclLegacyPushPage(activity) {
    override fun makeLegacy(): FCLCommonUI = GclFoldersUI(activity, R.layout.ui_gcl_page)
}

class GclExtrasLegacyPage(activity: MainActivity) : GclLegacyPushPage(activity) {
    override fun makeLegacy(): FCLCommonUI = GclExtrasUI(activity, R.layout.ui_gcl_page)
}

class GclVanillaLegacyPage(activity: MainActivity) : GclLegacyPushPage(activity) {
    override fun makeLegacy(): FCLCommonUI = GclVanillaUI(activity, R.layout.ui_gcl_page)
}

class GclMultiplayerLegacyPage(activity: MainActivity) : GclLegacyPushPage(activity) {
    override fun makeLegacy(): FCLCommonUI = MultiplayerUI(activity, R.layout.ui_multiplayer)
}

class GclSettingsHomeLegacyPage(activity: MainActivity) : GclLegacyPushPage(activity) {
    override fun makeLegacy(): FCLCommonUI = GclSettingsUI(activity, R.layout.ui_gcl_page)
}

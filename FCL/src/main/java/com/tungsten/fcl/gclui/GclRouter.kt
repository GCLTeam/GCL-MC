package com.tungsten.fcl.gclui

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import com.tungsten.fcl.activity.MainActivity
import java.lang.ref.WeakReference

/**
 * v17 浮层路由：推入页栈（详情 / 外观 / 模组 / 设置 / 键位 / 账户）、
 * 启动面板（底部玻璃弹出 + 遮罩）、顶部迷你导航条、toast。
 * 浮层挂在 Activity 根 FrameLayout 最上层，盖住页面与底部 Tab 栏；返回键先由本路由消费。
 */
object GclRouter {
    private var actRef: WeakReference<MainActivity>? = null
    private var overlay: FrameLayout? = null
    private var pushHost: FrameLayout? = null
    private var scrim: View? = null
    private var minibar: TextView? = null
    private var toast: TextView? = null
    private var launchSheet: GclLaunchSheet? = null
    private val stack = ArrayList<GclPushPage>()
    private var toastToken = 0

    val activity: MainActivity? get() = actRef?.get()
    val isOverlayOpen: Boolean get() = stack.isNotEmpty() || launchSheet != null

    fun attach(activity: MainActivity, root: FrameLayout) {
        if (actRef?.get() === activity) return
        actRef = WeakReference(activity)
        GclData.lastCtx = activity.applicationContext
        stack.clear()
        launchSheet = null
        val ov = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            isClickable = false
            clipChildren = false
        }
        overlay = ov
        root.addView(ov)

        // 顶部迷你导航条（大标题滚走后出现）
        minibar = TextView(activity).apply {
            GclTheme.setText(this, "", 17f, GclTheme.label(activity), 600)
            gravity = Gravity.CENTER
            setBackgroundColor(0xD9121214.toInt())
            alpha = 0f
            visibility = View.INVISIBLE
            // GV1.0.2 修复：迷你标题栏原来从状态栏下沿才开始（topMargin=状态栏高），
            // 滚动内容会从状态栏那一条透出来半截字（模拟器实测首页「继续游玩」被裁成两半）。
            // 现在整条从屏幕顶端铺起，标题文字仍在状态栏下方那 50dp 内居中。
            val sbMinibar = statusBarH(activity)
            setPadding(0, sbMinibar, 0, 0)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sbMinibar + dp(activity, 50)).apply {
                topMargin = 0
            }
        }
        ov.addView(minibar)

        // 推入页宿主
        pushHost = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            isClickable = false
        }
        ov.addView(pushHost)

        // 遮罩 + 启动面板宿主
        scrim = View(activity).apply {
            setBackgroundColor(0x8C000000.toInt())
            alpha = 0f
            visibility = View.INVISIBLE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setOnClickListener { closeLaunch() }
        }
        ov.addView(scrim)

        // toast
        toast = TextView(activity).apply {
            GclTheme.setText(this, "", 14f, Color.WHITE, 500)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(activity, 18), dp(activity, 10), dp(activity, 18), dp(activity, 10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 22).toFloat()
                setColor(0xEB2C2C2E.toInt())
            }
            alpha = 0f
            visibility = View.INVISIBLE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(activity, 106)
            }
        }
        ov.addView(toast)
        GclGlass.requestRefresh()
    }

    private fun dp(ctx: android.content.Context, v: Int): Int = GclTheme.dp(ctx, v)

    private fun statusBarH(ctx: android.content.Context): Int =
        runCatching {
            val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) ctx.resources.getDimensionPixelSize(id) else dp(ctx, 24)
        }.getOrDefault(dp(ctx, 24))

    // ---------------- 推入页 ----------------

    fun push(page: GclPushPage) {
        val host = pushHost ?: return
        if (stack.any { it === page }) return
        page.build()
        GclText.localize(page)
        // 动效技巧①可关闭：系统关掉动画（开发者选项「动画时长 0」/移除动画）时不做推入滑动
        val reduce = GclMotion.reduceMotion(page.context)
        if (!reduce) {
            page.translationX = host.width.coerceAtLeast(dp(page.context, 320)).toFloat()
        }
        host.addView(page)
        stack.add(page)
        minibar?.let { it.animate().alpha(0f).setDuration(120).start() }
        if (!reduce) {
            if (host.width == 0) page.translationX = dp(page.context, 390).toFloat()
            // 动效技巧②空间连续性＋③非匀速缓动：新页从右侧滑入，减速曲线收尾；时长 380ms（大转场慢）
            page.animate().translationX(0f).setDuration(380)
                .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f)).start()
        } else {
            page.translationX = 0f
        }
        GclGlass.requestRefresh()
    }

    /** 栈空回调：底层 Tab（如「我的」「首页」）在推入页关闭后刷新账户数据 */
    var onPopToBase: (() -> Unit)? = null

    fun pop(): Boolean {
        val host = pushHost ?: return false
        val page = stack.lastOrNull() ?: return false
        if (!page.onWillPop()) return false
        stack.removeLastOrNull()
        val w = host.width.coerceAtLeast(dp(page.context, 320)).toFloat()
        page.isEnabled = false
        if (GclMotion.reduceMotion(page.context)) {
            host.removeView(page)
        } else {
            // 动效技巧④跟随手势/可中断：边缘右滑超过阈值即走同一回退曲线（300ms，退出比进入略快）
            page.animate().translationX(w).setDuration(300)
                .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f))
                .withEndAction { host.removeView(page) }.start()
        }
        if (stack.isEmpty()) onPopToBase?.invoke()
        GclGlass.requestRefresh()
        return true
    }

    fun clearPush() {
        val host = pushHost ?: return
        while (stack.isNotEmpty()) host.removeView(stack.removeAt(stack.size - 1))
    }

    /** 返回键：先关启动面板，再关最上层推入页；都没有返回 false 交还 Activity */
    fun onBack(): Boolean {
        if (launchSheet != null) { closeLaunch(); return true }
        if (stack.isNotEmpty()) return pop()
        return false
    }

    // ---------------- 具体推入页 ----------------

    fun openDetail(versionId: String) {
        val act = activity ?: return
        push(GclDetailPage(act, versionId))
    }

    fun openAppearance() {
        val act = activity ?: return
        push(GclAppearancePage(act))
    }

    /** 外观与贴图（推入页，全屏；替代旧 ViewPager2 的 GclLookUI） */
    fun openLook() {
        val act = activity ?: return
        push(GclLookPage(act))
    }

    fun openMods(versionId: String, backText: String = "版本") {
        val act = activity ?: return
        push(GclModsPage(act, versionId, backText))
    }

    fun openSettings(backText: String = "我的") {
        val act = activity ?: return
        push(GclSettingsPage(act, backText))
    }

    fun openKeys() {
        val act = activity ?: return
        push(GclKeysPage(act))
    }

    fun openBuildList() {
        val act = activity ?: return
        push(GclBuildListPage(act))
    }

    fun openAccount() {
        val act = activity ?: return
        push(GclAccountPage(act))
    }

    /** GV1.0.1：新版深色安装页（替代旧 FCL VersionInstallInfoPage） */
    fun openInstall(versionId: String): Boolean {
        val act = activity ?: return false
        if (pushHost == null) return false
        push(GclInstallPage(act, versionId))
        return true
    }

    /** GV1.0.1：新版深色「关于 GCL» 推入页（替代旧 SettingUI 壳的关于 tab） */
    fun openAbout() {
        val act = activity ?: return
        push(GclAboutPage(act))
    }

    /** GV1.0.1：新版深色「更多系统设置」推入页（替代旧 SettingUI 壳） */
    fun openMoreSettings() {
        val act = activity ?: return
        push(GclMoreSettingsPage(act))
    }

    // 期 F 遗留⑤：5 个旧 FCL 页改走推入页（成功返回 true；没挂上浮层返回 false，调用方退回旧 switchUI）
    fun openFolders(): Boolean { val act = activity ?: return false; push(GclFoldersLegacyPage(act)); return true }
    fun openExtras(): Boolean { val act = activity ?: return false; push(GclExtrasLegacyPage(act)); return true }
    fun openVanilla(): Boolean { val act = activity ?: return false; push(GclVanillaLegacyPage(act)); return true }
    fun openMultiplayer(): Boolean { val act = activity ?: return false; push(GclMultiplayerPage(act)); return true }
    fun openSettingsHome(): Boolean { val act = activity ?: return false; push(GclSettingsHomePage(act)); return true }

    // ---------------- 启动面板 ----------------

    @SuppressLint("ClickableViewAccessibility")
    fun openLaunch(item: GclData.VersionItem) {
        val act = activity ?: return
        val ov = overlay ?: return
        closeLaunch()
        val sheet = GclLaunchSheet(act, item) { closeLaunch() }
        GclText.localize(sheet)
        ov.addView(sheet)
        launchSheet = sheet
        scrim?.let {
            it.visibility = View.VISIBLE
            it.animate().alpha(1f).setDuration(280).start()
        }
        sheet.open()
        sheet.post { GclText.localize(sheet) }
        GclGlass.requestRefresh()
    }

    fun closeLaunch() {
        val sheet = launchSheet ?: return
        launchSheet = null
        sheet.close {
            (sheet.parent as? ViewGroup)?.removeView(sheet)
            GclGlass.requestRefresh()
        }
        scrim?.animate()?.alpha(0f)?.setDuration(240)?.withEndAction {
            scrim?.visibility = View.INVISIBLE
        }?.start()
    }

    // ---------------- 迷你导航条 / 滚动状态 ----------------

    fun onPageScrolled(title: String, scrollY: Int, dy: Int) {
        val bar = minibar ?: return
        if (stack.isNotEmpty() || launchSheet != null) return
        val show = scrollY > dp(bar.context, 44)
        if (show && bar.visibility != View.VISIBLE) {
            bar.visibility = View.VISIBLE
            bar.animate().alpha(1f).setDuration(160).start()
        } else if (!show && bar.visibility == View.VISIBLE) {
            bar.animate().alpha(0f).setDuration(160).withEndAction { bar.visibility = View.INVISIBLE }.start()
        }
        if (show && bar.text != title) bar.text = title
        activity?.binding?.tabBar?.let { tb ->
            if (dy > 4 && scrollY > dp(bar.context, 60)) tb.setMinimized(true)
            else if (dy < -4 || scrollY <= dp(bar.context, 10)) tb.setMinimized(false)
        }
    }

    fun resetScrollState() {
        minibar?.let {
            it.animate().cancel()
            it.alpha = 0f
            it.visibility = View.INVISIBLE
        }
        activity?.binding?.tabBar?.setMinimized(false)
    }

    // ---------------- toast ----------------

    fun toast(msg: String) {
        val t = toast ?: return
        if (msg.isBlank()) return
        toastToken++
        val token = toastToken
        t.text = msg
        t.visibility = View.VISIBLE
        t.animate().cancel()
        t.alpha = 1f
        t.translationY = 0f
        t.postDelayed({
            if (token == toastToken) {
                t.animate().alpha(0f).setDuration(220).withEndAction { t.visibility = View.INVISIBLE }.start()
            }
        }, 1700)
    }
}
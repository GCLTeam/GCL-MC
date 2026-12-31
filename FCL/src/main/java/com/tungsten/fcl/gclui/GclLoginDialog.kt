package com.tungsten.fcl.gclui

import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.mio.util.copyText
import com.mio.util.loginStageText
import com.mio.util.openLink
import com.mio.util.openLinkWithBuiltinWebView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.game.OAuthServer
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.ConfigHolder.config
import com.tungsten.fcl.ui.UIManager
import com.tungsten.fclcore.auth.Account
import com.tungsten.fclcore.auth.AccountFactory
import com.tungsten.fclcore.auth.CharacterSelector
import com.tungsten.fclcore.auth.NoSelectedCharacterException
import com.tungsten.fclcore.auth.OAuth
import com.tungsten.fclcore.auth.authlibinjector.AuthlibInjectorServer
import com.tungsten.fclcore.auth.microsoft.MicrosoftAccountFactory
import com.tungsten.fclcore.auth.yggdrasil.GameProfile
import com.tungsten.fclcore.auth.yggdrasil.YggdrasilService
import com.tungsten.fclcore.task.Schedulers
import com.tungsten.fclcore.task.Task
import com.tungsten.fclcore.task.TaskExecutor
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.function.Consumer

/**
 * GV1.0.1 第六批：微软 / 外置登录全套深色弹窗（替代旧白底 Material 样式的 FCLDialog，即 CreateAccountDialog）。
 * 覆盖：微软设备码登录（内置/外部浏览器切换、设备码自动复制、分阶段进度）、
 * Authlib-Injector 外置登录（验证服务器选择/新增、主页/注册链接、用户名密码）、
 * 多角色选择（[GclCharacterSelector]）、错误提示（GclDialog.alert）。
 * 登录逻辑与旧对话框一致：真走 Accounts 工厂 create 链、成功写 Accounts.addAccount/setSelectedAccount。
 */
class GclLoginDialog private constructor(
    private val activity: MainActivity,
    private val factory: AccountFactory<*>,
    private val onSuccess: () -> Unit
) : Dialog(activity) {

    companion object {
        /** 微软正版登录（设备码 + 浏览器授权） */
        fun microsoft(activity: MainActivity, onSuccess: () -> Unit = {}) {
            GclLoginDialog(activity, Accounts.FACTORY_MICROSOFT, onSuccess).show()
        }

        /** 外置登录（Authlib-Injector 验证服务器账号密码） */
        fun external(activity: MainActivity, onSuccess: () -> Unit = {}) {
            GclLoginDialog(activity, Accounts.FACTORY_AUTHLIB_INJECTOR, onSuccess).show()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val isMicrosoft = factory is MicrosoftAccountFactory
    private var loginTask: TaskExecutor? = null

    // 微软：授权页打开方式 / 进度行
    private var useExternalBrowser = false
    private var progressText: TextView? = null

    // 外置：验证服务器 / 输入框 / 链接行
    private var selectedServer: AuthlibInjectorServer? = null
    private var serverLabel: TextView? = null
    private var linksRow: LinearLayout? = null
    private var usernameEdit: EditText? = null
    private var passwordEdit: EditText? = null

    private var loginBtn: TextView? = null
    private var cancelBtn: TextView? = null

    private val deviceCodeListener = Consumer<OAuthServer.GrantDeviceCodeEvent> { event ->
        event?.let {
            handler.post {
                copyText(activity, it.userCode)
                showProgress(activity.getString(R.string.login_state_microsoft_wait_browser))
            }
        }
    }

    private val openBrowserListener = Consumer<OAuthServer.OpenBrowserEvent> { event ->
        if (useExternalBrowser) {
            openLink(activity, event.url)
        } else {
            openLinkWithBuiltinWebView(activity, event.url)
        }
    }

    private val progressCallback = AccountFactory.ProgressCallback { stageName ->
        Schedulers.androidUIThread().execute {
            progressText?.text = loginStageText(activity, stageName)
        }
    }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(false)
        val ctx = activity
        val pad = GclTheme.dp(ctx, 20)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.rounded(GclTheme.card(ctx), GclTheme.dp(ctx, 22).toFloat())
            setPadding(pad, GclTheme.dp(ctx, 18), pad, GclTheme.dp(ctx, 10))
        }
        // 标题
        col.addView(TextView(ctx).apply {
            text = if (isMicrosoft) "微软账户登录" else "外置登录（Authlib-Injector）"
            textSize = 18f
            typeface = GclTheme.typeface(700)
            setTextColor(GclTheme.label(ctx))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, GclTheme.dp(ctx, 10))
        })

        if (isMicrosoft) buildMicrosoft(col) else buildExternal(col)

        // 底部按钮行：取消 / 登录
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        cancelBtn = actionButton("取消") { onCancel() }
        loginBtn = actionButton(if (isMicrosoft) "开始登录" else "登录") { login() }
        row.addView(cancelBtn)
        row.addView(loginBtn)
        col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(col)
        setOnShowListener {
            window?.let { w ->
                val dm = activity.resources.displayMetrics
                w.setLayout((dm.widthPixels * 0.86f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
    }

    private fun actionButton(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        textSize = 16f
        typeface = GclTheme.typeface(600)
        setTextColor(GclTheme.PRIMARY)
        setPadding(GclTheme.dp(activity, 14), GclTheme.dp(activity, 12), GclTheme.dp(activity, 14), GclTheme.dp(activity, 12))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun body(ctx: MainActivity, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(GclTheme.secondary(ctx))
        gravity = Gravity.CENTER
        setLineSpacing(GclTheme.dp(ctx, 2).toFloat(), 1f)
        setPadding(0, 0, 0, GclTheme.dp(ctx, 10))
    }

    private fun editField(hint: String, password: Boolean = false): EditText = EditText(activity).apply {
        this.hint = hint
        textSize = 16f
        setTextColor(GclTheme.label(activity))
        setHintTextColor(GclTheme.tertiary(activity))
        background = GclTheme.rounded(GclTheme.cardHi(activity), GclTheme.dp(activity, 12).toFloat())
        setPadding(GclTheme.dp(activity, 14), GclTheme.dp(activity, 12), GclTheme.dp(activity, 14), GclTheme.dp(activity, 12))
        if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = GclTheme.dp(activity, 8)
        }
    }

    // ── 微软 ──
    private fun buildMicrosoft(col: LinearLayout) {
        col.addView(body(activity, "点「开始登录」后会在浏览器打开微软授权页完成正版验证；设备码会自动复制到剪贴板。"))
        val toggle = TextView(activity).apply {
            text = "授权页打开方式：内置浏览器（点此改用外部浏览器）"
            textSize = 13f
            setTextColor(GclTheme.secondary(activity))
            gravity = Gravity.CENTER
            setPadding(0, GclTheme.dp(activity, 2), 0, GclTheme.dp(activity, 10))
            isClickable = true
            setOnClickListener {
                useExternalBrowser = !useExternalBrowser
                text = if (useExternalBrowser) "授权页打开方式：外部浏览器（点此改回内置浏览器）"
                else "授权页打开方式：内置浏览器（点此改用外部浏览器）"
            }
        }
        col.addView(toggle)
        progressText = TextView(activity).apply {
            textSize = 13f
            setTextColor(GclTheme.PRIMARY)
            gravity = Gravity.CENTER
            setPadding(0, GclTheme.dp(activity, 4), 0, GclTheme.dp(activity, 10))
            visibility = View.GONE
        }
        col.addView(progressText)
        Accounts.OAUTH_CALLBACK.onGrantDeviceCode.register(deviceCodeListener)
        Accounts.OAUTH_CALLBACK.onOpenBrowser.register(openBrowserListener)
    }

    private fun showProgress(text: String) {
        progressText?.let {
            it.visibility = View.VISIBLE
            it.text = text
        }
    }

    private fun hideProgress() {
        progressText?.visibility = View.GONE
    }

    // ── 外置登录 ──
    private fun buildExternal(col: LinearLayout) {
        val servers = runCatching { config().authlibInjectorServers.orEmpty().toList() }.getOrNull().orEmpty()
        selectedServer = servers.firstOrNull()
        col.addView(body(activity, "使用第三方验证服务器（Authlib-Injector）账号登录。"))
        serverLabel = TextView(activity).apply {
            textSize = 15f
            typeface = GclTheme.typeface(600)
            setTextColor(GclTheme.PRIMARY)
            gravity = Gravity.CENTER
            setPadding(0, GclTheme.dp(activity, 2), 0, GclTheme.dp(activity, 10))
            isClickable = true
            setOnClickListener { openServerPicker() }
        }
        col.addView(serverLabel)
        linksRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        col.addView(linksRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = GclTheme.dp(activity, 8)
        })
        usernameEdit = editField("邮箱 / 用户名")
        passwordEdit = editField("密码", password = true)
        col.addView(usernameEdit)
        col.addView(passwordEdit)
        refreshServerUi()
    }

    private fun refreshServerUi() {
        val server = selectedServer
        serverLabel?.text = if (server == null) "验证服务器：未添加（点此添加）" else "验证服务器：${server.name ?: server.url}"
        val links = linksRow ?: return
        links.removeAllViews()
        if (server == null) return
        val map = runCatching { server.links }.getOrNull().orEmpty()
        listOf("homepage" to "打开服务器主页", "register" to "注册账号").forEach { (key, label) ->
            val url = map[key] ?: return@forEach
            links.addView(TextView(activity).apply {
                text = label
                textSize = 13f
                setTextColor(GclTheme.PRIMARY)
                setPadding(GclTheme.dp(activity, 10), GclTheme.dp(activity, 2), GclTheme.dp(activity, 10), GclTheme.dp(activity, 2))
                isClickable = true
                setOnClickListener { openLink(activity, url) }
            })
        }
    }

    private fun openServerPicker() {
        val servers = runCatching { config().authlibInjectorServers.orEmpty().toList() }.getOrNull().orEmpty()
        if (servers.isEmpty()) {
            addServer()
            return
        }
        val names = servers.map { it.name ?: it.url ?: "未命名服务器" } + "＋ 添加新的验证服务器"
        GclDialog.list(activity, "选择验证服务器", names, servers.indexOf(selectedServer)) { idx ->
            if (idx >= servers.size) {
                addServer()
            } else {
                selectedServer = servers[idx]
                refreshServerUi()
            }
        }
    }

    private fun addServer() {
        GclDialog.input(
            activity, "添加验证服务器",
            "输入服务器地址，例如 https://littleskin.cn/api/yggdrasil",
            "", ok = "下一步"
        ) { raw ->
            val url = raw.trim()
            if (url.isBlank()) return@input
            val d = GclDialog.progress(activity, "正在解析验证服务器", "请稍候…")
            Task.supplyAsync { AuthlibInjectorServer.locateServer(url) }
                .whenComplete(Schedulers.androidUIThread()) { server, err ->
                    d.dismiss()
                    if (err == null && server != null) {
                        runCatching {
                            if (!config().authlibInjectorServers.contains(server)) {
                                config().authlibInjectorServers.add(server)
                            }
                        }
                        selectedServer = server
                        refreshServerUi()
                    } else {
                        GclDialog.alert(activity, "添加失败",
                            "无法解析该验证服务器：${err?.message ?: "未知错误"}")
                    }
                }.start()
        }
    }

    // ── 登录 / 取消 ──
    private fun login() {
        val username: String?
        val password: String?
        val additionalData: Any?
        if (isMicrosoft) {
            username = null
            password = null
            additionalData = null
        } else {
            val u = usernameEdit?.text?.toString()?.trim().orEmpty()
            val p = passwordEdit?.text?.toString().orEmpty()
            if (u.isBlank() || p.isBlank()) {
                Toast.makeText(activity, "请填写用户名和密码", Toast.LENGTH_SHORT).show()
                return
            }
            val server = selectedServer
            if (server == null) {
                Toast.makeText(activity, "请先选择或添加外置验证服务器", Toast.LENGTH_SHORT).show()
                return
            }
            username = u
            password = p
            additionalData = server
        }
        loginBtn?.isEnabled = false
        if (!isMicrosoft) cancelBtn?.isEnabled = false
        if (isMicrosoft) showProgress(activity.getString(R.string.launch_state_logging_in))

        val selector = GclCharacterSelector(activity)
        loginTask = Task.supplyAsync {
            @Suppress("UNCHECKED_CAST")
            val account = factory.create(selector, username, password, progressCallback, additionalData) as Account
            account
        }.whenComplete(Schedulers.androidUIThread()) { account, exception ->
            loginBtn?.isEnabled = true
            cancelBtn?.isEnabled = true
            if (isMicrosoft) hideProgress()
            // 登录流程已终结（成功/失败/取消），通知内嵌登录页自行关闭
            runCatching { Accounts.OAUTH_CALLBACK.onLoginFinished.fireEvent(OAuthServer.LoginFinishedEvent(this)) }
            if (exception == null) {
                Accounts.addAccount(account)
                Accounts.setSelectedAccount(account)
                runCatching { UIManager.instance.accountUI.loadAccounts() }
                dismiss()
                runCatching { onSuccess() }
            } else if (exception is NoSelectedCharacterException || exception is CancellationException) {
                dismiss()
            } else {
                GclDialog.alert(activity, "登录失败", Accounts.localizeErrorMessage(activity, exception))
            }
        }.executor(true)
    }

    private fun onCancel() {
        loginTask?.let {
            OAuth.IS_CANCELED = true
            it.cancel()
        }
        dismiss()
    }

    private fun release() {
        if (isMicrosoft) {
            runCatching { Accounts.OAUTH_CALLBACK.onGrantDeviceCode.unregister(deviceCodeListener) }
            runCatching { Accounts.OAUTH_CALLBACK.onOpenBrowser.unregister(openBrowserListener) }
        }
    }

    override fun dismiss() {
        release()
        super.dismiss()
    }
}

/**
 * 多角色账户登录时的角色选择弹窗（深色 Gcl 样式）。
 * select() 在后台登录线程阻塞等待，直到用户在弹窗里点选角色或取消。
 */
private class GclCharacterSelector(private val activity: Activity) : CharacterSelector {

    private val handler = Handler(Looper.getMainLooper())
    private val latch = CountDownLatch(1)
    @Volatile
    private var selected: GameProfile? = null

    override fun select(service: YggdrasilService, names: List<GameProfile>): GameProfile {
        handler.post {
            val ctx = activity
            val d = Dialog(ctx)
            d.requestWindowFeature(Window.FEATURE_NO_TITLE)
            d.setCancelable(false)
            // GV1.0.2 修复：去掉默认白色窗口背景，避免圆角四角露白
            d.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            d.window?.setDimAmount(0.55f)
            val pad = GclTheme.dp(ctx, 20)
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = GclTheme.rounded(GclTheme.card(ctx), GclTheme.dp(ctx, 22).toFloat())
                setPadding(pad, GclTheme.dp(ctx, 18), pad, GclTheme.dp(ctx, 10))
            }
            col.addView(TextView(ctx).apply {
                text = "选择角色"
                textSize = 18f
                typeface = GclTheme.typeface(700)
                setTextColor(GclTheme.label(ctx))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, GclTheme.dp(ctx, 10))
            })
            names.forEach { profile ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = GclTheme.dp(ctx, 54)
                    isClickable = true
                    setPadding(0, GclTheme.dp(ctx, 6), 0, GclTheme.dp(ctx, 6))
                    setOnClickListener {
                        selected = profile
                        d.dismiss()
                        latch.countDown()
                    }
                }
                row.addView(GclKit.accountAvatar(ctx, profile.name, 34))
                row.addView(GclKit.text(ctx, profile.name ?: "未命名", 16f, GclTheme.label(ctx), 500).apply {
                    setPadding(GclTheme.dp(ctx, 12), 0, 0, 0)
                })
                col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            col.addView(TextView(ctx).apply {
                text = "取消"
                textSize = 16f
                typeface = GclTheme.typeface(600)
                setTextColor(GclTheme.PRIMARY)
                gravity = Gravity.END
                setPadding(GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 10), GclTheme.dp(ctx, 14), GclTheme.dp(ctx, 10))
                isClickable = true
                setOnClickListener {
                    d.dismiss()
                    latch.countDown()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            d.setContentView(col)
            d.setOnShowListener {
                d.window?.setLayout((activity.resources.displayMetrics.widthPixels * 0.8f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            d.show()
        }
        try {
            latch.await()
            return selected ?: throw NoSelectedCharacterException()
        } catch (e: InterruptedException) {
            throw NoSelectedCharacterException()
        }
    }
}

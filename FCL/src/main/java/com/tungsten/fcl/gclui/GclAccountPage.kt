package com.tungsten.fcl.gclui

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.ui.account.CreateAccountDialog
import java.util.UUID

/**
 * 账户推入页（v17 #accountPage）：当前账户卡、账户列表（点选切换）、添加账户（离线页内创建 / 微软 / 外置登录）。
 * GV1.0.1 旧页清零：不再跳旧 FCL AccountUI（白底 Material 页）；离线账户在页内用深色输入框直接创建，
 * 微软 / 外置登录复用既有登录对话框（CreateAccountDialog）完成真实认证。
 */
class GclAccountPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun rebuild() {
        GclRouter.clearPush()
        GclRouter.push(GclAccountPage(activity))
    }

    private fun typeOf(acc: com.tungsten.fclcore.auth.Account?): String = when (acc?.javaClass?.simpleName) {
        "MicrosoftAccount" -> "微软账户 · 正版登录"
        "OfflineAccount" -> "离线账户"
        "AuthlibInjectorAccount" -> "外置登录（Authlib-Injector）"
        else -> "未登录账户"
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val all = runCatching { Accounts.getAccounts().toList() }.getOrNull().orEmpty()
        val acc = runCatching { Accounts.getSelectedAccount() }.getOrNull()
        val accName = acc?.username ?: "未登录"

        // 账户卡
        val g0 = GclKit.group(c).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(2), dp(16), 0)
            }
        }
        val pr = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        pr.addView(GclKit.accountAvatar(c, accName, 60))
        val nt = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        nt.addView(GclKit.text(c, accName, 22f, GclTheme.label(c), 600))
        nt.addView(GclKit.text(c, typeOf(acc), 13.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        pr.addView(nt)
        g0.addView(pr)
        col.addView(g0)

        // 已有账户：点选切换
        if (all.isNotEmpty()) {
            col.addView(gf("账户列表（点选切换）"))
            val gList = grp()
            all.forEachIndexed { i, a ->
                if (i > 0) gList.addView(GclKit.divider(c, 58))
                val on = acc != null && a.uuid == acc.uuid
                val row = LinearLayout(c).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(56)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    isClickable = true
                    setOnClickListener {
                        runCatching { Accounts.setSelectedAccount(a) }
                            .onSuccess { GclRouter.toast("已切换到「${a.username}」") }
                            .onFailure { GclRouter.toast("切换失败：${it.message}") }
                        rebuild()
                    }
                }
                row.addView(GclKit.accountAvatar(c, a.username, 34))
                val tx = LinearLayout(c).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(dp(12), 0, 0, 0)
                }
                tx.addView(GclKit.text(c, a.username ?: "未命名", 17f, GclTheme.label(c), if (on) 600 else 400))
                tx.addView(GclKit.text(c, typeOf(a), 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
                row.addView(tx)
                if (on) row.addView(GclKit.icon(c, R.drawable.ic_gcl_check, 20, GclTheme.PRIMARY))
                gList.addView(row)
            }
            col.addView(gList)
        }

        // 添加账户
        col.addView(gf("添加账户"))
        val g1 = grp()
        g1.addView(accountRow("离线账户", "输入一个名字即可离线游玩", R.drawable.ic_gcl_user, GclTheme.PRIMARY) { addOffline() })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(accountRow("微软账户", "正版登录（浏览器授权）", R.drawable.ic_gcl_globe, GclTheme.blue(c)) {
            runCatching { CreateAccountDialog(c, Accounts.FACTORY_MICROSOFT).show() }
                .onFailure { GclRouter.toast("无法打开微软登录：${it.message}") }
        })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(accountRow("外置登录（Authlib-Injector）", "第三方验证服务器账号", R.drawable.ic_gcl_shield, GclTheme.teal()) {
            runCatching { CreateAccountDialog(c, Accounts.FACTORY_AUTHLIB_INJECTOR).show() }
                .onFailure { GclRouter.toast("无法打开外置登录：${it.message}") }
        })
        col.addView(g1)

        col.addView(GclKit.footnote(c, "账户令牌只保存在本机，不随实例或日志导出。离线账户可在上方输入名字直接创建并选中。", 14))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("账户", "返回", col)
    }

    private fun addOffline() {
        GclDialog.input(c, "添加离线账户", "3–16 位字母、数字或下划线", "", ok = "创建并选中") { raw ->
            val name = raw.trim()
            if (!Regex("^[A-Za-z0-9_]{3,16}$").matches(name)) {
                GclRouter.toast("名字需为 3–16 位字母、数字或下划线")
                return@input
            }
            runCatching {
                val uuid = com.tungsten.fclcore.auth.offline.OfflineAccountFactory.getUUIDFromUserName(name)
                val acc = Accounts.FACTORY_OFFLINE.create(name, uuid)
                Accounts.addAccount(acc)
                Accounts.setSelectedAccount(acc)
            }.onSuccess {
                GclRouter.toast("已创建并选中离线账户「$name」")
                rebuild()
            }.onFailure {
                GclRouter.toast("创建失败：${it.message}")
            }
        }
    }

    private fun gf(text: String): TextView = GclKit.text(c, text, 13f, GclTheme.secondary(c)).apply {
        setPadding(dp(32), dp(22), dp(20), dp(7))
    }

    private fun grp(): LinearLayout = GclKit.group(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), 0)
        }
    }

    private fun accountRow(label: String, sub: String, iconRes: Int, bg: Int, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            setOnClickListener { onClick() }
        }
        row.addView(GclKit.setIcon(c, iconRes, bg, Color.WHITE))
        val tx = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(12), 0, 0, 0)
        }
        tx.addView(GclKit.text(c, label, 17f, GclTheme.label(c), 400))
        tx.addView(GclKit.text(c, sub, 13f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        row.addView(tx)
        return row
    }
}

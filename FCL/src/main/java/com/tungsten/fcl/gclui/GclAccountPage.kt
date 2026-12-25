package com.tungsten.fcl.gclui

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Accounts

/**
 * 账户推入页（v17 #accountPage）：当前选中账户卡、登录方式（微软 / 离线 / 外置登录）与操作。
 * 登录、切换与退出均进入 FCL 原生账户页完成真实流程。
 */
class GclAccountPage(activity: MainActivity) : GclPushPage(activity) {

    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    private fun toNativeAccounts() {
        GclRouter.clearPush()
        activity.openAccount()
    }

    private fun typeKey(): String {
        val acc = runCatching { Accounts.getSelectedAccount() }.getOrNull() ?: return ""
        return when (acc.javaClass.simpleName) {
            "MicrosoftAccount" -> "ms"
            "OfflineAccount" -> "off"
            "AuthlibInjectorAccount" -> "authlib"
            else -> ""
        }
    }

    override fun createView(): View {
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val acc = runCatching { Accounts.getSelectedAccount() }.getOrNull()
        val key = typeKey()
        val accName = acc?.username ?: "未登录"
        val accSub = when (key) {
            "ms" -> "微软账户 · 正版登录"
            "off" -> "离线账户"
            "authlib" -> "外置登录（Authlib-Injector）"
            else -> "未登录账户 · 点击下方登录方式开始"
        }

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
        pr.addView(ImageView(c).apply {
            setImageResource(R.drawable.gcl_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GclTheme.rounded(0xFFFFFFFF.toInt(), dp(15).toFloat())
        }, LinearLayout.LayoutParams(dp(60), dp(60)))
        val nt = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        nt.addView(GclKit.text(c, accName, 22f, GclTheme.label(c), 600))
        nt.addView(GclKit.text(c, accSub, 13.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(2), 0, 0) })
        pr.addView(nt)
        g0.addView(pr)
        col.addView(g0)

        // 登录方式
        col.addView(gf("登录方式"))
        val g1 = grp()
        g1.addView(typeRow("微软账户", R.drawable.ic_gcl_user, "ms", key) { toNativeAccounts() })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(typeRow("离线账户", R.drawable.ic_gcl_user, "off", key) { toNativeAccounts() })
        g1.addView(GclKit.divider(c, 58))
        g1.addView(typeRow("外置登录（Authlib-Injector）", R.drawable.ic_gcl_gear, "authlib", key) { toNativeAccounts() })
        col.addView(g1)

        // 操作
        col.addView(gf("操作"))
        val g2 = grp()
        g2.addView(GclKit.row(c, "切换账户", null, chevron = true, minHeightDp = 50) { toNativeAccounts() })
        g2.addView(GclKit.divider(c, 16))
        g2.addView(GclKit.row(c, "退出登录", null, chevron = true, titleColor = GclTheme.red(), minHeightDp = 50) { toNativeAccounts() })
        col.addView(g2)
        col.addView(GclKit.footnote(c, "账户令牌只保存在本机，不随实例或日志导出。", 14))
        col.addView(View(c), LinearLayout.LayoutParams(1, dp(40)))
        return frameWithHeader("账户", "我的", col)
    }

    private fun gf(text: String): TextView = GclKit.text(c, text, 13f, GclTheme.secondary(c)).apply {
        setPadding(dp(32), dp(22), dp(20), dp(7))
    }

    private fun grp(): LinearLayout = GclKit.group(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), 0)
        }
    }

    private fun typeRow(label: String, iconRes: Int, key: String, active: String, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            setOnClickListener { onClick() }
        }
        val on = key == active
        val bg = when {
            on && key == "ms" -> GclTheme.PRIMARY
            on -> GclTheme.PRIMARY
            key == "authlib" -> 0xFF3A3A3C.toInt()
            else -> GclTheme.iconBg2()
        }
        val tint = if (on) GclTheme.ON_PRIMARY else Color.WHITE
        row.addView(GclKit.setIcon(c, iconRes, bg, tint))
        row.addView(GclKit.text(c, label, 17f, GclTheme.label(c), 400).apply {
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val tick = GclKit.icon(c, R.drawable.ic_gcl_check, 20, GclTheme.PRIMARY)
        tick.alpha = if (on) 1f else 0f
        row.addView(tick)
        return row
    }
}
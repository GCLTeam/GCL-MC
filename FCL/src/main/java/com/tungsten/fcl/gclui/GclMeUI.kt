package com.tungsten.fcl.gclui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.activity.PatchActivity
import com.tungsten.fcl.activity.RuntimeActivity
import com.tungsten.fcl.game.TexturesLoader
import com.tungsten.fcl.setting.Accounts
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fclcore.auth.Account
import com.tungsten.fclcore.auth.yggdrasil.TextureModel
import com.tungsten.fclcore.fakefx.beans.InvalidationListener
import com.tungsten.fcllibrary.component.ui.FCLCommonUI
import com.tungsten.fcllibrary.component.view.FCLImageView

/**
 * 我的页面（iOS 设置风格 Inset Grouped）：账号卡 + 内容与游戏 + 运行体验 + 偏好设置。
 * 所有入口均为真实页面，关于 GCL 进入设置壳内的完整关于页。
 */
class GclMeUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var avatar: FCLImageView
    private lateinit var accountName: TextView
    private lateinit var accountSub: TextView
    private lateinit var firstCard: View
    private lateinit var groups: MutableList<View>
    private var accountListener: InvalidationListener? = null
    private var revealed = false

    private val c: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity
    private fun dp(v: Int): Int = GclTheme.dp(c, v)
    private fun dpf(v: Float): Float = GclTheme.dp(c, v)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        groups = mutableListOf()
        build()
        bindAccount()
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (!revealed) {
                    revealed = true
                    groups.forEachIndexed { i, view -> GclMotion.springIn(view, 40L + i * 55L, 18f) }
                }
            }
            override fun onViewDetachedFromWindow(v: View) {}
        })
        if (root.isAttachedToWindow && !revealed) {
            revealed = true
            groups.forEachIndexed { i, view -> GclMotion.springIn(view, 40L + i * 55L, 18f) }
        }
    }

    private fun build() {
        val scroll = ScrollView(c).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        col.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_me_title), 34f, GclTheme.label(c), 800)
            letterSpacing = -0.02f
            setPadding(dp(20), dp(18), dp(20), 0)
        })

        // 账号卡
        firstCard = buildAccountCard().apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), dp(16), dp(16), 0)
            }
        }
        col.addView(firstCard)
        groups.add(firstCard)

        // 内容与游戏
        col.addView(sectionTitle(c.getString(R.string.gcl_me_content)))
        val g1 = grouped().apply {
            addRow(R.drawable.ic_gcl_download, GclTheme.blue(c), c.getString(R.string.gcl_me_downloads), c.getString(R.string.gcl_me_downloads_sub)) {
                main?.openDownloadPanel()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_versions, GclTheme.purple(), c.getString(R.string.gcl_me_versions), c.getString(R.string.gcl_me_versions_sub)) {
                val profile = Profiles.getSelectedProfile()
                val id = profile?.selectedVersion
                if (id != null) main?.openManage(id, 0) else main?.openVersions()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_gear, GclTheme.secondary(c), c.getString(R.string.gcl_home_runtime), c.getString(R.string.gcl_home_runtime_sub)) {
                c.startActivity(Intent(c, RuntimeActivity::class.java))
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_shield, GclTheme.orange(), c.getString(R.string.gcl_me_patch), c.getString(R.string.gcl_me_patch_sub)) {
                c.startActivity(Intent(c, PatchActivity::class.java))
            }
        }.apply { layoutParams = groupLp() }
        col.addView(g1); groups.add(g1)

        // GCL 1.6 外观与工具
        col.addView(sectionTitle("外观与工具"))
        val g16 = grouped().apply {
            addRow(R.drawable.ic_gcl_cube, GclTheme.purple(), "外观与贴图", "皮肤、图腾、披风、鞘翅、潜影盒") {
                main?.openLook()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_versions, GclTheme.blue(c), "版本与模组", "版本别名、四加载器识别、模组生成") {
                main?.openExtras()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_download, GclTheme.green(), "全版本列表", "《我的世界》全量版本，搜索与安装") {
                main?.openVanilla()
            }
        }.apply { layoutParams = groupLp() }
        col.addView(g16); groups.add(g16)

        // 运行体验
        col.addView(sectionTitle(c.getString(R.string.gcl_me_experience)))
        val g2 = grouped().apply {
            addRow(R.drawable.ic_gcl_play, GclTheme.green(), c.getString(R.string.gcl_me_controller), c.getString(R.string.gcl_me_controller_sub)) {
                main?.openController()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.ic_gcl_globe, GclTheme.teal(), c.getString(R.string.gcl_me_multiplayer), c.getString(R.string.gcl_me_multiplayer_sub)) {
                main?.openMultiplayer()
            }
        }.apply { layoutParams = groupLp() }
        col.addView(g2); groups.add(g2)

        // 偏好设置
        col.addView(sectionTitle(c.getString(R.string.gcl_me_preferences)))
        val g3 = grouped().apply {
            addRow(R.drawable.ic_gcl_gear, GclTheme.secondary(c), c.getString(R.string.gcl_me_settings), "主页、悬浮球、文件夹与工具") {
                main?.openSettingsV17()
            }
            addView(GclUi.dividerInset(c, 56))
            addRow(R.drawable.gcl_icon, 0, c.getString(R.string.gcl_me_about), c.getString(R.string.gcl_me_about_sub), isImage = true) {
                main?.openAbout()
            }
        }.apply { layoutParams = groupLp() }
        col.addView(g3); groups.add(g3)

        col.addView(TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_me_footer), 11.5f, GclTheme.tertiary(c), 400)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(24), dp(16), dp(118))
        })
    }

    private fun groupLp() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(dp(16), dp(8), dp(16), 0)
    }

    private fun sectionTitle(text: String) = TextView(c).apply {
        GclTheme.setText(this, text, 13f, GclTheme.secondary(c), 500)
        setPadding(dp(32), dp(24), dp(20), 0)
    }

    private fun grouped() = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = GclTheme.groupedBg(c, 24f)
        clipToOutline = true
    }

    private fun buildAccountCard(): View {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GclTheme.groupedBg(c, 24f)
            clipToOutline = true
            setPadding(dp(16), dp(16), dp(14), dp(16))
            isClickable = true
        }
        avatar = FCLImageView(c).apply {
            clipToOutline = true
            background = GclTheme.roundedStroke(GclTheme.cardHi(c), GclTheme.stroke(c), dp(1), dpf(29f))
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(58))
        }
        card.addView(avatar)
        val texts = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14); marginEnd = dp(8)
            }
        }
        accountName = TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_me_not_logged), 19f, GclTheme.label(c), 700)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        texts.addView(accountName)
        accountSub = TextView(c).apply {
            GclTheme.setText(this, c.getString(R.string.gcl_me_account), 13f, GclTheme.secondary(c), 400)
            setPadding(0, dp(4), 0, 0)
        }
        texts.addView(accountSub)
        card.addView(texts)
        card.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, GclTheme.tertiary(c))
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
        })
        GclMotion.press(card)
        GclMotion.tap(card) { main?.openAccount() }
        return card
    }

    private fun LinearLayout.addRow(iconRes: Int, tint: Int, title: String, sub: String?, isImage: Boolean = false, onClick: () -> Unit) {
        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(12), dp(11))
            isClickable = true
        }
        val icon = ImageView(c).apply {
            if (isImage) {
                setImageResource(iconRes)
                background = null
                clipToOutline = true
            } else {
                background = GclTheme.rounded(tint, dpf(7f))
                setImageResource(iconRes)
                GclTheme.tintIcon(this, Color.WHITE)
                val p = dp(6)
                setPadding(p, p, p, p)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(30), dp(30)).apply {
        })
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        col.addView(GclUi.text(c, title, 16f, GclTheme.label(c)).apply { typeface = GclTheme.typeface(500) })
        if (sub != null) {
            col.addView(GclUi.text(c, sub, 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        }
        row.addView(col)
        row.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, GclTheme.tertiary(c))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15))
        })
        GclMotion.press(row)
        GclMotion.tap(row) { onClick() }
        addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun bindAccount() {
        val listener = InvalidationListener { refreshAccount() }
        accountListener = listener
        Accounts.selectedAccountProperty().addListener(listener)
        refreshAccount()
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshAccount() {
        val account: Account? = Accounts.getSelectedAccount()
        val size = dp(58)
        avatar.imageProperty().unbind()
        if (account == null) {
            avatar.setImageDrawable(
                TexturesLoader.toAvatar(TexturesLoader.getDefaultSkin(TextureModel.ALEX).image(), size).toDrawable(c.resources)
            )
            accountName.text = c.getString(R.string.gcl_me_not_logged)
            accountSub.text = c.getString(R.string.gcl_me_account)
        } else {
            avatar.imageProperty().bind(TexturesLoader.avatarBinding(account, size))
            accountName.text = account.username
            accountSub.text = account.javaClass.simpleName.removeSuffix("Account").ifEmpty { c.getString(R.string.gcl_me_account) }
        }
    }
}

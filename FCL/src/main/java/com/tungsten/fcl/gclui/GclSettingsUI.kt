package com.tungsten.fcl.gclui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.tungsten.fcl.R
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fcl.setting.Profiles
import com.tungsten.fcllibrary.component.ui.FCLCommonUI

/**
 * GCL 1.7.0「设置」主页：把 1.6 散落在「我的」页的工具项收进设置分组，并加搜索。
 * 分组：主页（卡片直开游戏 / 永远最新版本存档）、悬浮球、文件夹与工具、系统。
 */
class GclSettingsUI(context: Context, id: Int) : FCLCommonUI(context, id) {
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private var query = ""

    private val c: Context get() = getContext()
    private val main: MainActivity? get() = getActivity() as? MainActivity
    private fun dp(v: Int): Int = GclTheme.dp(c, v)

    override fun onCreate() {
        super.onCreate()
        root = contentView as FrameLayout
        root.removeAllViews()
        root.setBackgroundColor(Color.TRANSPARENT)
        val scroll = ScrollView(c).apply {
            isFillViewport = true; clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false
        }
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        GclUi.fitSystemBars(scroll, col, 96)
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val top = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), 0)
        }
        top.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            scaleX = -1f
            GclTheme.tintIcon(this, GclTheme.secondary(c))
            setOnClickListener { if (!GclRouter.pop()) main?.openTab(3) }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(6) }
        })
        top.addView(GclUi.text(c, "设置", 32f, GclTheme.label(c), true))
        col.addView(top)

        val search = EditText(c).apply {
            hint = "搜索设置"
            GclUi.searchIme(this)
            setSingleLine(true); textSize = 14f
            background = GclTheme.rounded(GclTheme.cardHi(c), dp(12).toFloat())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString()?.trim().orEmpty(); render()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        col.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), dp(14), dp(16), 0)
        })

        content = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(112)) }
        col.addView(content)
        render()
    }

    private fun section(title: String): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(GclUi.text(c, title, 13f, GclTheme.secondary(c), true).apply { setPadding(dp(32), dp(20), dp(20), dp(6)) })
        }

    private fun group(vararg rows: View): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = GclTheme.groupedBg(c, 22f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(16), 0, dp(16), 0)
            }
            rows.forEachIndexed { i, v ->
                if (i > 0) addView(GclUi.dividerInset(c, 56))
                addView(v)
            }
        }

    private fun match(vararg keys: String): Boolean =
        query.isEmpty() || keys.any { it.contains(query, true) }

    private fun row(iconRes: Int, tint: Int, title: String, sub: String?, onClick: (() -> Unit)? = null): LinearLayout {
        val r = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(12), dp(11))
            if (onClick != null) {
                isClickable = true
                GclMotion.press(this)
                GclMotion.tap(this) { onClick() }
            }
        }
        r.addView(ImageView(c).apply {
            background = GclTheme.rounded(tint, dp(7).toFloat())
            setImageResource(iconRes)
            GclTheme.tintIcon(this, Color.WHITE)
            val p = dp(6); setPadding(p, p, p, p)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(30), dp(30)))
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        col.addView(GclUi.text(c, title, 16f, GclTheme.label(c)).apply { typeface = GclTheme.typeface(500) })
        if (!sub.isNullOrBlank()) col.addView(GclUi.text(c, sub, 12.5f, GclTheme.secondary(c)).apply { setPadding(0, dp(3), 0, 0) })
        r.addView(col)
        if (onClick != null) r.addView(ImageView(c).apply {
            setImageResource(R.drawable.ic_gcl_chevron)
            GclTheme.tintIcon(this, GclTheme.tertiary(c))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15))
        })
        return r
    }

    private fun switchRow(iconRes: Int, tint: Int, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val r = row(iconRes, tint, title, sub)
        val sw = Switch(c).apply {
            this.isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        r.addView(sw)
        GclMotion.tap(r) { sw.isChecked = !sw.isChecked }
        return r
    }

    private fun render() {
        content.removeAllViews()
        // 主页
        if (match("主页", "卡片", "直开", "自动滚动", "永远最新", "最新版本存档", "迁移")) {
            val targetSub = GclV17.latestInstance(c)?.let { id ->
                val mc = GclV17.latestReleaseFromCache(c)
                "当前目标：$id" + if (mc != null) " · 最新正式版 $mc" else ""
            } ?: "未选定（选一个实例，新版正式版发布时提示迁移）"
            content.addView(section("主页"))
            content.addView(group(
                switchRow(R.drawable.ic_gcl_play, GclTheme.green(), "卡片直开游戏", "点主页顶部卡片直接启动并加载最近存档", GclV17.homeCardLaunch(c)) { on ->
                    GclV17.setHomeCardLaunch(c, on)
                },
                row(R.drawable.ic_gcl_download, GclTheme.blue(c), "永远最新版本存档", targetSub) { pickLatestInstance() }
            ))
        }
        // 悬浮球
        if (match("悬浮球", "小地图", "区块", "悬浮")) {
            val mode = GclV17.ballMode(c)
            val title = when (mode) {
                GclV17.BallMode.ON -> "已开启"
                GclV17.BallMode.OFF -> "已关闭"
                GclV17.BallMode.ASK -> "首次启动时询问"
            }
            content.addView(section("悬浮球"))
            content.addView(group(
                row(R.drawable.ic_gcl_cube, GclTheme.teal(), "悬浮球", "当前：$title · 存档状态、区块小地图、启动状态、内存", onClick = { pickBallMode() })
            ))
        }
        // 文件夹与工具
        if (match("文件夹", "备注", "外观", "贴图", "版本", "模组", "全版本", "工具")) {
            content.addView(section("文件夹与工具"))
            content.addView(group(
                row(R.drawable.ic_gcl_versions, GclTheme.orange(), "文件夹管理", "可改 / 有风险 / 勿动，备注与改名") { main?.openFolders() },
                row(R.drawable.ic_gcl_cube, GclTheme.purple(), "外观与贴图", "皮肤、图腾、披风、鞘翅、潜影盒") { main?.openLook() },
                row(R.drawable.ic_gcl_versions, GclTheme.blue(c), "版本与模组", "版本别名、加载器识别、模组生成") { main?.openExtras() },
                row(R.drawable.ic_gcl_download, GclTheme.green(), "全版本列表", "《我的世界》全量版本，搜索与安装") { main?.openVanilla() }
            ))
        }
        // 系统
        if (match("系统", "更多", "关于", "运行环境", "内存", "Java", "渲染器", "账户", "账号")) {
            content.addView(section("系统"))
            content.addView(group(
                row(R.drawable.ic_gcl_gear, GclTheme.secondary(c), "更多系统设置", "运行环境、内存、渲染器与账户") { main?.openSettings() },
                row(R.drawable.ic_gcl_download, GclTheme.green(), "导出配置", "把 GCL 配置与别名、文件夹备注打包到 gcl/backup") {
                    val f = runCatching { GclV16.exportConfig(c) }.getOrNull()
                    Toast.makeText(c, if (f != null) "已导出：${f.name}" else "导出失败", Toast.LENGTH_LONG).show()
                },
                row(R.drawable.ic_gcl_versions, GclTheme.teal(), "导入配置", "从最近一份备份恢复 GCL 配置") {
                    Toast.makeText(c, GclV16.importConfig(c), Toast.LENGTH_LONG).show()
                }
            ))
        }
        if (content.childCount == 0) {
            content.addView(GclUi.text(c, "没有匹配的设置项。", 14f, GclTheme.secondary(c)).apply { setPadding(dp(24), dp(24), dp(24), 0) })
        }
    }

    private fun pickLatestInstance() {
        val ids = GclV17.instances(c).map { it.id }
        val items = ArrayList<String>()
        items.add("不选定（关闭提醒）")
        items.addAll(ids)
        AlertDialog.Builder(c)
            .setTitle("永远最新版本存档 · 选择实例")
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    GclV17.setLatestInstance(c, null)
                    Toast.makeText(c, "已关闭「永远最新版本存档」", Toast.LENGTH_SHORT).show()
                } else {
                    val id = ids[which - 1]
                    GclV17.setLatestInstance(c, id)
                    Toast.makeText(c, "已选定：$id", Toast.LENGTH_SHORT).show()
                }
                render()
            }
            .show()
    }

    private fun pickBallMode() {
        val modes = arrayOf(
            GclV17.BallMode.ASK to "首次启动时询问",
            GclV17.BallMode.ON to "开启悬浮球",
            GclV17.BallMode.OFF to "关闭悬浮球"
        )
        AlertDialog.Builder(c)
            .setTitle("悬浮球")
            .setItems(modes.map { it.second }.toTypedArray()) { _, which ->
                val m = modes[which].first
                GclV17.setBallMode(c, m)
                if (m == GclV17.BallMode.ON) GclFloatingBall.show(c) else GclFloatingBall.hide(c)
                render()
            }
            .show()
    }
}
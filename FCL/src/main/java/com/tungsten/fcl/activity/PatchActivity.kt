package com.tungsten.fcl.activity

import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.tungsten.fcl.R
import com.tungsten.fcl.gclui.GclTheme
import com.tungsten.fcl.gclui.GclUi
import com.tungsten.fcl.patch.PatchManager
import com.tungsten.fcl.util.CrashGuard
import com.tungsten.fcllibrary.component.FCLActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 补丁中心（GCL 1.3.0）：拉取线上清单 → Ed25519 验签 → 展示可安装补丁 →
 * 安装/更新/卸载走 PatchManager 事务（下载到暂存区 → SHA-256 校验 → 备份旧版 → 提交 → 复核 → 失败回滚）。
 * 安全模式生效时页面顶部给出提示并禁用安装按钮。
 */
class PatchActivity : FCLActivity() {

    private lateinit var titleView: TextView
    private lateinit var subtitle: TextView
    private lateinit var statusCard: View
    private lateinit var statusText: TextView
    private lateinit var listView: LinearLayout
    private lateinit var note: TextView
    private lateinit var refresh: TextView
    private var manifest: PatchManager.Manifest? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patch)
        GclTheme.applySystemBars(window, this)
        titleView = findViewById(R.id.patch_title)
        subtitle = findViewById(R.id.patch_subtitle)
        statusCard = findViewById(R.id.patch_status_card)
        statusText = findViewById(R.id.patch_status)
        listView = findViewById(R.id.patch_list)
        note = findViewById(R.id.patch_note)
        refresh = findViewById(R.id.patch_refresh)

        titleView.setTextColor(GclTheme.label(this@PatchActivity))
        subtitle.setTextColor(GclTheme.secondary(this@PatchActivity))
        note.setTextColor(GclTheme.secondary(this@PatchActivity))
        statusCard.background = GclTheme.cardBg(this, 18f)
        statusText.setTextColor(GclTheme.secondary(this@PatchActivity))
        refresh.setTextColor(GclTheme.blue(this))
        refresh.background = GclTheme.roundedStroke(
            GclTheme.withAlpha(GclTheme.blue(this), 0x22), GclTheme.withAlpha(GclTheme.blue(this), 0x66),
            GclTheme.dp(this, 1), GclTheme.dp(this, 14f)
        )
        val back = findViewById<ImageView>(R.id.patch_back)
        back.imageTintList = android.content.res.ColorStateList.valueOf(GclTheme.label(this@PatchActivity))
        back.setOnClickListener { finish() }
        refresh.setOnClickListener { loadManifest() }

        loadManifest()
    }

    private fun setStatus(text: String, color: Int = GclTheme.secondary(this@PatchActivity)) {
        statusText.text = text
        statusText.setTextColor(color)
    }

    private fun loadManifest() {
        if (busy) return
        busy = true
        refresh.isEnabled = false
        setStatus(getString(R.string.gcl_patch_verifying))
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { PatchManager.fetchManifest() } }
            busy = false
            refresh.isEnabled = true
            result.onSuccess { m ->
                manifest = m
                val safe = CrashGuard.isSafeMode(this@PatchActivity)
                val text = getString(R.string.gcl_patch_verified, m.patches.size, m.issuedAt) +
                        if (safe) "\n" + getString(R.string.gcl_patch_safe_mode) else ""
                setStatus(text, if (safe) GclTheme.secondary(this@PatchActivity) else GclTheme.label(this@PatchActivity))
                render()
            }.onFailure { e ->
                setStatus(getString(R.string.gcl_patch_manifest_fail, e.message ?: e.javaClass.simpleName), GclTheme.red())
                listView.removeAllViews()
            }
        }
    }

    private fun render() {
        val m = manifest ?: return
        listView.removeAllViews()
        val c = this
        val states = PatchManager.states(c, m)
        if (states.isEmpty()) {
            val empty = GclUi.text(c, getString(R.string.gcl_patch_empty), 14f, GclTheme.secondary(c))
            empty.gravity = Gravity.CENTER
            empty.setPadding(0, GclTheme.dp(c, 24), 0, GclTheme.dp(c, 24))
            listView.addView(empty, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return
        }
        val safe = CrashGuard.isSafeMode(c)
        states.forEachIndexed { index, state ->
            val p = state.entry
            val card = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                background = GclTheme.cardBg(c, 20f)
                setPadding(GclTheme.dp(c, 14), GclTheme.dp(c, 14), GclTheme.dp(c, 14), GclTheme.dp(c, 14))
            }
            val top = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tint = when (p.type) {
                "resource" -> GclTheme.purple()
                "hotfix" -> GclTheme.blue(c)
                else -> GclTheme.teal()
            }
            val tile = ImageView(c).apply {
                setBackground(GclTheme.iconTile(c, tint, 40, 12f))
                setImageResource(R.drawable.ic_gcl_shield)
                GclTheme.tintIcon(this, Color.WHITE)
                val pad = GclTheme.dp(c, 9)
                setPadding(pad, pad, pad, pad)
            }
            top.addView(tile, LinearLayout.LayoutParams(GclTheme.dp(c, 40), GclTheme.dp(c, 40)))
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = GclTheme.dp(c, 12)
                }
            }
            col.addView(GclUi.text(c, p.name, 16f, GclTheme.label(c), true))
            val meta = "${p.version} · ${p.type} · ${GclUi.formatBytes(p.files.sumOf { it.size.coerceAtLeast(0) })}"
            col.addView(GclUi.text(c, meta, 12f, GclTheme.secondary(c)).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 3)
                }
            })
            top.addView(col)
            card.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            val desc = GclUi.text(c, p.description, 13f, GclTheme.secondary(c)).apply {
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(GclTheme.dp(c, 2).toFloat(), 1f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 10)
                }
            }
            card.addView(desc)

            val stateText = when {
                state.corrupt -> getString(R.string.gcl_patch_corrupt)
                state.isInstalled -> getString(R.string.gcl_patch_installed) + " · " + state.installed!!.version
                else -> null
            }
            if (stateText != null) {
                val tv = GclUi.text(c, stateText, 12f, if (state.corrupt) GclTheme.red() else GclTheme.label(c))
                tv.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 8)
                }
                card.addView(tv)
            }

            val actions = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = GclTheme.dp(c, 10)
                }
            }
            if (!(state.isInstalled && !state.hasUpdate)) {
                val label = if (state.isInstalled) R.string.gcl_patch_update else R.string.gcl_patch_install
                val install = GclUi.pillTag(c, getString(label), if (safe) GclTheme.tertiary(c) else GclTheme.blue(c))
                install.isEnabled = !safe
                install.setOnClickListener { if (!safe) doInstall(p) }
                actions.addView(install)
            }
            if (state.installed != null) {
                val uninstall = GclUi.pillTag(c, getString(R.string.gcl_patch_uninstall), GclTheme.red())
                uninstall.setOnClickListener { doUninstall(p.id, p.name) }
                (uninstall.layoutParams as LinearLayout.LayoutParams).marginStart = GclTheme.dp(c, 8)
                actions.addView(uninstall)
            }
            card.addView(actions)

            val wrapper = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (index > 0) wrapper.topMargin = GclTheme.dp(c, 12)
            listView.addView(card, wrapper)
        }
    }

    private fun doInstall(entry: PatchManager.PatchEntry) {
        if (busy) return
        busy = true
        setStatus(getString(R.string.gcl_patch_installing, entry.name), GclTheme.orange())
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { PatchManager.install(this@PatchActivity, entry) } }
            busy = false
            result.onSuccess {
                setStatus(getString(R.string.gcl_patch_install_ok, entry.name), GclTheme.label(this@PatchActivity))
            }.onFailure { e ->
                setStatus(getString(R.string.gcl_patch_install_fail, entry.name, e.message ?: e.javaClass.simpleName), GclTheme.red())
            }
            render()
        }
    }

    private fun doUninstall(id: String, name: String) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { PatchManager.uninstall(this@PatchActivity, id) } }
            busy = false
            result.onSuccess {
                setStatus(getString(R.string.gcl_patch_uninstall_ok, name), GclTheme.label(this@PatchActivity))
            }.onFailure { e ->
                setStatus(getString(R.string.gcl_patch_uninstall_fail, name, e.message ?: e.javaClass.simpleName), GclTheme.red())
            }
            render()
        }
    }
}
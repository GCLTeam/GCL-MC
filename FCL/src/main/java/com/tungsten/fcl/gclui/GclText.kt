package com.tungsten.fcl.gclui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import java.util.Locale

/**
 * 1.8.1 新界面运行时词条层（gettext 式，不改调用方写法）：
 * - 词条表 assets/gclui_i18n_en.tsv：左列＝代码里的中文原文，右列＝英文，TAB 分隔，不写变量；
 * - 系统语言为中文时不加载、原样返回；其他语言只在首次用到时读一次表；
 * - t(ctx, s)：静态原文精确查表；未命中再按「含变量模板表」gclui_i18n_en_patterns.tsv 匹配拼接串
 *   （如「已切换为「xxx」」→ Switched to "xxx"），仍未命中返回原文；
 * - localize(view)：遍历视图树，把 TextView 文本/提示与 contentDescription 里精确命中的中文换成译文，
 *   重复调用无副作用（译文不会再命中）。
 */
object GclText {
    private var map: Map<String, String>? = null
    private var patterns: List<GclI18nPatterns.Rule> = emptyList()
    private var loadedLang: String? = null

    @Synchronized
    private fun ensure(ctx: Context) {
        val lang = Locale.getDefault().language
        if (lang == loadedLang) return
        loadedLang = lang
        if (lang == "zh") {
            map = emptyMap()
            patterns = emptyList()
            return
        }
        val m = HashMap<String, String>()
        try {
            ctx.applicationContext.assets.open("gclui_i18n_en.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isEmpty() || line.startsWith("#")) return@forEach
                    val tab = line.indexOf('\t')
                    if (tab > 0) m[line.substring(0, tab)] = line.substring(tab + 1)
                }
            }
        } catch (_: Exception) {
            // 词条表缺失或损坏：退回原文，不影响启动
        }
        map = m
        patterns = try {
            ctx.applicationContext.assets.open("gclui_i18n_en_patterns.tsv").bufferedReader(Charsets.UTF_8).useLines {
                GclI18nPatterns.compile(it.toList())
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun lookup(m: Map<String, String>, s: String): String? = m[s] ?: GclI18nPatterns.translate(patterns, s)

    fun t(ctx: Context, s: CharSequence): CharSequence {
        ensure(ctx)
        val m = map ?: return s
        if (m.isEmpty()) return s
        return lookup(m, s.toString()) ?: s
    }

    fun t(ctx: Context, s: String): String {
        ensure(ctx)
        val m = map ?: return s
        if (m.isEmpty()) return s
        return lookup(m, s) ?: s
    }

    fun localize(root: View?) {
        val v = root ?: return
        ensure(v.context)
        val m = map ?: return
        if (m.isEmpty()) return
        localizeView(v, m)
    }

    private fun localizeView(v: View, m: Map<String, String>) {
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) localizeView(v.getChildAt(i), m)
        }
        if (v is TextView && v !is EditText) {
            val cur = v.text?.toString()
            if (cur != null) {
                val tr = lookup(m, cur)
                if (tr != null && tr != cur) v.text = tr
            }
            val hint = v.hint?.toString()
            if (hint != null) {
                val tr = lookup(m, hint)
                if (tr != null) v.hint = tr
            }
        }
        val cd = v.contentDescription?.toString()
        if (cd != null) {
            val tr = lookup(m, cd)
            if (tr != null) v.contentDescription = tr
        }
    }
}
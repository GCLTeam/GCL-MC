package com.tungsten.fcl.gclui

/**
 * GV1.0.21：含变量拼接串的英文词条引擎（纯 JVM，不依赖 Android）。
 * 词条表 assets/gclui_i18n_en_patterns.tsv：
 *   左列＝带 {0} {1} 占位符的中文模板（\n 表示换行），右列＝英文模板，TAB 分隔；
 * 运行时把中文模板编成 ^…$ 正则，每个占位符匹配一段任意文本（非贪婪），
 * 命中后把捕获到的变量原样填进英文模板，调用方不必改写任何拼接串写法。
 */
object GclI18nPatterns {
    data class Rule(val regex: Regex, val template: String, val slots: Int)

    private val HAN = Regex("[\\u4e00-\\u9fff]")

    fun hasHan(s: String): Boolean = HAN.containsMatchIn(s)

    private fun unescape(s: String): String = s.replace("\\n", "\n")

    /** 把 tsv 内容编成规则表；格式不对的行直接跳过，不让坏行拖垮整表 */
    fun compile(lines: List<String>): List<Rule> {
        val out = ArrayList<Rule>()
        for (raw in lines) {
            if (raw.isBlank() || raw.startsWith("#")) continue
            val tab = raw.indexOf('\t')
            if (tab <= 0) continue
            val zh = unescape(raw.substring(0, tab))
            val en = unescape(raw.substring(tab + 1))
            if (zh.isBlank() || en.isBlank() || !hasHan(zh)) continue
            val slots = placeholders(zh)
            if (slots != placeholders(en)) continue
            val sb = StringBuilder("^")
            var i = 0
            while (i < zh.length) {
                if (zh[i] == '{') {
                    val close = zh.indexOf('}', i + 1)
                    val num = if (close > i + 1) zh.substring(i + 1, close).toIntOrNull() else null
                    if (num != null && num in 0..9) {
                        sb.append("(.+?)")
                        i = close + 1
                        continue
                    }
                }
                sb.append(Regex.escape(zh[i].toString()))
                i++
            }
            sb.append("$")
            val regex = runCatching { Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL) }.getOrNull() ?: continue
            out.add(Rule(regex, en, slots))
        }
        return out
    }

    /** 占位符种类数（要求 {0}…{n-1} 连续） */
    private fun placeholders(s: String): Int {
        val set = Regex("\\{(\\d+)\\}").findAll(s).map { it.groupValues[1].toInt() }.toSet()
        return if (set.isEmpty()) 0 else if (set == (0..set.max()).toSet()) set.size else -1
    }

    /** 非中文串、或没有任何模板命中时返回 null */
    fun translate(rules: List<Rule>, s: String): String? {
        if (rules.isEmpty() || !hasHan(s)) return null
        for (r in rules) {
            val m = r.regex.matchEntire(s) ?: continue
            var out = r.template
            for (idx in 0 until r.slots) out = out.replace("{" + idx + "}", m.groupValues[idx + 1])
            return out
        }
        return null
    }
}

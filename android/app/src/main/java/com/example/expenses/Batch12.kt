package com.example.expenses

import android.content.Context

/** قواعد قراءة رسائل بيحدثها الأدمن من السيرفر. بتتجرب بس لو القارئ الأساسي معرفش الرسالة. */
object RemoteRules {
    data class Rule(val name: String, val rx: Regex, val type: String, val amountGroup: Int, val partyGroup: Int)
    @Volatile private var rules: List<Rule> = emptyList()

    fun parseRules(json: String): List<Rule> {
        val arr = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Rule>()
        for (i in 0 until minOf(arr.length(), 50)) {
            val o = arr.optJSONObject(i) ?: continue
            val rx = runCatching { Regex(o.optString("rx")) }.getOrNull() ?: continue
            val type = o.optString("type"); if (type != "IN" && type != "OUT") continue
            val a = o.optInt("amount", 0); if (a < 1) continue
            out.add(Rule(o.optString("name"), rx, type, a, o.optInt("party", 0)))
        }
        return out
    }

    private fun digits(s: String) = s.map { ch -> if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch }.joinToString("")

    fun applyWith(list: List<Rule>, raw: String): Parsed? {
        if (list.isEmpty() || raw.length > 800) return null
        val t = digits(raw)
        for (r in list) {
            val m = r.rx.find(t) ?: continue
            val amt = m.groupValues.getOrNull(r.amountGroup)?.replace(",", "")?.trim()?.toDoubleOrNull() ?: continue
            if (amt <= 0 || amt > 50_000_000) continue
            val party = if (r.partyGroup > 0) m.groupValues.getOrNull(r.partyGroup)?.trim()?.take(40) ?: "" else ""
            return Parsed(amt, r.type, party)
        }
        return null
    }

    fun apply(raw: String): Parsed? = applyWith(rules, raw)

    fun load(c: Context) {
        rules = parseRules(c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getString("remote_rules", "[]") ?: "[]")
    }

    /** بيجيب القواعد من السيرفر ويحفظها (لازم يتنده من thread خلفي). */
    fun refresh(c: Context) {
        runCatching {
            val r = Api.raw(c, "/parser-rules", "GET", null)
            val arr = r.optJSONArray("rules") ?: return
            c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putString("remote_rules", arr.toString()).apply()
            load(c)
        }
    }
}

package com.example.expenses

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** استيراد العمليات من ملف JSON (نسخة B Cash) أو CSV (تصدير B Cash). */
object B11 {
    fun splitCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val cur = StringBuilder(); var q = false; var i = 0
        val t = text.removePrefix("\uFEFF")
        while (i < t.length) {
            val ch = t[i]
            if (q) {
                if (ch == '"') { if (i + 1 < t.length && t[i + 1] == '"') { cur.append('"'); i++ } else q = false } else cur.append(ch)
            } else when (ch) {
                '"' -> q = true
                ',' -> { row.add(cur.toString()); cur.setLength(0) }
                '\n' -> { row.add(cur.toString()); cur.setLength(0); rows.add(row); row = ArrayList() }
                '\r' -> {}
                else -> cur.append(ch)
            }
            i++
        }
        if (cur.isNotEmpty() || row.isNotEmpty()) { row.add(cur.toString()); rows.add(row) }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    private fun typeOf(s: String): String? = when (s.trim().lowercase()) { "دخل", "in", "income" -> "IN"; "صرف", "out", "expense" -> "OUT"; else -> null }

    fun parseCsv(text: String, phone: String = ""): List<Tx> {
        val rows = splitCsv(text)
        if (rows.size < 2) return emptyList()
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { isLenient = false }
        val out = ArrayList<Tx>()
        for (r in rows.drop(1)) {
            if (r.size < 4) continue
            val d = runCatching { f.parse(r[0].trim())?.time }.getOrNull() ?: continue
            val type = typeOf(r[1]) ?: continue
            val amt = r[2].trim().replace(",", "").toDoubleOrNull() ?: continue
            if (amt <= 0) continue
            val party = r[3].trim()
            val sender = r.getOrElse(4) { "" }.trim().ifBlank { "CSV" }
            out.add(Tx(amount = amt, type = type, party = party, sender = sender, body = "csv|$d|$type|$amt|$party", date = d, phone = r.getOrElse(5) { phone }.trim().ifBlank { phone }))
        }
        return out
    }

    fun parseJson(text: String): List<Tx> {
        val arr = runCatching { org.json.JSONObject(text).getJSONArray("transactions") }.getOrNull() ?: return emptyList()
        val out = ArrayList<Tx>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("type"); val amt = o.optDouble("amount", 0.0); val d = o.optLong("date", 0L)
            if ((type != "IN" && type != "OUT") || amt <= 0 || d <= 0) continue
            out.add(Tx(amount = amt, type = type, party = o.optString("party"), sender = o.optString("sender", "JSON").ifBlank { "JSON" }, body = o.optString("body").ifBlank { "json|$d|$type|$amt" }, date = d, phone = o.optString("phone")))
        }
        return out
    }

    fun parseAny(text: String, phone: String = ""): List<Tx> = if (text.trimStart('\uFEFF', ' ', '\n').startsWith("{")) parseJson(text) else parseCsv(text, phone)

    /** يحذف المكرر داخل الملف نفسه ومع الموجود (نفس اليوم والمبلغ والنوع والطرف). */
    fun dedupe(new: List<Tx>, existing: List<Tx>): List<Tx> {
        fun k(t: Tx) = "${t.date / 60000}|${t.type}|${"%.2f".format(Locale.US, t.amount)}|${t.party}"
        val seen = existing.map { k(it) }.toHashSet()
        return new.filter { seen.add(k(it)) }
    }
}

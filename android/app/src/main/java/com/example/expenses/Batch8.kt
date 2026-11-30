package com.example.expenses

import java.util.Calendar

/** ملخصات للمتتبعات الجديدة. كل صف = قائمة نصوص من الحقول، والأرقام بتتحول بـ num. */
object B8 {
    private const val DAY = 86_400_000L
    private fun f(x: Double) = B3.fm(x)
    fun num(s: String?): Double? = s?.let { B1.norm(it).replace("٫", ".").replace(",", ".").trim().toDoubleOrNull() }
    private fun cal(ms: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ms }
    private fun at(r: List<String>, i: Int) = r.getOrElse(i) { "" }.trim()

    fun merchantBudgets(all: List<Tx>, now: Long, rows: List<List<String>>): String {
        if (rows.isEmpty()) return "ضيف جهة وحد شهري (مثلًا اسم محل أو تطبيق) وهتشوف صرفك الشهر ده عليها"
        val c = cal(now); val start = now - (c.get(Calendar.DAY_OF_MONTH) - 1) * DAY - (c.get(Calendar.HOUR_OF_DAY) * 3_600_000L)
        return rows.joinToString("\n") { r ->
            val name = at(r, 0); val lim = num(at(r, 1)) ?: 0.0
            val spent = all.filter { it.type == "OUT" && it.date >= start && (it.party.contains(name, true) || it.body.contains(name, true)) }.sumOf { it.amount }
            val p = if (lim > 0) spent / lim * 100 else 0.0
            "• $name: ${f(spent)} من ${f(lim)} ج (${p.toInt()}٪) ${if (p >= 100) "⛔" else if (p >= 80) "⚠️" else "✅"}"
        }
    }

    fun goals(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "ضيف هدف: اسمه، المطلوب، واللي جمعته"
        val lines = rows.map { r ->
            val t = num(at(r, 1)) ?: 0.0; val s = num(at(r, 2)) ?: 0.0
            val p = if (t > 0) (s / t * 100).coerceAtMost(100.0) else 0.0
            "• ${at(r, 0)}: ${p.toInt()}٪ (باقي ${f((t - s).coerceAtLeast(0.0))} ج)"
        }
        val tt = rows.sumOf { num(at(it, 1)) ?: 0.0 }; val ss = rows.sumOf { num(at(it, 2)) ?: 0.0 }
        return lines.joinToString("\n") + "\nالإجمالي: ${f(ss)} من ${f(tt)} ج"
    }

    /** الفواتير: اسم، مبلغ، يوم الاستحقاق في الشهر. */
    fun daysToDue(day: Int, now: Long): Int {
        val c = cal(now); val today = c.get(Calendar.DAY_OF_MONTH); val dim = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val d = day.coerceIn(1, dim)
        return if (d >= today) d - today else dim - today + d
    }
    fun bills(rows: List<List<String>>, now: Long): String {
        if (rows.isEmpty()) return "ضيف فاتورة: اسمها، مبلغها، ويوم استحقاقها في الشهر"
        val items = rows.map { r -> Triple(at(r, 0), num(at(r, 1)) ?: 0.0, daysToDue((num(at(r, 2)) ?: 1.0).toInt(), now)) }.sortedBy { it.third }
        val soon = items.filter { it.third <= 7 }
        return "إجمالي الفواتير الشهرية ${f(items.sumOf { it.second })} ج\n" + items.joinToString("\n") { "• ${it.first}: ${f(it.second)} ج " + (if (it.third == 0) "(النهارده)" else "(بعد ${it.third} يوم)") } +
            if (soon.isNotEmpty()) "\nالأسبوع ده: ${f(soon.sumOf { it.second })} ج" else ""
    }

    fun shopping(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "ضيف صنف: اسمه، سعره، وعدده"
        val total = rows.sumOf { (num(at(it, 1)) ?: 0.0) * (num(at(it, 2)) ?: 1.0) }
        return "${rows.size} صنف، الإجمالي ${f(total)} ج"
    }

    fun priceLog(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "سجّل سعر الصنف كل ما تشتريه وهتشوف الغلا"
        return rows.groupBy { at(it, 0).lowercase() }.entries.joinToString("\n") { (name, l) ->
            val p = l.mapNotNull { num(at(it, 1)) }
            if (p.isEmpty()) "• $name" else {
                val ch = if (p.size >= 2 && p.first() > 0) (p.last() - p.first()) / p.first() * 100 else 0.0
                "• $name: أقل ${f((p.minOrNull() ?: 0.0))}، أعلى ${f((p.maxOrNull() ?: 0.0))}، آخر ${f(p.last())}" + (if (p.size >= 2) " (${if (ch >= 0) "+" else ""}${ch.toInt()}٪ من أول مرة)" else "")
            }
        }
    }

    fun expectedIncome(rows: List<List<String>>, all: List<Tx>, now: Long): String {
        if (rows.isEmpty()) return "ضيف مصدر دخل متوقع: اسمه وقيمته الشهرية"
        val exp = rows.sumOf { num(at(it, 1)) ?: 0.0 }
        val c = cal(now); val start = now - (c.get(Calendar.DAY_OF_MONTH) - 1) * DAY - (c.get(Calendar.HOUR_OF_DAY) * 3_600_000L)
        val got = all.filter { it.type == "IN" && it.date >= start }.sumOf { it.amount }
        return "المتوقع ${f(exp)} ج، اللي وصل الشهر ده ${f(got)} ج" + if (exp > 0) " (${(got / exp * 100).toInt()}٪)" else ""
    }

    /** سجل البنزين: تسمية، كم عدّاد، لترات، تكلفة. */
    fun carLog(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "سجّل كل تفويلة: تسمية، المسافة بالكيلو من آخر مرة، اللترات، التكلفة"
        val km = rows.sumOf { num(at(it, 1)) ?: 0.0 }; val l = rows.sumOf { num(at(it, 2)) ?: 0.0 }; val c = rows.sumOf { num(at(it, 3)) ?: 0.0 }
        if (km <= 0 || l <= 0) return "${rows.size} تفويلة، التكلفة ${f(c)} ج"
        return "${f(km / l)} كم/لتر، ${f(c / km)} ج لكل كم، ${f(l / km * 100)} لتر لكل ١٠٠ كم، إجمالي ${f(c)} ج"
    }
}

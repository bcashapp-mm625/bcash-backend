package com.example.expenses

import java.util.Calendar
import kotlin.math.sqrt

object B7 {
    private const val DAY = 86_400_000L
    private fun f(x: Double) = B3.fm(x)
    private fun cal(ms: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ms }
    private fun who(t: Tx) = t.party.ifBlank { t.sender }.ifBlank { "غير معروف" }

    /** ميل خط الاتجاه (انحدار خطي) لسلسلة قيم. */
    fun slope(v: List<Double>): Double {
        if (v.size < 2) return 0.0
        val n = v.size; val mx = (n - 1) / 2.0; val my = v.average()
        val num = v.indices.sumOf { (it - mx) * (v[it] - my) }; val den = v.indices.sumOf { (it - mx) * (it - mx) }
        return if (den == 0.0) 0.0 else num / den
    }

    /** عمليات شاذة: أكبر من المتوسط + ٢.٥ انحراف معياري لنفس الجهة (٣ عمليات على الأقل). */
    fun anomalies(out: List<Tx>): List<Tx> {
        val res = ArrayList<Tx>()
        out.groupBy { who(it) }.forEach { (_, l) ->
            if (l.size >= 3) {
                val m = l.map { it.amount }.average(); val sd = sqrt(l.map { (it.amount - m) * (it.amount - m) }.average())
                if (sd > 0) res += l.filter { it.amount > m + 2.5 * sd }
            }
        }
        return res.sortedByDescending { it.amount }
    }

    fun weekTotals(out: List<Tx>, now: Long, weeks: Int): List<Double> =
        (weeks - 1 downTo 0).map { k -> out.filter { now - it.date in (k * 7 * DAY)..((k + 1) * 7 * DAY - 1) }.sumOf { it.amount } }.reversed()

    fun insights(all: List<Tx>, now: Long): List<B1.Insight> {
        val out = all.filter { it.type == "OUT" }; val inn = all.filter { it.type == "IN" }
        if (out.size < 8) return listOf(B1.Insight("محتاج عمليات أكتر", "توقعات الاتجاه بتظهر لما يبقى عندك ٨ عمليات صرف."))
        val r = ArrayList<B1.Insight>()
        val wk = weekTotals(out, now, 8) // الأحدث أولًا بعد reversed => نعكسه للترتيب الزمني
        val chrono = wk.reversed()
        val s = slope(chrono)
        r += B1.Insight("اتجاه الصرف (٨ أسابيع)", chrono.joinToString("، ") { f(it) } + "\nالاتجاه: " + if (s > 5) "طالع ${f(s)} ج كل أسبوع" else if (s < -5) "نازل ${f(-s)} ج كل أسبوع" else "ثابت تقريبًا")
        val bw = chrono.withIndex().filter { it.value > 0 }
        if (bw.isNotEmpty()) r += B1.Insight("أغلى وأرخص أسبوع", "أغلى: ${f(bw.maxOf { it.value })} ج، أرخص: ${f(bw.minOf { it.value })} ج")
        val c = cal(now); val dom = c.get(Calendar.DAY_OF_MONTH); val dim = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthStart = now - (dom - 1) * DAY
        val monthOut = out.filter { it.date >= monthStart }.sumOf { it.amount }
        val proj = if (dom > 0) monthOut / dom * dim else 0.0
        r += B1.Insight("توقع صرف الشهر", "لحد النهارده ${f(monthOut)} ج، لو كملت بنفس المعدل هتوصل ${f(proj)} ج آخر الشهر")
        val monthIn = inn.filter { it.date >= monthStart }.sumOf { it.amount }
        r += B1.Insight("المتبقي من دخل الشهر", "دخل ${f(monthIn)} ج − صرف ${f(monthOut)} ج = ${f(monthIn - monthOut)} ج" + if (dim - dom > 0 && monthIn - monthOut > 0) "\nتقدر تصرف ${f((monthIn - monthOut) / (dim - dom))} ج في اليوم لحد آخر الشهر" else "")
        val an = anomalies(out)
        r += B1.Insight("عمليات شاذة عن عادتك", if (an.isEmpty()) "مفيش حاجة غريبة" else an.take(5).joinToString("\n") { "• ${f(it.amount)} ج عند ${who(it)}" })
        val q1 = out.filter { now - it.date < 90 * DAY }.sumOf { it.amount }; val q0 = out.filter { now - it.date in (90 * DAY)..(180 * DAY - 1) }.sumOf { it.amount }
        r += B1.Insight("آخر ٣ شهور مقابل اللي قبلهم", if (q0 <= 0) "صرفت ${f(q1)} ج (مفيش فترة سابقة)" else "${f(q1)} ج مقابل ${f(q0)} ج (${if (q1 >= q0) "+" else ""}${f((q1 - q0) / q0 * 100)}٪)")
        val i1 = inn.filter { now - it.date < 90 * DAY }.sumOf { it.amount }; val i0 = inn.filter { now - it.date in (90 * DAY)..(180 * DAY - 1) }.sumOf { it.amount }
        if (i0 > 0) r += B1.Insight("نمو الدخل", "${if (i1 >= i0) "+" else ""}${f((i1 - i0) / i0 * 100)}٪ عن الفترة اللي قبلها")
        val firstDay = all.minOf { it.date }; val span = ((now - firstDay) / DAY).coerceAtLeast(1)
        r += B1.Insight("فترة التسجيل", "عندك ${all.size} عملية على مدى $span يوم، يعني ${f(all.size.toDouble() / span)} عملية في اليوم")
        val net = inn.sumOf { it.amount } - out.sumOf { it.amount }
        r += B1.Insight("صافي كل الفترة", "${f(net)} ج (${if (net >= 0) "فائض" else "عجز"})")
        val biggestCat = out.groupBy { who(it) }.maxByOrNull { e -> e.value.sumOf { it.amount } }
        if (biggestCat != null) r += B1.Insight("أكبر جهة صرف في كل الفترة", "${biggestCat.key}: ${f(biggestCat.value.sumOf { it.amount })} ج في ${biggestCat.value.size} عملية")
        val newP = out.filter { now - it.date < 30 * DAY }.map { who(it) }.toSet() - out.filter { now - it.date >= 30 * DAY }.map { who(it) }.toSet()
        r += B1.Insight("جهات جديدة آخر ٣٠ يوم", if (newP.isEmpty()) "مفيش" else newP.take(8).joinToString("، "))
        val lost = out.filter { now - it.date in (30 * DAY)..(90 * DAY) }.map { who(it) }.toSet() - out.filter { now - it.date < 30 * DAY }.map { who(it) }.toSet()
        r += B1.Insight("جهات وقفت تتعامل معاها", if (lost.isEmpty()) "مفيش" else lost.take(8).joinToString("، "))
        return r
    }

    // ---- حاسبات تواريخ ----
    fun addMonths(ms: Long, m: Int): Long { val c = cal(ms); c.add(Calendar.MONTH, m); return c.timeInMillis }
    fun daysBetween(a: Long, b: Long): Long = (b - a) / DAY
    fun fmtDate(ms: Long): String { val c = cal(ms); return "${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}/${c.get(Calendar.YEAR)}" }
    fun paidInstallments(startMs: Long, nowMs: Long, total: Int): Int { var n = 0; while (n < total && addMonths(startMs, n) <= nowMs) n++; return n }

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("endinst", "📅 تاريخ آخر قسط", listOf("عدد الأقساط", "بدأ من كام شهر فاتت")) { v ->
            val start = addMonths(System.currentTimeMillis(), -v[1].toInt()); "آخر قسط يوم ${fmtDate(addMonths(start, v[0].toInt() - 1))}"
        },
        B1.Calc("instleft", "🔢 الأقساط المتبقية", listOf("عدد الأقساط الكلي", "بدأ من كام شهر فاتت", "قيمة القسط")) { v ->
            val paid = paidInstallments(addMonths(System.currentTimeMillis(), -v[1].toInt()), System.currentTimeMillis(), v[0].toInt()); val left = v[0].toInt() - paid
            "اتدفع $paid، فاضل $left قسط = ${B3.fm(left * v[2])} ج"
        },
        B1.Calc("daysto", "⏳ كام يوم لحد", listOf("بعد كام يوم من النهارده")) { v -> "التاريخ ${fmtDate(System.currentTimeMillis() + (v[0] * DAY).toLong())}" },
        B1.Calc("salaryleft", "💵 فاضل كام يوم للمرتب", listOf("يوم نزول المرتب في الشهر")) { v ->
            val c = cal(System.currentTimeMillis()); val d = v[0].toInt().coerceIn(1, 28); val t = cal(System.currentTimeMillis())
            t.set(Calendar.DAY_OF_MONTH, d); if (t.timeInMillis <= c.timeInMillis) t.add(Calendar.MONTH, 1)
            "${daysBetween(c.timeInMillis, t.timeInMillis) + 1} يوم تقريبًا لحد ${fmtDate(t.timeInMillis)}"
        },
        B1.Calc("age", "🎂 العمر بالأيام", listOf("العمر بالسنين")) { v -> "حوالي ${(v[0] * 365.25).toInt()} يوم و ${(v[0] * 12).toInt()} شهر" },
        B1.Calc("wkdays", "💼 أيام الشغل في فترة", listOf("عدد الأيام الكلي", "أيام الإجازة الأسبوعية")) { v -> "حوالي ${B3.fm(v[0] / 7 * (7 - v[1]))} يوم شغل" }
    )
}

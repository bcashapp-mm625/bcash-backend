package com.example.expenses

import java.util.Calendar

object B5 {
    private const val DAY = 86_400_000L
    private fun f(x: Double) = B3.fm(x)
    private fun cal(ms: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ms }
    private fun dayKey(ms: Long): Long { val c = cal(ms); return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR) }
    private val names = listOf("", "الأحد", "الإثنين", "الثلاثاء", "الأربع", "الخميس", "الجمعة", "السبت")
    private fun who(t: Tx) = t.party.ifBlank { t.sender }.ifBlank { "غير معروف" }

    fun weekdayAvg(out: List<Tx>): List<Pair<Int, Double>> =
        (1..7).map { d -> val l = out.filter { cal(it.date).get(Calendar.DAY_OF_WEEK) == d }; d to if (l.isEmpty()) 0.0 else l.sumOf { it.amount } / l.map { dayKey(it.date) }.distinct().size }

    fun noSpendStreak(out: List<Tx>, now: Long, days: Int): Int {
        val spent = out.map { dayKey(it.date) }.toSet(); var best = 0; var cur = 0
        for (k in days - 1 downTo 0) { if (dayKey(now - k * DAY) in spent) cur = 0 else { cur++; if (cur > best) best = cur } }
        return best
    }

    fun insights(all: List<Tx>, now: Long): List<B1.Insight> {
        val r = ArrayList<B1.Insight>()
        val out = all.filter { it.type == "OUT" }
        val inn = all.filter { it.type == "IN" }
        if (out.size < 5) return listOf(B1.Insight("محتاج عمليات أكتر", "التحليلات دي بتظهر لما يبقى عندك ٥ عمليات صرف على الأقل."))
        val wd = weekdayAvg(out)
        val top = wd.maxByOrNull { it.second }!!; val low = wd.filter { it.second > 0 }.minByOrNull { it.second }
        r += B1.Insight("أغلى يوم في الأسبوع", "${names[top.first]}: متوسط ${f(top.second)} ج" + (low?.let { "\nأهدى يوم: ${names[it.first]} (${f(it.second)} ج)" } ?: ""))
        val hours = out.groupBy { cal(it.date).get(Calendar.HOUR_OF_DAY) }.mapValues { e -> e.value.sumOf { it.amount } }
        hours.maxByOrNull { it.value }?.let { r += B1.Insight("ساعة الذروة", "أكتر صرف بيحصل الساعة ${it.key}:00 (${f(it.value)} ج إجمالي)") }
        val wk = out.filter { val d = cal(it.date).get(Calendar.DAY_OF_WEEK); d == Calendar.FRIDAY || d == Calendar.SATURDAY }.sumOf { it.amount }
        val tot = out.sumOf { it.amount }
        r += B1.Insight("الويك إند", "الجمعة والسبت ${f(wk / tot * 100)}٪ من صرفك")
        val early = out.filter { cal(it.date).get(Calendar.DAY_OF_MONTH) <= 7 }.sumOf { it.amount }
        val late = out.filter { cal(it.date).get(Calendar.DAY_OF_MONTH) >= 24 }.sumOf { it.amount }
        r += B1.Insight("أول الشهر وآخره", "أول ٧ أيام ${f(early)} ج، آخر الشهر ${f(late)} ج")
        out.maxByOrNull { it.amount }?.let { r += B1.Insight("أكبر مصروف", "${f(it.amount)} ج، ${who(it)}") }
        inn.maxByOrNull { it.amount }?.let { r += B1.Insight("أكبر دخل", "${f(it.amount)} ج، ${who(it)}") }
        r += B1.Insight("متوسط العملية", "${f(tot / out.size)} ج (الوسيط ${f(out.map { it.amount }.sorted()[out.size / 2])} ج)")
        val last30 = out.filter { now - it.date < 30 * DAY }
        r += B1.Insight("نشاطك آخر ٣٠ يوم", "${last30.size} عملية، بمعدل ${f(last30.size / 30.0)} في اليوم")
        val spentDays = last30.map { dayKey(it.date) }.distinct().size
        r += B1.Insight("أيام بلا صرف", "${30 - spentDays} يوم من آخر ٣٠ مفيهاش أي صرف")
        r += B1.Insight("أطول سلسلة بلا صرف", "${noSpendStreak(out, now, 60)} يوم ورا بعض في آخر ٦٠ يوم")
        val byP = last30.groupBy { who(it) }
        r += B1.Insight("أكتر ٥ جهات صرفًا (٣٠ يوم)", byP.entries.sortedByDescending { e -> e.value.sumOf { it.amount } }.take(5).joinToString("\n") { "• ${it.key}: ${f(it.value.sumOf { x -> x.amount })} ج" }.ifBlank { "مفيش" })
        r += B1.Insight("أكتر ٥ جهات تكرارًا", out.groupBy { who(it) }.entries.sortedByDescending { it.value.size }.take(5).joinToString("\n") { "• ${it.key}: ${it.value.size} مرة" })
        val rep = out.groupBy { who(it) }.values.count { it.size >= 2 }
        r += B1.Insight("جهات بتتكرر", "$rep جهة اتعاملت معاها أكتر من مرة من ${out.map { who(it) }.distinct().size}")
        val inL = inn.filter { now - it.date < 30 * DAY }.sumOf { it.amount }; val outL = last30.sumOf { it.amount }
        r += B1.Insight("دخل مقابل صرف (٣٠ يوم)", if (outL <= 0) "مفيش صرف" else "الدخل ${f(inL)} ج والصرف ${f(outL)} ج، النسبة ${f(inL / outL)}")
        val round = out.count { it.amount >= 50 && it.amount % 50 == 0.0 }
        r += B1.Insight("مبالغ رقم مدور", "${round * 100 / out.size}٪ من عملياتك مبلغ مدور (مضاعفات ٥٠)")
        val small = out.filter { it.amount < 50 }
        r += B1.Insight("المشتريات الصغيرة", "${small.size} عملية أقل من ٥٠ ج مجموعها ${f(small.sumOf { it.amount })} ج")
        val d7 = out.filter { now - it.date < 7 * DAY }.sumOf { it.amount }; val p7 = out.filter { now - it.date in (7 * DAY)..(14 * DAY - 1) }.sumOf { it.amount }
        r += B1.Insight("هذا الأسبوع مقابل اللي قبله", if (p7 <= 0) "صرف ${f(d7)} ج (مفيش أسبوع سابق للمقارنة)" else "${f(d7)} ج مقابل ${f(p7)} ج (${if (d7 >= p7) "+" else ""}${f((d7 - p7) / p7 * 100)}٪)")
        val d90 = out.filter { now - it.date < 90 * DAY }.sumOf { it.amount }
        r += B1.Insight("متوسط الصرف اليومي (٩٠ يوم)", "${f(d90 / 90)} ج في اليوم، يعني ${f(d90 / 90 * 365)} ج في السنة بالمعدل ده")
        val bySender = out.groupBy { it.sender.ifBlank { "غير معروف" } }
        r += B1.Insight("الصرف حسب المحفظة", bySender.entries.sortedByDescending { e -> e.value.sumOf { it.amount } }.take(6).joinToString("\n") { "• ${it.key}: ${f(it.value.sumOf { x -> x.amount })} ج (${f(it.value.sumOf { x -> x.amount } / tot * 100)}٪)" })
        inn.maxByOrNull { it.date }?.let { r += B1.Insight("آخر دخل", "من ${(now - it.date) / DAY} يوم: ${f(it.amount)} ج، ${who(it)}") }
        r += B1.Insight("مصادر الدخل", "${inn.map { who(it) }.distinct().size} مصدر مختلف")
        val topShare = out.groupBy { who(it) }.values.maxOfOrNull { it.sumOf { x -> x.amount } } ?: 0.0
        r += B1.Insight("تركّز الصرف", "أكبر جهة واحدة بتاخد ${f(topShare / tot * 100)}٪ من صرفك")
        val byDay = out.groupBy { dayKey(it.date) }.mapValues { e -> e.value.sumOf { it.amount } }
        val top3 = byDay.entries.sortedByDescending { it.value }.take(3)
        r += B1.Insight("أغلى ٣ أيام", top3.joinToString("\n") { e -> val t = out.first { dayKey(it.date) == e.key }; val c = cal(t.date); "• ${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}: ${f(e.value)} ج" })
        return r
    }
}

package com.example.expenses

import kotlin.math.abs
import kotlin.math.pow

object B6 {
    private const val DAY = 86_400_000L
    private fun fm(x: Double) = B3.fm(x)

    fun presentValue(fv: Double, annualRate: Double, years: Double): Double = fv / (1 + annualRate / 100).pow(years)
    fun annuityPv(payment: Double, annualRate: Double, months: Int): Double = B4.affordableLoan(payment, annualRate, months)
    fun npv(rate: Double, flows: List<Double>): Double = flows.withIndex().sumOf { (i, c) -> c / (1 + rate / 100).pow(i) }
    fun irr(flows: List<Double>): Double? {
        var lo = -99.0; var hi = 1000.0
        val a = npv(lo, flows); val b = npv(hi, flows)
        if (a.isNaN() || b.isNaN() || a * b > 0) return null
        repeat(200) { val mid = (lo + hi) / 2; if (npv(lo, flows) * npv(mid, flows) <= 0) hi = mid else lo = mid }
        return (lo + hi) / 2
    }
    fun paybackMonths(invest: Double, monthlyReturn: Double): Double? = if (monthlyReturn <= 0) null else invest / monthlyReturn
    fun effectiveRate(nominal: Double, perYear: Int): Double = ((1 + nominal / 100 / perYear).pow(perYear) - 1) * 100
    fun overpaySaving(balance: Double, annualRate: Double, payment: Double, extra: Double): Pair<Int, Int>? {
        val a = B3.payoffMonths(balance, annualRate, payment) ?: return null
        val b = B3.payoffMonths(balance, annualRate, payment + extra) ?: return null
        return a to b
    }
    fun perpetuity(income: Double, ratePct: Double): Double = if (ratePct <= 0) 0.0 else income / (ratePct / 100)
    fun realReturn(nominal: Double, inflation: Double): Double = ((1 + nominal / 100) / (1 + inflation / 100) - 1) * 100
    fun weightedAvg(values: List<Double>, weights: List<Double>): Double { val w = weights.sum(); return if (w == 0.0) 0.0 else values.zip(weights).sumOf { it.first * it.second } / w }
    fun averageCost(buys: List<Pair<Double, Double>>): Double { val q = buys.sumOf { it.second }; return if (q == 0.0) 0.0 else buys.sumOf { it.first * it.second } / q }
    fun targetPrice(cost: Double, profitPct: Double): Double = cost * (1 + profitPct / 100)
    fun dailyToMonthly(daily: Double, daysPerMonth: Double = 30.0): Double = daily * daysPerMonth
    fun hoursOfWork(price: Double, hourly: Double): Double = if (hourly <= 0) 0.0 else price / hourly
    fun scoreClamp(x: Double): Int = x.coerceIn(0.0, 100.0).toInt()

    /** مؤشر الصحة المالية من ٦ عناصر، كل عنصر من ١٠٠. */
    fun health(all: List<Tx>, now: Long): List<B1.Insight> {
        val rec = all.filter { now - it.date < 90 * DAY }
        val inc = rec.filter { it.type == "IN" }.sumOf { it.amount }
        val out = rec.filter { it.type == "OUT" }
        val spend = out.sumOf { it.amount }
        if (rec.size < 5 || inc <= 0) return listOf(B1.Insight("مؤشر الصحة المالية", "محتاج ٥ عمليات ودخل مسجّل في آخر ٣ شهور."))
        val saving = scoreClamp(B4.savingsRate(inc, spend) * 5)
        val months = (0 until 3).map { k -> out.filter { now - it.date in (k * 30 * DAY)..((k + 1) * 30 * DAY - 1) }.sumOf { it.amount } }
        val mean = months.average()
        val sd = kotlin.math.sqrt(months.map { (it - mean) * (it - mean) }.average())
        val stability = scoreClamp(100 - (if (mean > 0) sd / mean * 150 else 0.0))
        val big = out.maxOfOrNull { it.amount } ?: 0.0
        val concentration = scoreClamp(100 - (if (spend > 0) big / spend * 200 else 0.0))
        val active = out.map { it.date / DAY }.distinct().size
        val habit = scoreClamp(active / 90.0 * 300)
        val coverage = scoreClamp(inc / maxOf(spend, 1.0) * 70)
        val small = out.count { it.amount < 50 }
        val smallScore = scoreClamp(100 - small.toDouble() / maxOf(out.size, 1) * 150)
        val all6 = listOf("الادخار" to saving, "ثبات الصرف" to stability, "تنوع الصرف" to concentration, "انتظام التسجيل" to habit, "تغطية الدخل للصرف" to coverage, "المشتريات الصغيرة" to smallScore)
        val total = all6.map { it.second }.average().toInt()
        val verdict = if (total >= 75) "ممتاز" else if (total >= 55) "كويس" else if (total >= 35) "محتاج تحسين" else "لازم تتدخل"
        val weakest = all6.minByOrNull { it.second }!!
        return listOf(
            B1.Insight("مؤشر الصحة المالية: $total من ١٠٠ ($verdict)", all6.joinToString("\n") { "• ${it.first}: ${it.second}" }),
            B1.Insight("أضعف نقطة عندك", "${weakest.first} (${weakest.second}). ركّز عليها الشهر ده.")
        )
    }

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("pv", "⏪ القيمة الحالية لمبلغ مستقبلي", listOf("المبلغ", "العائد السنوي ٪", "السنين")) { v -> "${fm(presentValue(v[0], v[1], v[2]))} ج النهارده" },
        B1.Calc("apv", "🏷️ القيمة الحالية لأقساط", listOf("القسط الشهري", "العائد السنوي ٪", "الشهور")) { v -> "${fm(annuityPv(v[0], v[1], v[2].toInt()))} ج" },
        B1.Calc("npv", "📑 صافي القيمة الحالية NPV", listOf("معدل الخصم ٪", "الاستثمار (سالب)", "تدفق ١", "تدفق ٢", "تدفق ٣")) { v -> val n = npv(v[0], v.drop(1)); "${fm(n)} ج " + if (n > 0) "(مجدي)" else "(غير مجدي)" },
        B1.Calc("irr", "📈 معدل العائد الداخلي IRR", listOf("الاستثمار (سالب)", "تدفق ١", "تدفق ٢", "تدفق ٣")) { v -> val i = irr(v); if (i == null) "مفيش معدل منطقي للأرقام دي" else "${fm(i)}٪" },
        B1.Calc("pb", "⌛ فترة استرداد الاستثمار", listOf("الاستثمار", "العائد الشهري")) { v -> val m = paybackMonths(v[0], v[1]); if (m == null) "اكتب عائد أكبر من صفر" else "${fm(m)} شهر (${fm(m / 12)} سنة)" },
        B1.Calc("eff", "🔁 الفايدة الفعلية حسب التكرار", listOf("الفايدة الاسمية ٪", "عدد مرات الإضافة في السنة")) { v -> "${fm(effectiveRate(v[0], v[1].toInt().coerceAtLeast(1)))}٪ فعليًا" },
        B1.Calc("over", "⚡ سداد زيادة على الدين", listOf("الدين", "فايدة سنوية ٪", "القسط", "المبلغ الزيادة")) { v ->
            val p = overpaySaving(v[0], v[1], v[2], v[3]); if (p == null) "القسط مش كفاية" else "من ${p.first} شهر لـ ${p.second} شهر، توفر ${p.first - p.second} شهر"
        },
        B1.Calc("perp", "♾️ قيمة دخل دائم", listOf("الدخل السنوي", "العائد المطلوب ٪")) { v -> "${fm(perpetuity(v[0], v[1]))} ج" },
        B1.Calc("real", "🎈 العائد الحقيقي بعد التضخم", listOf("العائد الاسمي ٪", "التضخم ٪")) { v -> "${fm(realReturn(v[0], v[1]))}٪" },
        B1.Calc("wavg", "⚖️ متوسط مرجح (٣ قيم)", listOf("قيمة ١", "وزن ١", "قيمة ٢", "وزن ٢", "قيمة ٣", "وزن ٣")) { v -> fm(weightedAvg(listOf(v[0], v[2], v[4]), listOf(v[1], v[3], v[5]))) },
        B1.Calc("avgc", "🧺 متوسط سعر الشراء (٣ مرات)", listOf("سعر ١", "كمية ١", "سعر ٢", "كمية ٢", "سعر ٣", "كمية ٣")) { v -> "${fm(averageCost(listOf(v[0] to v[1], v[2] to v[3], v[4] to v[5])))} ج للوحدة" },
        B1.Calc("tp", "🎯 سعر البيع لربح مطلوب", listOf("التكلفة", "الربح المطلوب ٪")) { v -> "${fm(targetPrice(v[0], v[1]))} ج" },
        B1.Calc("d2m", "🗓️ من اليومي للشهري", listOf("الصرف اليومي")) { v -> "${fm(dailyToMonthly(v[0]))} ج في الشهر و ${fm(v[0] * 365)} ج في السنة" },
        B1.Calc("how", "🕒 ساعات شغل تدفع تمن حاجة", listOf("السعر", "سعر ساعتك")) { v -> "${fm(hoursOfWork(v[0], v[1]))} ساعة شغل" }
    )
}

package com.example.expenses

import kotlin.math.pow

object B9 {
    private fun fm(x: Double) = B3.fm(x)

    /** عائد شهري من شهادة ادخار بفايدة سنوية بسيطة (الصرف شهري). */
    fun certMonthly(amount: Double, annualRate: Double): Double = amount * annualRate / 1200
    /** قيمة الشهادة آخر المدة لو الفايدة بتتضاف على الأصل شهريًا. */
    fun certCompound(amount: Double, annualRate: Double, years: Double): Double = amount * (1 + annualRate / 1200).pow(years * 12)
    /** الفايدة الثابتة (flat) المكافئة للفايدة المتناقصة تقريبًا. */
    fun flatToReducing(flatPct: Double, months: Int): Double {
        if (months <= 0) return 0.0
        val total = 1 + flatPct / 100 * months / 12.0
        val pay = total / months
        var lo = 0.0; var hi = 5.0
        repeat(100) { val mid = (lo + hi) / 2; val r = mid / 12; val pv = if (r == 0.0) pay * months else pay * (1 - (1 + r).pow(-months)) / r; if (pv > 1) lo = mid else hi = mid }
        return (lo + hi) / 2 * 100
    }
    fun cardInterest(balance: Double, annualRate: Double, days: Int): Double = balance * annualRate / 100 / 365 * days
    fun cashbackValue(spend: Double, pct: Double, cap: Double): Double = minOf(spend * pct / 100, if (cap > 0) cap else Double.MAX_VALUE)
    fun raiseNeeded(salary: Double, inflationPct: Double): Double = salary * inflationPct / 100
    fun newSalary(salary: Double, raisePct: Double): Double = salary * (1 + raisePct / 100)
    fun spread(buy: Double, sell: Double): Double = if (buy <= 0) 0.0 else (sell - buy) / buy * 100
    fun splitTwo(total: Double, myPct: Double): Pair<Double, Double> = total * myPct / 100 to total * (100 - myPct) / 100
    fun avgDaily(total: Double, days: Int): Double = if (days <= 0) 0.0 else total / days
    fun bonusTax(amount: Double, taxPct: Double): Double = amount * (1 - taxPct / 100)
    fun breakEvenHold(buyPrice: Double, feePct: Double): Double = buyPrice * (1 + feePct / 100) / (1 - feePct / 100)
    fun targetMonthly(goal: Double, months: Int, annualRate: Double): Double {
        if (months <= 0) return 0.0
        val r = annualRate / 1200
        return if (r == 0.0) goal / months else goal * r / ((1 + r).pow(months) - 1)
    }

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("certm", "🏦 العائد الشهري لشهادة ادخار", listOf("المبلغ", "العائد السنوي ٪")) { v -> "${fm(certMonthly(v[0], v[1]))} ج كل شهر (${fm(certMonthly(v[0], v[1]) * 12)} ج في السنة)" },
        B1.Calc("certc", "🏦 قيمة الشهادة لو الفايدة بتتضاف", listOf("المبلغ", "العائد السنوي ٪", "السنين")) { v -> "${fm(certCompound(v[0], v[1], v[2]))} ج" },
        B1.Calc("flat", "🔄 فايدة ثابتة (flat) لمتناقصة", listOf("الفايدة الثابتة السنوية ٪", "المدة بالشهور")) { v -> "تعادل حوالي ${fm(flatToReducing(v[0], v[1].toInt()))}٪ فايدة متناقصة سنويًا" },
        B1.Calc("cci", "💳 فايدة الكارت لعدد أيام", listOf("المبلغ", "الفايدة السنوية ٪", "عدد الأيام")) { v -> "${fm(cardInterest(v[0], v[1], v[2].toInt()))} ج" },
        B1.Calc("cb", "🎁 كاش باك", listOf("المصروف", "النسبة ٪", "الحد الأقصى (٠ = بدون)")) { v -> "${fm(cashbackValue(v[0], v[1], v[2]))} ج" },
        B1.Calc("raise", "📈 الزيادة اللي تعوض التضخم", listOf("المرتب", "التضخم ٪")) { v -> "محتاج زيادة ${fm(raiseNeeded(v[0], v[1]))} ج عشان نفس القوة الشرائية" },
        B1.Calc("ns", "💼 المرتب بعد الزيادة", listOf("المرتب", "الزيادة ٪")) { v -> "${fm(newSalary(v[0], v[1]))} ج (+${fm(v[0] * v[1] / 100)})" },
        B1.Calc("spr", "💱 فرق سعر الشراء والبيع", listOf("سعر الشراء", "سعر البيع")) { v -> "الفرق ${fm(spread(v[0], v[1]))}٪" },
        B1.Calc("s2", "✌️ تقسيم بين اتنين بنسبة", listOf("الإجمالي", "نسبتك ٪")) { v -> val (a, b) = splitTwo(v[0], v[1]); "أنت ${fm(a)} ج والتاني ${fm(b)} ج" },
        B1.Calc("avgd", "📆 متوسط يومي", listOf("الإجمالي", "عدد الأيام")) { v -> "${fm(avgDaily(v[0], v[1].toInt()))} ج في اليوم" },
        B1.Calc("bt", "🎉 صافي المكافأة بعد خصم", listOf("المكافأة", "نسبة الخصم ٪")) { v -> "${fm(bonusTax(v[0], v[1]))} ج" },
        B1.Calc("beh", "⚖️ سعر البيع اللي يغطي عمولة الشراء والبيع", listOf("سعر الشراء", "العمولة ٪ لكل عملية")) { v -> "${fm(breakEvenHold(v[0], v[1]))} ج" },
        B1.Calc("tm", "🎯 ادخار شهري لهدف مع عائد", listOf("الهدف", "الشهور", "العائد السنوي ٪")) { v -> "${fm(targetMonthly(v[0], v[1].toInt(), v[2]))} ج في الشهر" }
    )
}

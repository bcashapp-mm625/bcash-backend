package com.example.expenses

import kotlin.math.pow

object B10 {
    private fun fm(x: Double) = B3.fm(x)

    fun emergencyFund(monthlyExpense: Double, months: Int): Double = monthlyExpense * months
    fun savingsRate(income: Double, saved: Double): Double = if (income <= 0) 0.0 else saved / income * 100
    fun debtToIncome(monthlyDebt: Double, income: Double): Double = if (income <= 0) 0.0 else monthlyDebt / income * 100
    fun rule503020(income: Double): Triple<Double, Double, Double> = Triple(income * 0.5, income * 0.3, income * 0.2)
    fun yearsToDouble(annualRate: Double): Double = if (annualRate <= 0) 0.0 else 72 / annualRate
    fun realReturn(nominalPct: Double, inflationPct: Double): Double = ((1 + nominalPct / 100) / (1 + inflationPct / 100) - 1) * 100
    fun discountPrice(price: Double, pct: Double): Double = price * (1 - pct / 100)
    fun discountPct(oldP: Double, newP: Double): Double = if (oldP <= 0) 0.0 else (oldP - newP) / oldP * 100
    fun vatInclusive(total: Double, vatPct: Double): Double = total - total / (1 + vatPct / 100)
    fun tipAmount(bill: Double, tipPct: Double): Double = bill * tipPct / 100
    fun hourlyRate(monthly: Double, hoursPerWeek: Double): Double = if (hoursPerWeek <= 0) 0.0 else monthly / (hoursPerWeek * 52 / 12)
    fun costPerUse(price: Double, uses: Int): Double = if (uses <= 0) 0.0 else price / uses
    fun fuelCost(km: Double, kmPerLiter: Double, literPrice: Double): Double = if (kmPerLiter <= 0) 0.0 else km / kmPerLiter * literPrice
    fun futureValueMonthly(monthly: Double, annualRate: Double, years: Double): Double {
        val r = annualRate / 1200; val n = years * 12
        return if (r == 0.0) monthly * n else monthly * (((1 + r).pow(n) - 1) / r)
    }
    fun monthsToPayOff(balance: Double, payment: Double, annualRate: Double): Int {
        val r = annualRate / 1200
        if (payment <= balance * r) return -1
        var b = balance; var m = 0
        while (b > 0 && m < 1200) { b = b * (1 + r) - payment; m++ }
        return m
    }

    private val keep = setOf("disc", "discp")
    val calcs: List<B1.Calc> = listOf(
        B1.Calc("emf", "🛟 صندوق الطوارئ", listOf("المصروف الشهري", "عدد الشهور")) { v -> "${fm(emergencyFund(v[0], v[1].toInt()))} ج" },
        B1.Calc("srate", "💹 نسبة الادخار", listOf("الدخل", "المدخر")) { v -> "${fm(savingsRate(v[0], v[1]))}٪ من دخلك" },
        B1.Calc("dti", "⚖️ نسبة الديون للدخل", listOf("أقساط الشهر", "الدخل")) { v -> "${fm(debtToIncome(v[0], v[1]))}٪" },
        B1.Calc("r503", "🧮 قاعدة 50/30/20", listOf("الدخل")) { v -> val t = rule503020(v[0]); "احتياجات ${fm(t.first)} / رغبات ${fm(t.second)} / ادخار ${fm(t.third)}" },
        B1.Calc("dbl", "✌️ سنين لمضاعفة الفلوس", listOf("العائد السنوي ٪")) { v -> "حوالي ${fm(yearsToDouble(v[0]))} سنة" },
        B1.Calc("real", "📉 العائد الحقيقي", listOf("العائد ٪", "التضخم ٪")) { v -> "${fm(realReturn(v[0], v[1]))}٪ بعد التضخم" },
        B1.Calc("disc", "🏷️ السعر بعد الخصم", listOf("السعر", "الخصم ٪")) { v -> "${fm(discountPrice(v[0], v[1]))} ج" },
        B1.Calc("discp", "🏷️ نسبة الخصم", listOf("السعر القديم", "السعر الجديد")) { v -> "${fm(discountPct(v[0], v[1]))}٪" },
        B1.Calc("vatin", "🧾 الضريبة جوه السعر", listOf("الإجمالي", "الضريبة ٪")) { v -> "${fm(vatInclusive(v[0], v[1]))} ج" },
        B1.Calc("tip", "🍽️ الإكرامية", listOf("الحساب", "النسبة ٪")) { v -> "${fm(tipAmount(v[0], v[1]))} ج (الإجمالي ${fm(v[0] + tipAmount(v[0], v[1]))})" },
        B1.Calc("hrate", "⏱️ سعر ساعتك", listOf("المرتب الشهري", "ساعات الأسبوع")) { v -> "${fm(hourlyRate(v[0], v[1]))} ج للساعة" },
        B1.Calc("cpu", "🔁 تكلفة الاستخدام", listOf("السعر", "عدد الاستخدامات")) { v -> "${fm(costPerUse(v[0], v[1].toInt()))} ج للمرة" },
        B1.Calc("fuel", "⛽ تكلفة البنزين", listOf("المسافة كم", "كم لكل لتر", "سعر اللتر")) { v -> "${fm(fuelCost(v[0], v[1], v[2]))} ج" },
        B1.Calc("fvm", "📈 قيمة الادخار الشهري", listOf("الشهري", "العائد السنوي ٪", "السنين")) { v -> "${fm(futureValueMonthly(v[0], v[1], v[2]))} ج" },
        B1.Calc("payoff", "⏳ مدة سداد الدين", listOf("الرصيد", "القسط الشهري", "الفايدة السنوية ٪")) { v -> val m = monthsToPayOff(v[0], v[1], v[2]); if (m < 0) "القسط أقل من الفايدة، مش هتخلص" else "$m شهر" }
    ).filter { it.id in keep }
}

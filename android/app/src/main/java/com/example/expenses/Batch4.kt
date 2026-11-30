package com.example.expenses

import kotlin.math.ceil
import kotlin.math.pow

object B4 {
    private fun fm(x: Double) = B3.fm(x)

    fun futureValue(start: Double, monthly: Double, annualRate: Double, years: Double): Double {
        val r = annualRate / 1200; val n = (years * 12).toInt()
        var b = start
        for (i in 0 until n) b = b * (1 + r) + monthly
        return b
    }
    fun savingsRate(income: Double, expense: Double): Double = if (income <= 0) 0.0 else (income - expense) / income * 100
    fun dti(debtPayments: Double, income: Double): Double = if (income <= 0) 0.0 else debtPayments / income * 100
    fun affordableLoan(maxPayment: Double, annualRate: Double, months: Int): Double {
        val r = annualRate / 1200
        return if (r == 0.0) maxPayment * months else maxPayment * (1 - (1 + r).pow(-months)) / r
    }
    fun firstMonthSplit(principal: Double, annualRate: Double, payment: Double): Pair<Double, Double> {
        val i = principal * annualRate / 1200; return i to (payment - i)
    }
    fun unitPrice(price: Double, qty: Double): Double = if (qty <= 0) 0.0 else price / qty
    fun margin(cost: Double, price: Double): Double = if (price <= 0) 0.0 else (price - cost) / price * 100
    fun markup(cost: Double, price: Double): Double = if (cost <= 0) 0.0 else (price - cost) / cost * 100
    fun commission(sales: Double, pct: Double): Double = sales * pct / 100
    fun simpleInterest(p: Double, annualRate: Double, years: Double): Double = p * annualRate / 100 * years
    fun installmentTotal(price: Double, downPct: Double, months: Int, monthlyFeePct: Double): Pair<Double, Double> {
        val fin = price * (1 - downPct / 100); val total = fin * (1 + monthlyFeePct / 100 * months)
        return (if (months > 0) total / months else 0.0) to (price * downPct / 100 + total)
    }
    fun minOnlyPayoff(balance: Double, annualRate: Double, minPct: Double, floor: Double): Pair<Int, Double> {
        var b = balance; var m = 0; var paid = 0.0; val r = annualRate / 1200
        while (b > 0.01 && m < 1200) { val pay = maxOf(b * minPct / 100, floor).coerceAtMost(b + b * r); b = b + b * r - pay; paid += pay; m++ }
        return m to paid
    }
    fun dailyBudget(balance: Double, daysLeft: Int): Double = if (daysLeft <= 0) 0.0 else balance / daysLeft
    fun goldValue(grams: Double, karat: Int, price24: Double): Double = grams * karat / 24.0 * price24
    fun rentShare(rent: Double, shares: List<Double>): List<Double> = B3.splitUneven(rent, shares)
    fun downPayment(price: Double, pct: Double): Double = price * pct / 100
    fun carYearCost(fuelPerMonth: Double, insuranceYear: Double, serviceYear: Double, licenseYear: Double): Double = fuelPerMonth * 12 + insuranceYear + serviceYear + licenseYear
    fun lateFee(amount: Double, pctPerMonth: Double, months: Double): Double = amount * pctPerMonth / 100 * months
    fun retireTarget(monthlyNeed: Double, withdrawPct: Double): Double = if (withdrawPct <= 0) 0.0 else monthlyNeed * 12 / (withdrawPct / 100)
    fun monthsToDouble(annualRate: Double): Int? = if (annualRate <= 0) null else ceil(ln2 / kotlin.math.ln(1 + annualRate / 1200)).toInt()
    private val ln2 = kotlin.math.ln(2.0)

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("fv", "🌱 قيمة ادخارك مستقبلًا", listOf("مبلغ البداية", "ادخار شهري", "عائد سنوي ٪", "سنين")) { v -> "هتبقى ${fm(futureValue(v[0], v[1], v[2], v[3]))} ج (من دفعك ${fm(v[0] + v[1] * v[3] * 12)} ج)" },
        B1.Calc("sr", "💰 نسبة الادخار", listOf("الدخل", "المصروف")) { v -> "بتدخر ${fm(savingsRate(v[0], v[1]))}٪ من دخلك" },
        B1.Calc("dti", "🏦 نسبة الديون للدخل", listOf("أقساط الشهر", "الدخل")) { v -> val d = dti(v[0], v[1]); "${fm(d)}٪ " + if (d > 40) "(عالية، حاول تقللها)" else if (d > 30) "(مقبولة بحذر)" else "(كويسة)" },
        B1.Calc("aff", "🧮 أقصى قرض تقدر عليه", listOf("أقصى قسط شهري", "فايدة سنوية ٪", "عدد الشهور")) { v -> "حوالي ${fm(affordableLoan(v[0], v[1], v[2].toInt()))} ج" },
        B1.Calc("fms", "✂️ أول قسط: فايدة وأصل", listOf("المتبقي", "فايدة سنوية ٪", "القسط")) { v -> val (i, p) = firstMonthSplit(v[0], v[1], v[2]); "فايدة ${fm(i)} ج، من الأصل ${fm(p)} ج" },
        B1.Calc("up", "🛒 سعر الوحدة", listOf("السعر", "الكمية (جرام/لتر/قطعة)")) { v -> "الوحدة بـ ${fm(unitPrice(v[0], v[1]))} ج" },
        B1.Calc("up2", "🛒 أي عبوة أوفر", listOf("سعر أ", "كمية أ", "سعر ب", "كمية ب")) { v -> val a = unitPrice(v[0], v[1]); val b = unitPrice(v[2], v[3]); if (a < b) "أ أوفر (${fm(a)} مقابل ${fm(b)})" else if (b < a) "ب أوفر (${fm(b)} مقابل ${fm(a)})" else "متساويين" },
        B1.Calc("mg", "📈 هامش الربح", listOf("التكلفة", "سعر البيع")) { v -> "الهامش ${fm(margin(v[0], v[1]))}٪ والزيادة على التكلفة ${fm(markup(v[0], v[1]))}٪ والربح ${fm(v[1] - v[0])} ج" },
        B1.Calc("cm", "🤝 العمولة", listOf("المبيعات", "النسبة ٪")) { v -> "${fm(commission(v[0], v[1]))} ج" },
        B1.Calc("si", "➕ فايدة بسيطة", listOf("المبلغ", "فايدة سنوية ٪", "سنين")) { v -> val i = simpleInterest(v[0], v[1], v[2]); "الفايدة ${fm(i)} ج والإجمالي ${fm(v[0] + i)} ج" },
        B1.Calc("it", "🧾 تقسيط بمصاريف شهرية", listOf("السعر", "مقدم ٪", "شهور", "مصاريف شهرية ٪")) { v -> val (m, t) = installmentTotal(v[0], v[1], v[2].toInt(), v[3]); "القسط ${fm(m)} ج، إجمالي ما هتدفعه ${fm(t)} ج (زيادة ${fm(t - v[0])} ج)" },
        B1.Calc("min", "💳 سداد الحد الأدنى بس", listOf("رصيد الكارت", "فايدة سنوية ٪", "الحد الأدنى ٪", "أقل مبلغ")) { v -> val (m, p) = minOnlyPayoff(v[0], v[1], v[2], v[3]); "هتخلص بعد $m شهر وهتدفع ${fm(p)} ج (فايدة ${fm(p - v[0])} ج)" },
        B1.Calc("db", "📅 ميزانية اليوم", listOf("الرصيد المتاح", "الأيام الباقية")) { v -> "تصرف ${fm(dailyBudget(v[0], v[1].toInt()))} ج في اليوم" },
        B1.Calc("gold", "🥇 قيمة دهبك", listOf("الجرامات", "العيار", "سعر جرام عيار ٢٤")) { v -> "${fm(goldValue(v[0], v[1].toInt(), v[2]))} ج" },
        B1.Calc("dp", "🏠 المقدم", listOf("السعر", "نسبة المقدم ٪")) { v -> "المقدم ${fm(downPayment(v[0], v[1]))} ج والباقي ${fm(v[0] - downPayment(v[0], v[1]))} ج" },
        B1.Calc("car", "🚗 تكلفة العربية في السنة", listOf("بنزين شهري", "تأمين سنوي", "صيانة سنوية", "ترخيص سنوي")) { v -> val y = carYearCost(v[0], v[1], v[2], v[3]); "${fm(y)} ج في السنة (${fm(y / 12)} ج في الشهر)" },
        B1.Calc("lf", "⏰ غرامة تأخير", listOf("المبلغ", "غرامة شهرية ٪", "شهور التأخير")) { v -> "${fm(lateFee(v[0], v[1], v[2]))} ج" },
        B1.Calc("rt", "🏖️ المبلغ المطلوب للمعاش", listOf("احتياجك الشهري", "نسبة السحب السنوي ٪")) { v -> "تحتاج حوالي ${fm(retireTarget(v[0], v[1]))} ج" },
        B1.Calc("md", "✌️ شهور تضاعف الفلوس", listOf("العائد السنوي ٪")) { v -> val m = monthsToDouble(v[0]); if (m == null) "اكتب عائد أكبر من صفر" else "$m شهر (${fm(m / 12.0)} سنة)" }
    )
}

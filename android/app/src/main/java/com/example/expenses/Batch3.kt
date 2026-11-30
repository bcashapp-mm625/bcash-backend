package com.example.expenses

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow

object B3 {
    fun fm(x: Double): String = if (x.isNaN() || x.isInfinite()) "-" else String.format(java.util.Locale.US, "%,.2f", x)

    /** شهور سداد دين بقسط ثابت وفايدة سنوية. null لو القسط مش كفاية. */
    fun payoffMonths(balance: Double, annualRate: Double, payment: Double): Int? {
        if (balance <= 0) return 0
        val r = annualRate / 1200
        if (payment <= balance * r) return null
        if (r == 0.0) return ceil(balance / payment).toInt()
        return ceil(-ln(1 - balance * r / payment) / ln(1 + r)).toInt()
    }

    /** تحدي ٥٢ أسبوع: مجموع الادخار لو بدأت بمبلغ وزودت كل أسبوع. */
    fun weekChallenge(start: Double, step: Double, weeks: Int): Double = (0 until weeks).sumOf { start + step * it }

    fun emergencyMonths(savings: Double, monthlyExpense: Double): Double = if (monthlyExpense <= 0) 0.0 else savings / monthlyExpense

    fun convert(amount: Double, rate: Double): Double = amount * rate

    fun tipSplit(bill: Double, tipPct: Double, people: Int): Double = if (people <= 0) 0.0 else bill * (1 + tipPct / 100) / people

    fun discountAfter(price: Double, d1: Double, d2: Double): Double = price * (1 - d1 / 100) * (1 - d2 / 100)

    fun vat(amount: Double, pct: Double, includes: Boolean): Pair<Double, Double> =
        if (includes) { val net = amount / (1 + pct / 100); net to amount - net } else amount to amount * pct / 100

    fun fuelCost(km: Double, kmPerLiter: Double, pricePerLiter: Double): Double = if (kmPerLiter <= 0) 0.0 else km / kmPerLiter * pricePerLiter

    fun rule503020(income: Double): Triple<Double, Double, Double> = Triple(income * 0.5, income * 0.3, income * 0.2)

    fun yearsToGoal(goal: Double, saved: Double, monthly: Double, annualRate: Double): Int? {
        if (goal <= saved) return 0
        var b = saved; val r = annualRate / 1200
        for (m in 1..1200) { b = b * (1 + r) + monthly; if (b >= goal) return m }
        return null
    }

    fun rule72(rate: Double): Double = if (rate <= 0) 0.0 else 72 / rate

    fun hourlyWage(monthly: Double, hoursPerDay: Double, daysPerWeek: Double): Double {
        val h = hoursPerDay * daysPerWeek * 52 / 12; return if (h <= 0) 0.0 else monthly / h
    }

    fun costPerUse(price: Double, uses: Double): Double = if (uses <= 0) 0.0 else price / uses

    fun inflationAdjust(amount: Double, rate: Double, years: Double): Double = amount / (1 + rate / 100).pow(years)

    fun splitUneven(total: Double, shares: List<Double>): List<Double> { val s = shares.sum(); return if (s <= 0) emptyList() else shares.map { total * it / s } }

    fun breakEven(fixed: Double, price: Double, varCost: Double): Double? = if (price <= varCost) null else fixed / (price - varCost)

    fun percentChange(a: Double, b: Double): Double? = if (a == 0.0) null else (b - a) / abs(a) * 100

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("payoff", "⏳ هتخلص الدين امتى", listOf("الدين", "الفايدة السنوية ٪", "القسط الشهري")) { v ->
            val m = payoffMonths(v[0], v[1], v[2]); if (m == null) "القسط أقل من الفايدة الشهرية، الدين مش هيخلص" else "${m} شهر (حوالي ${fm(m / 12.0)} سنة)، إجمالي المدفوع ${fm(m * v[2])} ج"
        },
        B1.Calc("w52", "📆 تحدي الادخار الأسبوعي", listOf("المبلغ في الأسبوع الأول", "الزيادة كل أسبوع", "عدد الأسابيع")) { v -> "هتجمع ${fm(weekChallenge(v[0], v[1], v[2].toInt()))} ج" },
        B1.Calc("emg", "🛟 كفاية صندوق الطوارئ", listOf("مدخراتك", "مصروفك الشهري")) { v ->
            val m = emergencyMonths(v[0], v[1]); "مدخراتك تكفي ${fm(m)} شهر. " + if (m >= 6) "ممتاز" else "الأفضل توصل ٦ شهور (ناقص ${fm(v[1] * 6 - v[0])} ج)"
        },
        B1.Calc("fx", "💱 تحويل عملة بسعر بتكتبه", listOf("المبلغ", "سعر الصرف")) { v -> "${fm(convert(v[0], v[1]))}" },
        B1.Calc("tip", "🍽️ تقسيم الفاتورة مع البقشيش", listOf("الفاتورة", "بقشيش ٪", "عدد الأشخاص")) { v -> "على الفرد ${fm(tipSplit(v[0], v[1], v[2].toInt()))} ج" },
        B1.Calc("d2", "🏷️ خصمين ورا بعض", listOf("السعر", "الخصم الأول ٪", "الخصم التاني ٪")) { v -> val p = discountAfter(v[0], v[1], v[2]); "السعر النهائي ${fm(p)} ج (وفرت ${fm(v[0] - p)} ج)" },
        B1.Calc("vat", "🧾 ضريبة القيمة المضافة (السعر شامل)", listOf("المبلغ الشامل", "النسبة ٪")) { v -> val (n, t) = vat(v[0], v[1], true); "الصافي ${fm(n)} ج، الضريبة ${fm(t)} ج" },
        B1.Calc("vat2", "🧾 إضافة ضريبة على سعر", listOf("المبلغ", "النسبة ٪")) { v -> val (n, t) = vat(v[0], v[1], false); "الضريبة ${fm(t)} ج، الإجمالي ${fm(n + t)} ج" },
        B1.Calc("fuel", "⛽ تكلفة رحلة بالبنزين", listOf("المسافة كم", "كم لكل لتر", "سعر اللتر")) { v -> "التكلفة ${fm(fuelCost(v[0], v[1], v[2]))} ج" },
        B1.Calc("r503020", "🥧 قاعدة ٥٠/٣٠/٢٠", listOf("دخلك الشهري")) { v -> val (a, b, c) = rule503020(v[0]); "أساسيات ${fm(a)} ج\nرغبات ${fm(b)} ج\nادخار ${fm(c)} ج" },
        B1.Calc("goaly", "🎯 امتى توصل لهدفك", listOf("الهدف", "الموجود", "ادخار شهري", "عائد سنوي ٪")) { v ->
            val m = yearsToGoal(v[0], v[1], v[2], v[3]); if (m == null) "مش هتوصل بالأرقام دي" else "بعد $m شهر (${fm(m / 12.0)} سنة)"
        },
        B1.Calc("r72", "✌️ قاعدة ال٧٢", listOf("العائد السنوي ٪")) { v -> "فلوسك بتتضاعف كل ${fm(rule72(v[0]))} سنة تقريبًا" },
        B1.Calc("hw", "⏱️ سعر ساعة شغلك", listOf("المرتب الشهري", "ساعات اليوم", "أيام الأسبوع")) { v -> "ساعتك بـ ${fm(hourlyWage(v[0], v[1], v[2]))} ج" },
        B1.Calc("cpu", "👟 تكلفة الاستخدام الواحد", listOf("السعر", "عدد مرات الاستخدام")) { v -> "كل استخدام بـ ${fm(costPerUse(v[0], v[1]))} ج" },
        B1.Calc("infl", "📉 قيمة المبلغ بعد التضخم", listOf("المبلغ", "التضخم السنوي ٪", "السنين")) { v -> "قوته الشرائية بعد ${fm(v[2])} سنة تساوي ${fm(inflationAdjust(v[0], v[1], v[2]))} ج النهارده" },
        B1.Calc("be", "⚖️ نقطة التعادل", listOf("تكاليف ثابتة", "سعر البيع", "تكلفة الوحدة")) { v -> val b = breakEven(v[0], v[1], v[2]); if (b == null) "سعر البيع لازم يكون أكبر من التكلفة" else "لازم تبيع ${ceil(b).toInt()} وحدة" },
        B1.Calc("pc", "📊 نسبة التغيير", listOf("القيمة القديمة", "القيمة الجديدة")) { v -> val p = percentChange(v[0], v[1]); if (p == null) "القديمة مينفعش صفر" else "التغيير ${fm(p)}٪" },
        B1.Calc("sp3", "👥 قسمة على 3 بحصص", listOf("الإجمالي", "حصة ١", "حصة ٢", "حصة ٣")) { v -> splitUneven(v[0], v.drop(1)).joinToString("\n") { "${fm(it)} ج" } }
    )
}

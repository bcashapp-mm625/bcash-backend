package com.example.expenses

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/** الدفعة 1: تحليلات + بحث ذكي + حاسبات مالية. منطق نقي بدون أندرويد عشان نختبره. */
object B1 {
    fun f(v: Double): String = String.format(Locale.US, "%,.2f", v)
    fun f0(v: Double): String = String.format(Locale.US, "%,.0f", v)

    fun norm(s: String): String = s.map {
        when (it) {
            in '٠'..'٩' -> '0' + (it - '٠')
            'أ', 'إ', 'آ' -> 'ا'
            'ى' -> 'ي'
            'ة' -> 'ه'
            else -> it
        }
    }.joinToString("").lowercase(Locale.ROOT)

    private fun cal(ms: Long): Calendar = Calendar.getInstance().also { it.timeInMillis = ms }
    private fun dayKey(ms: Long): Int { val c = cal(ms); return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR) }
    private val dayNames = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

    data class Insight(val title: String, val text: String)

    // ---------- 1..25 تحليلات ----------
    fun insights(all: List<Tx>, now: Long = System.currentTimeMillis()): List<Insight> {
        val out = all.filter { it.type == "OUT" }
        val inn = all.filter { it.type == "IN" }
        val r = ArrayList<Insight>()
        if (all.isEmpty()) return listOf(Insight("لسه مفيش عمليات", "أول ما تظهر عمليات هتلاقي هنا تحليلات كاملة."))
        val nowC = cal(now)
        val ym = nowC.get(Calendar.YEAR) * 12 + nowC.get(Calendar.MONTH)
        fun ymOf(t: Tx): Int { val c = cal(t.date); return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) }
        val outM = out.filter { ymOf(it) == ym }
        val inM = inn.filter { ymOf(it) == ym }
        val outPrev = out.filter { ymOf(it) == ym - 1 }
        val inPrev = inn.filter { ymOf(it) == ym - 1 }
        val day = nowC.get(Calendar.DAY_OF_MONTH)
        val dim = nowC.getActualMaximum(Calendar.DAY_OF_MONTH)

        r += Insight("أكبر ٥ مصروفات", out.sortedByDescending { it.amount }.take(5).joinToString("\n") { "• ${f(it.amount)} ج، ${it.party.ifBlank { it.sender }}" }.ifBlank { "لا يوجد" })
        val byParty = out.filter { it.party.isNotBlank() }.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }
        r += Insight("أكتر الجهات اللي صرفت عليها", byParty.entries.sortedByDescending { it.value }.take(5).joinToString("\n") { "• ${it.key}: ${f(it.value)} ج" }.ifBlank { "مفيش أسماء مسجلة" })
        val inParty = inn.filter { it.party.isNotBlank() }.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }
        r += Insight("أكبر مصادر الدخل", inParty.entries.sortedByDescending { it.value }.take(5).joinToString("\n") { "• ${it.key}: ${f(it.value)} ج" }.ifBlank { "مفيش أسماء مسجلة" })
        val dow = DoubleArray(7); out.forEach { dow[cal(it.date).get(Calendar.DAY_OF_WEEK) - 1] += it.amount }
        val maxD = dow.indices.maxByOrNull { dow[it] } ?: 0
        r += Insight("أغلى يوم في الأسبوع", if (dow.sum() <= 0) "لا يوجد" else "${dayNames[maxD]} (${f(dow[maxD])} ج)\n" + dayNames.indices.joinToString("، ") { dayNames[it] + " " + f0(dow[it]) })
        val hr = DoubleArray(24); out.forEach { hr[cal(it.date).get(Calendar.HOUR_OF_DAY)] += it.amount }
        val maxH = hr.indices.maxByOrNull { hr[it] } ?: 0
        r += Insight("ساعة الذروة", if (hr.sum() <= 0) "لا يوجد" else "أكتر صرف الساعة $maxH:00 (${f(hr[maxH])} ج)")
        val avg = if (day > 0) outM.sumOf { it.amount } / day else 0.0
        r += Insight("متوسط الصرف اليومي", "${f(avg)} ج في اليوم هذا الشهر")
        r += Insight("توقع آخر الشهر", "لو كملت بنفس المعدل هتصرف حوالي ${f(avg * dim)} ج (باقي ${dim - day} يوم)")
        val a = outM.sumOf { it.amount }; val b = outPrev.sumOf { it.amount }
        r += Insight("مقارنة بالشهر الماضي", if (b <= 0) "مفيش بيانات للشهر الماضي" else "الصرف ${f(a)} ج مقابل ${f(b)} ج (${if (a >= b) "+" else ""}${f0((a - b) / b * 100)}٪)")
        val ii = inM.sumOf { it.amount }
        r += Insight("معدل الادخار هذا الشهر", if (ii <= 0) "مفيش دخل مسجل هذا الشهر" else "${f0((ii - a) / ii * 100)}٪ (دخل ${f(ii)} - صرف ${f(a)})")
        val spendDays = out.map { dayKey(it.date) }.toSet()
        var streak = 0; val c0 = cal(now)
        while (streak < 400 && dayKey(c0.timeInMillis) !in spendDays) { streak++; c0.add(Calendar.DAY_OF_YEAR, -1) }
        r += Insight("أيام متتالية بدون صرف", if (streak == 0) "صرفت النهارده" else "$streak يوم")
        val byDay = out.groupBy { dayKey(it.date) }.mapValues { e -> e.value.sumOf { it.amount } }
        val top = byDay.maxByOrNull { it.value }
        r += Insight("أعلى يوم صرف", if (top == null) "لا يوجد" else "${f(top.value)} ج في يوم واحد")
        val feeRe = Regex("رسوم[^0-9٠-٩]{0,20}([0-9٠-٩]+(?:[.,][0-9٠-٩]+)?)")
        val fees = all.mapNotNull { t -> feeRe.find(t.body)?.groupValues?.get(1)?.let { norm(it).replace(",", ".").toDoubleOrNull() } }.filter { it in 0.01..500.0 }
        r += Insight("رسوم اتخصمت", if (fees.isEmpty()) "مفيش رسوم ظاهرة في الرسائل" else "${fees.size} عملية، إجمالي ${f(fees.sum())} ج")
        val sorted = out.sortedBy { it.date }
        var dups = 0
        for (i in 1 until sorted.size) { val p = sorted[i - 1]; val q = sorted[i]; if (abs(p.amount - q.amount) < 0.001 && q.date - p.date < 10 * 60_000 && p.party == q.party) dups++ }
        r += Insight("عمليات مكررة محتملة", if (dups == 0) "مفيش" else "$dups عملية زي اللي قبلها بأقل من ١٠ دقايق")
        val round = out.count { it.amount % 10 == 0.0 }
        r += Insight("مصروفات بأرقام مدورة", if (out.isEmpty()) "لا يوجد" else "${f0(round * 100.0 / out.size)}٪ من العمليات من مضاعفات ١٠")
        val wk = (0 until 4).map { w ->
            val to = now - w * 7L * 86_400_000; val from = to - 7L * 86_400_000
            val i2 = inn.filter { it.date in from until to }.sumOf { it.amount }; val o2 = out.filter { it.date in from until to }.sumOf { it.amount }
            "الأسبوع -$w: ${f0(i2 - o2)} ج"
        }
        r += Insight("صافي آخر ٤ أسابيع", wk.joinToString("\n"))
        val micro = out.filter { it.amount < 20 }
        r += Insight("مصروفات صغيرة (أقل من ٢٠ ج)", "${micro.size} عملية بإجمالي ${f(micro.sumOf { it.amount })} ج")
        r += Insight("متوسط حجم العملية", "صرف ${f(if (out.isEmpty()) 0.0 else out.sumOf { it.amount } / out.size)} ج، دخل ${f(if (inn.isEmpty()) 0.0 else inn.sumOf { it.amount } / inn.size)} ج")
        val med = out.map { it.amount }.sorted().let { if (it.isEmpty()) 0.0 else if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
        r += Insight("وسيط المصروف", "نص عملياتك أقل من ${f(med)} ج")
        val we = out.filter { val d = cal(it.date).get(Calendar.DAY_OF_WEEK); d == Calendar.FRIDAY || d == Calendar.SATURDAY }.sumOf { it.amount }
        val tot = out.sumOf { it.amount }
        r += Insight("الجمعة والسبت", if (tot <= 0) "لا يوجد" else "${f0(we * 100 / tot)}٪ من صرفك في الجمعة والسبت")
        val early = out.filter { cal(it.date).get(Calendar.DAY_OF_MONTH) <= 10 }.sumOf { it.amount }
        r += Insight("أول ١٠ أيام في الشهر", if (tot <= 0) "لا يوجد" else "${f0(early * 100 / tot)}٪ من صرفك بيحصل فيها")
        val byW = out.groupBy { Wallets.detect(it.sender, it.body) }.mapValues { e -> e.value.sumOf { it.amount } }
        r += Insight("الصرف حسب المحفظة", byW.entries.sortedByDescending { it.value }.joinToString("\n") { "• ${it.key}: ${f(it.value)} ج" }.ifBlank { "لا يوجد" })
        val bigIn = inn.maxByOrNull { it.amount }
        r += Insight("أكبر مبلغ استلمته", if (bigIn == null) "لا يوجد" else "${f(bigIn.amount)} ج من ${bigIn.party.ifBlank { bigIn.sender }}")
        val y = nowC.get(Calendar.YEAR)
        val yOut = out.filter { cal(it.date).get(Calendar.YEAR) == y }.sumOf { it.amount }; val yIn = inn.filter { cal(it.date).get(Calendar.YEAR) == y }.sumOf { it.amount }
        r += Insight("مجموع السنة", "دخل ${f(yIn)} ج، صرف ${f(yOut)} ج، صافي ${f(yIn - yOut)} ج")
        r += Insight("عدد الجهات", "تعاملت مع ${all.map { it.party }.filter { it.isNotBlank() }.toSet().size} جهة مختلفة")
        val ip = inPrev.sumOf { it.amount }
        r += Insight("دخل الشهر مقابل الماضي", if (ip <= 0) "مفيش دخل للشهر الماضي" else "${f(ii)} ج مقابل ${f(ip)} ج")
        return r
    }

    // ---------- بحث ذكي ----------
    data class Query(val type: String?, val min: Double?, val max: Double?, val from: Long?, val to: Long?, val words: List<String>)

    fun parseQuery(q: String, now: Long = System.currentTimeMillis()): Query {
        var s = " " + norm(q) + " "
        var type: String? = null
        if (Regex("صرفت|دفعت|خرج|ارسلت|مصروف").containsMatchIn(s)) type = "OUT"
        if (Regex("استلمت|دخل|وصلني|وصل|حولولي|ايراد").containsMatchIn(s)) type = "IN"
        var min: Double? = null
        var max: Double? = null
        val mn = Regex("(?:اكتر من|اكبر من|اكثر من|>)\\s*([0-9]+(?:\\.[0-9]+)?)").find(s)
        if (mn != null) { min = mn.groupValues[1].toDouble(); s = s.replace(mn.value, " ") }
        val mx = Regex("(?:اقل من|اصغر من|<)\\s*([0-9]+(?:\\.[0-9]+)?)").find(s)
        if (mx != null) { max = mx.groupValues[1].toDouble(); s = s.replace(mx.value, " ") }
        val c = cal(now); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        val today = c.timeInMillis; val day = 86_400_000L
        var from: Long? = null
        var to: Long? = null
        fun rm(x: String) { s = s.replace(x, " ") }
        when {
            s.contains("الشهر اللي فات") || s.contains("الشهر الماضي") || s.contains("الشهر الفايت") -> {
                val a = cal(today); a.set(Calendar.DAY_OF_MONTH, 1); val e = a.timeInMillis; a.add(Calendar.MONTH, -1); from = a.timeInMillis; to = e
                rm("الشهر اللي فات"); rm("الشهر الماضي"); rm("الشهر الفايت")
            }
            s.contains("الشهر") -> {
                val a = cal(today); a.set(Calendar.DAY_OF_MONTH, 1); from = a.timeInMillis; to = now + day; rm("الشهر ده"); rm("هذا الشهر"); rm("الشهر")
            }
            s.contains("امبارح") || s.contains("امس") -> { from = today - day; to = today; rm("امبارح"); rm("امس") }
            s.contains("النهارده") || s.contains("اليوم") -> { from = today; to = now + day; rm("النهارده"); rm("اليوم") }
            s.contains("الاسبوع") -> { from = today - 6 * day; to = now + day; rm("الاسبوع") }
            s.contains("السنه") -> { val a = cal(today); a.set(Calendar.DAY_OF_YEAR, 1); from = a.timeInMillis; to = now + day; rm("السنه") }
        }
        val stop = setOf("كام", "انا", "كل", "في", "من", "علي", "على", "ال", "عمليات", "عمليه", "مبلغ", "فلوس", "ج", "جنيه", "صرفت", "دفعت", "خرج", "ارسلت", "مصروف", "استلمت", "دخل", "وصلني", "وصل", "حولولي", "ايراد", "ده", "دي")
        val words = s.trim().split(Regex("\\s+")).filter { it.length >= 2 && it !in stop }
        return Query(type, min, max, from, to, words)
    }

    fun search(all: List<Tx>, q: String, now: Long = System.currentTimeMillis()): List<Tx> {
        val p = parseQuery(q, now)
        val lo = p.min; val hi = p.max; val fr = p.from; val tt = p.to
        return all.filter { t ->
            (p.type == null || t.type == p.type) &&
                (lo == null || t.amount > lo) && (hi == null || t.amount < hi) &&
                (fr == null || t.date >= fr) && (tt == null || t.date < tt) &&
                p.words.all { w -> norm(t.party).contains(w) || norm(t.sender).contains(w) || norm(Wallets.detect(t.sender, t.body)).contains(w) || norm(t.body).contains(w) }
        }.sortedByDescending { it.date }
    }

    // ---------- حاسبات ----------
    fun loanPayment(principal: Double, annualPct: Double, months: Int): Double {
        if (months <= 0) return 0.0
        val r = annualPct / 100 / 12
        return if (r == 0.0) principal / months else principal * r / (1 - (1 + r).pow(-months))
    }
    fun futureValueMonthly(monthly: Double, annualPct: Double, years: Double): Double {
        val r = annualPct / 100 / 12; val n = (years * 12).toInt()
        return if (r == 0.0) monthly * n else monthly * (((1 + r).pow(n) - 1) / r)
    }
    fun compound(principal: Double, annualPct: Double, years: Double, perYear: Int = 12): Double = principal * (1 + annualPct / 100 / perYear).pow(perYear * years)
    fun monthsToGoal(target: Double, current: Double, monthly: Double): Int? = if (monthly <= 0) null else if (current >= target) 0 else Math.ceil((target - current) / monthly).toInt()
    fun goldValue(grams: Double, karat: Double, price24: Double): Double = grams * karat / 24.0 * price24
    fun zakat(savings: Double, goldPrice24: Double): Pair<Boolean, Double> {
        val nisab = 85 * goldPrice24
        val due = nisab > 0 && savings >= nisab
        return due to (if (due) savings * 0.025 else 0.0)
    }
    fun vatAdd(x: Double, pct: Double = 14.0) = x * (1 + pct / 100)
    fun vatRemove(x: Double, pct: Double = 14.0) = x / (1 + pct / 100)
    fun payoffMonths(balance: Double, annualPct: Double, payment: Double): Int? {
        val r = annualPct / 100 / 12; var b = balance; var n = 0
        if (payment <= b * r) return null
        while (b > 0 && n < 1200) { b = b * (1 + r) - payment; n++ }
        return n
    }

    class Calc(val id: String, val title: String, val labels: List<String>, val run: (List<Double>) -> String)

    val calcs: List<Calc> = listOf(
        Calc("loan", "🏦 قسط قرض", listOf("مبلغ القرض", "الفائدة السنوية ٪", "عدد الشهور")) { v ->
            val m = loanPayment(v[0], v[1], v[2].toInt()); val tot = m * v[2].toInt()
            "القسط الشهري: ${f(m)} ج\nالإجمالي: ${f(tot)} ج\nإجمالي الفوائد: ${f(tot - v[0])} ج"
        },
        Calc("cd", "📜 عائد شهادة ادخار", listOf("المبلغ", "العائد السنوي ٪", "المدة بالسنين")) { v ->
            val fv = compound(v[0], v[1], v[2], 1)
            "القيمة في النهاية (عائد سنوي): ${f(fv)} ج\nالربح: ${f(fv - v[0])} ج\nعائد شهري تقريبي: ${f(v[0] * v[1] / 100 / 12)} ج"
        },
        Calc("save", "🐖 ادخار شهري منتظم", listOf("المبلغ الشهري", "العائد السنوي ٪", "المدة بالسنين")) { v ->
            val fv = futureValueMonthly(v[0], v[1], v[2]); val dep = v[0] * v[2] * 12
            "هتجمع: ${f(fv)} ج\nمن ادخارك: ${f(dep)} ج\nالعائد: ${f(fv - dep)} ج"
        },
        Calc("goal", "🎯 امتى هوصل لهدفي", listOf("الهدف", "معاك دلوقتي", "هتحوش كام في الشهر")) { v ->
            val m = monthsToGoal(v[0], v[1], v[2])
            if (m == null) "لازم مبلغ شهري أكبر من صفر" else if (m == 0) "وصلت للهدف بالفعل" else "حوالي $m شهر (${f(m / 12.0)} سنة)"
        },
        Calc("gold", "🥇 قيمة الذهب", listOf("الوزن بالجرام", "العيار (24/21/18)", "سعر جرام 24")) { v ->
            "القيمة: ${f(goldValue(v[0], v[1], v[2]))} ج\nسعر جرام عيار ${v[1].toInt()}: ${f(v[1] / 24 * v[2])} ج"
        },
        Calc("zakat", "🕌 زكاة المال", listOf("مدخراتك (حال عليها الحول)", "سعر جرام ذهب 24")) { v ->
            val (due, z) = zakat(v[0], v[1])
            "النصاب: ${f(85 * v[1])} ج (٨٥ جرام ذهب ٢٤)\n" + if (due) "الزكاة المستحقة: ${f(z)} ج (٢٫٥٪)" else "المبلغ أقل من النصاب، مفيش زكاة"
        },
        Calc("fx", "💱 تحويل عملة", listOf("المبلغ", "سعر العملة بالجنيه")) { v ->
            "${f(v[0])} × ${f(v[1])} = ${f(v[0] * v[1])} ج"
        },
        Calc("vat", "🧾 ضريبة القيمة المضافة ١٤٪", listOf("المبلغ")) { v ->
            "بعد إضافة الضريبة: ${f(vatAdd(v[0]))} ج\nقبل الضريبة (لو المبلغ شامل): ${f(vatRemove(v[0]))} ج"
        },
        Calc("disc", "🏷 خصم", listOf("السعر", "الخصم ٪")) { v -> "بعد الخصم: ${f(v[0] * (1 - v[1] / 100))} ج\nوفرت: ${f(v[0] * v[1] / 100)} ج" },
        Calc("pct", "📈 نسبة التغير", listOf("القيمة القديمة", "القيمة الجديدة")) { v ->
            if (v[0] == 0.0) "القيمة القديمة لازم تكون أكبر من صفر" else "التغير: ${f((v[1] - v[0]) / v[0] * 100)}٪"
        },
        Calc("rule", "⚖️ تقسيم المرتب ٥٠/٣٠/٢٠", listOf("المرتب")) { v ->
            "احتياجات (٥٠٪): ${f(v[0] * .5)} ج\nرغبات (٣٠٪): ${f(v[0] * .3)} ج\nادخار وديون (٢٠٪): ${f(v[0] * .2)} ج"
        },
        Calc("emerg", "🛟 صندوق الطوارئ", listOf("مصروفك الشهري", "عدد شهور الأمان")) { v -> "محتاج تجمع: ${f(v[0] * v[1])} ج" },
        Calc("infl", "🎈 أثر التضخم", listOf("المبلغ", "التضخم السنوي ٪", "بعد كام سنة")) { v ->
            val worth = v[0] / (1 + v[1] / 100).pow(v[2])
            "${f(v[0])} ج بعد ${v[2].toInt()} سنة قوتها الشرائية زي ${f(worth)} ج النهارده\nلازم يبقى معاك ${f(v[0] * (1 + v[1] / 100).pow(v[2]))} ج وقتها عشان تشتري نفس الحاجة"
        },
        Calc("unit", "⚖️ مقارنة سعر الوحدة", listOf("سعر أ", "كمية أ", "سعر ب", "كمية ب")) { v ->
            if (v[1] <= 0 || v[3] <= 0) "الكميات لازم تكون أكبر من صفر" else {
                val a = v[0] / v[1]; val b = v[2] / v[3]
                "أ: ${f(a)} للوحدة\nب: ${f(b)} للوحدة\n" + if (a < b) "أ أوفر بـ ${f0((b - a) / b * 100)}٪" else if (b < a) "ب أوفر بـ ${f0((a - b) / a * 100)}٪" else "نفس السعر"
            }
        },
        Calc("hours", "⏱ ساعات شغل لشراء حاجة", listOf("سعر الحاجة", "مرتبك الشهري", "ساعات الشغل في الشهر")) { v ->
            if (v[1] <= 0 || v[2] <= 0) "اكتب مرتب وساعات صح" else "ساعة شغلك بـ ${f(v[1] / v[2])} ج، يعني محتاج ${f(v[0] / (v[1] / v[2]))} ساعة شغل"
        },
        Calc("daily", "📅 حد الصرف اليومي", listOf("باقي من الميزانية", "باقي كام يوم")) { v ->
            if (v[1] <= 0) "اكتب عدد أيام أكبر من صفر" else "تقدر تصرف ${f(v[0] / v[1])} ج في اليوم"
        },
        Calc("w52", "🗓 تحدي ادخار ٥٢ أسبوع", listOf("ابدأ بكام في الأسبوع الأول")) { v ->
            "هتوفر في آخر السنة: ${f(v[0] * 52 * 53 / 2)} ج (آخر أسبوع ${f(v[0] * 52)} ج)"
        },
        Calc("cash", "🛍 تقسيط ولا كاش", listOf("السعر كاش", "القسط الشهري", "عدد الشهور")) { v ->
            val tot = v[1] * v[2]
            if (v[0] <= 0) "اكتب السعر" else "إجمالي التقسيط: ${f(tot)} ج\nالفرق عن الكاش: ${f(tot - v[0])} ج (${f((tot - v[0]) / v[0] * 100)}٪)"
        },
        Calc("trip", "⛽ تكلفة مشوار بالعربية", listOf("المسافة كم", "كم لكل لتر", "سعر اللتر")) { v ->
            if (v[1] <= 0) "اكتب استهلاك العربية" else "هتحتاج ${f(v[0] / v[1])} لتر، التكلفة ${f(v[0] / v[1] * v[2])} ج"
        },
        Calc("payoff", "⛓ سداد دين بفائدة", listOf("رصيد الدين", "الفائدة السنوية ٪", "هتسدد كام في الشهر")) { v ->
            val n = payoffMonths(v[0], v[1], v[2])
            if (n == null) "القسط أقل من الفائدة الشهرية، الدين مش هيخلص" else "هتخلص بعد $n شهر (${f(n / 12.0)} سنة)"
        },
        Calc("card", "💳 فايدة كارت ائتمان", listOf("الرصيد", "الفائدة الشهرية ٪", "كام شهر")) { v ->
            val x = v[0] * (1 + v[1] / 100).pow(v[2]); "هيبقى عليك ${f(x)} ج، فوائد ${f(x - v[0])} ج لو معدفعتش"
        },
        Calc("rent", "🏠 إيجار مناسب", listOf("دخلك الشهري")) { v -> "الإيجار المناسب (٣٠٪): ${f(v[0] * .3)} ج كحد أقصى" },
        Calc("simple", "➕ فائدة بسيطة", listOf("المبلغ", "الفائدة السنوية ٪", "السنين")) { v ->
            "الفائدة: ${f(v[0] * v[1] / 100 * v[2])} ج، الإجمالي ${f(v[0] + v[0] * v[1] / 100 * v[2])} ج"
        },
        Calc("r72", "⏳ قاعدة ٧٢", listOf("العائد السنوي ٪")) { v ->
            if (v[0] <= 0) "اكتب عائد أكبر من صفر" else "فلوسك بتتضاعف في حوالي ${f(72 / v[0])} سنة"
        },
        Calc("margin", "📦 هامش الربح", listOf("التكلفة", "سعر البيع")) { v ->
            if (v[1] <= 0 || v[0] <= 0) "اكتب أرقام صح" else "الربح: ${f(v[1] - v[0])} ج\nنسبة على التكلفة: ${f((v[1] - v[0]) / v[0] * 100)}٪\nهامش على البيع: ${f((v[1] - v[0]) / v[1] * 100)}٪"
        },
        Calc("dca", "📊 متوسط سعر الشراء", listOf("كمية ١", "سعر ١", "كمية ٢", "سعر ٢")) { v ->
            val q = v[0] + v[2]; if (q <= 0) "اكتب كميات" else "متوسط السعر: ${f((v[0] * v[1] + v[2] * v[3]) / q)} ج"
        },
        Calc("roundup", "🪙 ادخار الفكة", listOf("عدد العمليات في الشهر", "متوسط الفكة لكل عملية")) { v ->
            "هتوفر ${f(v[0] * v[1])} ج في الشهر، ${f(v[0] * v[1] * 12)} ج في السنة"
        },
        Calc("bill", "👥 تقسيم مصاريف الشقة", listOf("إجمالي المصاريف", "عدد الشركاء")) { v ->
            if (v[1] <= 0) "اكتب عدد الشركاء" else "نصيب كل واحد: ${f(v[0] / v[1])} ج"
        }
    )

    // ---------- تصدير JSON كامل (نسخة احتياطية مقروءة) ----------
    fun exportJson(all: List<Tx>, now: Long = System.currentTimeMillis()): String {
        val a = org.json.JSONArray()
        all.sortedBy { it.date }.forEach {
            a.put(org.json.JSONObject().put("date", it.date).put("type", it.type).put("amount", it.amount).put("party", it.party).put("sender", it.sender).put("phone", it.phone).put("body", it.body))
        }
        return org.json.JSONObject().put("app", "B Cash").put("exported_at", now).put("count", all.size).put("transactions", a).toString(2)
    }
}

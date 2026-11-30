package com.example.expenses

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** الدفعة 2: كشف رسائل النصب، دورة المرتب، تحليلات أعمق، حاسبات إضافية. منطق نقي. */
object B2 {
    private fun f(v: Double) = B1.f(v)
    private fun f0(v: Double) = B1.f0(v)
    private fun cal(ms: Long): Calendar = Calendar.getInstance().also { it.timeInMillis = ms }

    // ---------- كشف النصب ----------
    data class ScamResult(val score: Int, val level: String, val reasons: List<String>)

    private val urlRx = Regex("(https?://|www\\.|\\b[a-z0-9-]+\\.(?:com|net|org|xyz|top|click|info|online|site|link|shop|live)\\b)", RegexOption.IGNORE_CASE)
    private val shortRx = Regex("(bit\\.ly|tinyurl|t\\.co/|cutt\\.ly|rb\\.gy|is\\.gd|shorturl|goo\\.gl|ow\\.ly)", RegexOption.IGNORE_CASE)
    private val oddTldRx = Regex("\\.(xyz|top|click|online|site|link|live|icu|cc|tk|ml|ga)\\b", RegexOption.IGNORE_CASE)
    private val prizeRx = Regex("مبروك|فزت|جائزه|جايزه|ربحت|سحب علي|هديه مجانيه|congratulations|you won|winner|prize", RegexOption.IGNORE_CASE)
    private val secretRx = Regex("(ارسل|ابعت|ادخل|اكتب|زود|حدث|confirm|send|enter|update).{0,25}(الرقم السري|كلمه السر|كلمه المرور|pin|cvv|otp|رمز التحقق|رقم البطاقه|رقم الكارت|بيانات)", RegexOption.IGNORE_CASE)
    private val urgentRx = Regex("فورا|حالا|خلال \\d+ ساعه|اخر فرصه|عاجل|urgent|immediately|within \\d+ hours", RegexOption.IGNORE_CASE)
    private val threatRx = Regex("سيتم (ايقاف|تجميد|اغلاق|الغاء)|تم (ايقاف|تجميد|تعليق|حظر)|حسابك (موقوف|مجمد|معلق)|suspend|blocked|locked", RegexOption.IGNORE_CASE)
    private val feeRx = Regex("(رسوم|مصاريف|ضريبه).{0,20}(لاستلام|للاستلام|لتحويل|لسحب|لفتح)|ادفع.{0,15}(لتستلم|لاستلام)", RegexOption.IGNORE_CASE)
    private val contactRx = Regex("(واتس|whatsapp|اتصل|كلم|تواصل).{0,20}(\\+?\\d{9,13})", RegexOption.IGNORE_CASE)
    private val brandRx = Regex("فودافون|vodafone|اتصالات|etisalat|اورنج|orange|انستا ?باي|instapay|البنك|bank|بنك|cib|nbe|مصر|visa|mastercard|ماستر", RegexOption.IGNORE_CASE)

    fun scam(raw: String): ScamResult {
        val t = B1.norm(raw)
        var s = 0
        val r = ArrayList<String>()
        val hasUrl = urlRx.containsMatchIn(t)
        if (hasUrl) { s += 25; r += "فيها رابط. البنوك والمحافظ الرسمية نادرًا بتبعت روابط للدخول" }
        if (shortRx.containsMatchIn(t)) { s += 20; r += "رابط مختصر بيخفي الوجهة الحقيقية" }
        if (oddTldRx.containsMatchIn(t)) { s += 15; r += "الرابط بنهاية غريبة (.xyz .top ...)" }
        if (prizeRx.containsMatchIn(t)) { s += 30; r += "كلام عن جايزة أو سحب أو ربح" }
        if (secretRx.containsMatchIn(t)) { s += 45; r += "بتطلب منك الرقم السري أو الكود أو بيانات الكارت. مفيش جهة رسمية بتطلب كده" }
        if (urgentRx.containsMatchIn(t)) { s += 15; r += "استعجال عشان تتصرف من غير تفكير" }
        if (threatRx.containsMatchIn(t)) { s += 20; r += "تهديد بإيقاف أو تجميد الحساب" }
        if (feeRx.containsMatchIn(t)) { s += 30; r += "بتطلب رسوم عشان تستلم فلوس" }
        if (contactRx.containsMatchIn(t)) { s += 10; r += "بتطلب تتواصل على رقم واتساب أو موبايل" }
        if (hasUrl && brandRx.containsMatchIn(t)) { s += 15; r += "بتنتحل اسم جهة معروفة وفيها رابط" }
        val sc = s.coerceAtMost(100)
        val level = when { sc >= 60 -> "خطر عالي" ; sc >= 30 -> "مشبوهة" ; else -> "عادية" }
        return ScamResult(sc, level, r)
    }

    // ---------- دورة المرتب ----------
    /** بداية ونهاية الدورة اللي بتبدأ يوم startDay من الشهر (بيتظبط لآخر يوم لو الشهر أقصر) */
    fun cycle(now: Long, startDay: Int): Pair<Long, Long> {
        val sd = startDay.coerceIn(1, 28)
        val c = cal(now); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        if (c.get(Calendar.DAY_OF_MONTH) < sd) c.add(Calendar.MONTH, -1)
        c.set(Calendar.DAY_OF_MONTH, sd)
        val from = c.timeInMillis
        c.add(Calendar.MONTH, 1)
        return from to c.timeInMillis
    }

    fun cycleSummary(all: List<Tx>, now: Long, startDay: Int): List<B1.Insight> {
        val (from, to) = cycle(now, startDay)
        val prevFrom = cycle(from - 1, startDay).first
        val cur = all.filter { it.date in from until to }
        val prev = all.filter { it.date in prevFrom until from }
        val out = cur.filter { it.type == "OUT" }.sumOf { it.amount }
        val inn = cur.filter { it.type == "IN" }.sumOf { it.amount }
        val outPrev = prev.filter { it.type == "OUT" }.sumOf { it.amount }
        val dayMs = 86_400_000.0
        val elapsed = Math.max(1.0, Math.ceil((now - from) / dayMs))
        val total = Math.round((to - from) / dayMs).toDouble()
        val left = Math.max(0.0, total - elapsed)
        val rate = out / elapsed
        val res = ArrayList<B1.Insight>()
        res += B1.Insight("دورة المرتب الحالية", "من ${fmtDay(from)} إلى ${fmtDay(to - 1)}: دخل ${f(inn)} ج، صرف ${f(out)} ج، صافي ${f(inn - out)} ج")
        res += B1.Insight("توقع آخر الدورة", "بمعدل ${f(rate)} ج في اليوم هتصرف ${f(rate * total)} ج في الدورة (باقي ${f0(left)} يوم)")
        res += B1.Insight("مقارنة بالدورة الماضية", if (outPrev <= 0) "مفيش بيانات للدورة الماضية" else "الصرف ${f(out)} ج مقابل ${f(outPrev)} ج في نفس الدورة (${if (out >= outPrev) "+" else ""}${f0((out - outPrev) / outPrev * 100)}٪)")
        res += B1.Insight("لو عايز تنهي الدورة بنفس صرف الماضية", if (outPrev <= 0 || left <= 0) "لا يوجد" else "تقدر تصرف ${f(Math.max(0.0, (outPrev - out) / left))} ج في اليوم لحد آخر الدورة")
        return res
    }
    private fun fmtDay(ms: Long): String { val c = cal(ms); return "${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}" }

    // ---------- تحليلات أعمق ----------
    private fun ym(ms: Long): Int { val c = cal(ms); return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) }

    fun monthlyOut(all: List<Tx>, nowYm: Int, months: Int = 12): List<Pair<Int, Double>> =
        (months - 1 downTo 0).map { k -> val m = nowYm - k; m to all.filter { it.type == "OUT" && ym(it.date) == m }.sumOf { it.amount } }

    fun deeper(all: List<Tx>, now: Long, tags: (Tx) -> List<String>, subs: List<Sub>): List<B1.Insight> {
        val r = ArrayList<B1.Insight>()
        if (all.isEmpty()) return listOf(B1.Insight("لسه مفيش عمليات", "أول ما تظهر عمليات هتلاقي التحليلات هنا."))
        val nowYm = ym(now)
        val mo = monthlyOut(all, nowYm)
        r += B1.Insight("صرف آخر ١٢ شهر", mo.joinToString("\n") { (m, v) -> "${(m % 12) + 1}/${m / 12}: ${f0(v)} ج" })
        val nz = mo.filter { it.second > 0 }
        if (nz.size >= 2) {
            val best = nz.minByOrNull { it.second }!!; val worst = nz.maxByOrNull { it.second }!!
            r += B1.Insight("أوفر وأغلى شهر", "أوفر: ${(best.first % 12) + 1}/${best.first / 12} (${f0(best.second)} ج)\nأغلى: ${(worst.first % 12) + 1}/${worst.first / 12} (${f0(worst.second)} ج)")
        }
        val last3 = mo.takeLast(4).dropLast(1).map { it.second }.filter { it > 0 }
        if (last3.isNotEmpty()) r += B1.Insight("متوسط آخر ٣ شهور", "${f(last3.average())} ج في الشهر (الشهر الحالي ${f(mo.last().second)} ج)")
        val inc = (0 until 6).map { k -> all.filter { it.type == "IN" && ym(it.date) == nowYm - 1 - k }.sumOf { it.amount } }.filter { it > 0 }
        if (inc.size >= 3) {
            val mean = inc.average(); val sd = sqrt(inc.map { (it - mean) * (it - mean) }.average())
            val cv = if (mean > 0) sd / mean * 100 else 0.0
            r += B1.Insight("استقرار الدخل", "متوسط ${f(mean)} ج، التذبذب ${f0(cv)}٪ (${if (cv < 15) "ثابت" else if (cv < 40) "متوسط" else "متذبذب، حافظ على احتياطي أكبر"})")
        }
        val out = all.filter { it.type == "OUT" }
        val med = out.map { it.amount }.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }
        val bigLimit = Math.max(med * 3, 1.0)
        val big = out.filter { it.amount >= bigLimit && now - it.date < 30 * 86_400_000L }.sortedByDescending { it.amount }.take(5)
        r += B1.Insight("مصروفات كبيرة آخر ٣٠ يوم", if (big.isEmpty()) "مفيش" else "حد الكبير عندك ${f0(bigLimit)} ج\n" + big.joinToString("\n") { "• ${f(it.amount)} ج، ${it.party.ifBlank { it.sender }}" })
        if (subs.isNotEmpty()) r += B1.Insight("تكلفة الاشتراكات في السنة", "${subs.size} اشتراك، ${f(subs.sumOf { it.amount })} ج في الشهر = ${f(subs.sumOf { it.amount } * 12)} ج في السنة")
        val byTag = HashMap<String, Double>()
        out.forEach { t -> tags(t).forEach { g -> byTag[g] = (byTag[g] ?: 0.0) + t.amount } }
        r += B1.Insight("الصرف حسب الوسوم", if (byTag.isEmpty()) "مفيش وسوم. ضيف وسم لأي عملية وهتشوف هنا المجاميع" else byTag.entries.sortedByDescending { it.value }.take(8).joinToString("\n") { "• ${it.key}: ${f(it.value)} ج" })
        val cur = out.filter { ym(it.date) == nowYm }.filter { it.party.isNotBlank() }.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }
        val prev = out.filter { ym(it.date) == nowYm - 1 }.filter { it.party.isNotBlank() }.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }
        val newOnes = cur.keys - prev.keys
        r += B1.Insight("جهات جديدة الشهر ده", if (newOnes.isEmpty()) "مفيش" else newOnes.take(8).joinToString("، "))
        val grow = cur.filter { (k, v) -> (prev[k] ?: 0.0) > 0 && v > prev[k]!! * 1.5 }.entries.sortedByDescending { it.value - prev[it.key]!! }.take(3)
        r += B1.Insight("جهات صرفك عليها زاد", if (grow.isEmpty()) "مفيش زيادة كبيرة" else grow.joinToString("\n") { "• ${it.key}: ${f0(prev[it.key]!!)} ← ${f0(it.value)} ج" })
        val topP = out.filter { it.party.isNotBlank() }.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.take(3)
        if (topP.isNotEmpty()) {
            val months = Math.max(1.0, ((now - (out.minOf { it.date })) / 86_400_000.0 / 30.0))
            r += B1.Insight("لو قللت ١٠٪ من أكبر ٣ جهات", "هتوفر حوالي ${f(topP.sumOf { it.value } * 0.10 / months * 12)} ج في السنة")
        }
        val wk0 = out.filter { now - it.date < 7 * 86_400_000L }.sumOf { it.amount }
        val wk1 = out.filter { now - it.date in (7 * 86_400_000L) until (14 * 86_400_000L) }.sumOf { it.amount }
        r += B1.Insight("سرعة الصرف", "آخر ٧ أيام ${f(wk0)} ج مقابل ${f(wk1)} ج في الأسبوع اللي قبله")
        val dom = IntArray(32); out.forEach { dom[cal(it.date).get(Calendar.DAY_OF_MONTH)]++ }
        val bd = (1..31).maxByOrNull { dom[it] } ?: 1
        r += B1.Insight("أكتر يوم في الشهر بتصرف فيه", "يوم $bd (${dom[bd]} عملية في كل التاريخ)")
        return r
    }

    fun digest(all: List<Tx>, now: Long): String {
        val week = all.filter { now - it.date < 7 * 86_400_000L }
        val i = week.filter { it.type == "IN" }.sumOf { it.amount }; val o = week.filter { it.type == "OUT" }
        val top = o.sortedByDescending { it.amount }.firstOrNull()
        val sb = StringBuilder("ملخص أسبوعي من B Cash\n")
        sb.append("دخل: ${f(i)} ج\nصرف: ${f(o.sumOf { it.amount })} ج (${o.size} عملية)\nالصافي: ${f(i - o.sumOf { it.amount })} ج\n")
        if (top != null) sb.append("أكبر مصروف: ${f(top.amount)} ج ${top.party.ifBlank { top.sender }}\n")
        return sb.toString()
    }

    /** حد صرف شهري لكل محفظة: بيرجع سطور الحالة */
    fun walletLimits(all: List<Tx>, now: Long, limits: Map<String, Double>): String {
        if (limits.isEmpty()) return "ضيف حد شهري لمحفظة وهتشوف هنا اللي صرفته"
        val nowYm = ym(now)
        return limits.entries.joinToString("\n") { (w, lim) ->
            val spent = all.filter { it.type == "OUT" && ym(it.date) == nowYm && Wallets.detect(it.sender, it.body) == w }.sumOf { it.amount }
            val p = if (lim > 0) spent / lim * 100 else 0.0
            "• $w: ${f0(spent)} من ${f0(lim)} ج (${f0(p)}٪) ${if (p >= 100) "⛔ تعديت" else if (p >= 80) "⚠️ قربت" else "✅"}"
        }
    }

    /** دفتر الديون بين الأصحاب: كل صف (اسم، مبلغ، اتجاه) اتجاه "ليا" أو "عليا" */
    fun ledger(rows: List<List<String>>): String {
        val net = LinkedHashMap<String, Double>()
        rows.forEach { r ->
            val n = r.getOrElse(0) { "" }.trim(); val a = B1.norm(r.getOrElse(1) { "" }).replace(",", ".").toDoubleOrNull() ?: return@forEach
            if (n.isBlank()) return@forEach
            net[n] = (net[n] ?: 0.0) + if (r.getOrElse(2) { "" }.contains("عليا")) -a else a
        }
        if (net.isEmpty()) return "مفيش ديون مسجلة"
        val owedToMe = net.values.filter { it > 0 }.sum(); val iOwe = -net.values.filter { it < 0 }.sum()
        return "ليا ${f(owedToMe)} ج، عليا ${f(iOwe)} ج\n" + net.entries.joinToString("\n") { (k, v) -> "• $k: " + if (v > 0) "هيدفعلك ${f(v)} ج" else if (v < 0) "هتدفعله ${f(-v)} ج" else "متصفي" }
    }

    // ---------- حاسبات ٢ ----------
    /** معدل الفائدة السنوي الفعلي لتقسيط: سعر كاش، قسط شهري، عدد أشهر (بحث ثنائي) */
    fun installmentApr(cash: Double, monthly: Double, months: Int): Double? {
        if (cash <= 0 || monthly <= 0 || months <= 0 || monthly * months <= cash) return null
        var lo = 0.0; var hi = 5.0
        repeat(80) {
            val mid = (lo + hi) / 2
            val pv = if (mid == 0.0) monthly * months else monthly * (1 - (1 + mid).pow(-months)) / mid
            if (pv > cash) lo = mid else hi = mid
        }
        return ((1 + (lo + hi) / 2).pow(12) - 1) * 100
    }

    val calcs: List<B1.Calc> = listOf(
        B1.Calc("apr", "🔍 الفايدة الحقيقية للتقسيط", listOf("السعر كاش", "القسط الشهري", "عدد الشهور")) { v ->
            val a = installmentApr(v[0], v[1], v[2].toInt()); if (a == null) "القسط × الشهور لازم يكون أكبر من سعر الكاش" else "الفايدة السنوية الفعلية حوالي ${f(a)}٪"
        },
        B1.Calc("cagr", "📐 معدل النمو السنوي (CAGR)", listOf("القيمة في البداية", "القيمة في النهاية", "عدد السنين")) { v ->
            if (v[0] <= 0 || v[2] <= 0) "اكتب أرقام صح" else "المعدل: ${f(((v[1] / v[0]).pow(1 / v[2]) - 1) * 100)}٪ في السنة"
        },
        B1.Calc("roi", "💹 العائد على الاستثمار", listOf("اللي دفعته", "اللي رجعلك")) { v -> if (v[0] <= 0) "اكتب المبلغ" else "الربح ${f(v[1] - v[0])} ج، العائد ${f((v[1] - v[0]) / v[0] * 100)}٪" },
        B1.Calc("cmp", "⚔️ مقارنة قرضين", listOf("مبلغ", "فايدة أ ٪", "شهور أ", "فايدة ب ٪", "شهور ب")) { v ->
            val a = B1.loanPayment(v[0], v[1], v[2].toInt()); val b = B1.loanPayment(v[0], v[3], v[4].toInt())
            val ta = a * v[2].toInt(); val tb = b * v[4].toInt()
            "أ: قسط ${f(a)} ج، إجمالي ${f(ta)} ج\nب: قسط ${f(b)} ج، إجمالي ${f(tb)} ج\n" + if (ta < tb) "أ أوفر بـ ${f(tb - ta)} ج" else if (tb < ta) "ب أوفر بـ ${f(ta - tb)} ج" else "متساويين"
        },
        B1.Calc("early", "⚡ وفر فوايد بسداد مبكر", listOf("رصيد القرض الحالي", "الفائدة السنوية ٪", "القسط الشهري", "دفعة إضافية شهريًا")) { v ->
            val a = B1.payoffMonths(v[0], v[1], v[2]); val b = B1.payoffMonths(v[0], v[1], v[2] + v[3])
            if (a == null || b == null) "القسط لازم يكون أكبر من الفائدة الشهرية" else {
                val ia = a * v[2] - v[0]; val ib = b * (v[2] + v[3]) - v[0]
                "من $a شهر لـ $b شهر\nتوفر ${f(ia - ib)} ج فوايد تقريبًا"
            }
        },
        B1.Calc("afford", "🧱 أقصى قسط تتحمله", listOf("دخلك الشهري", "أقساطك الحالية")) { v -> "حد آمن (٣٥٪ من الدخل): ${f(Math.max(0.0, v[0] * .35 - v[1]))} ج قسط جديد كحد أقصى" },
        B1.Calc("hourly", "🕒 من ساعة لشهر", listOf("سعر الساعة", "ساعات في الأسبوع")) { v -> "الشهر: ${f(v[0] * v[1] * 52 / 12)} ج، السنة: ${f(v[0] * v[1] * 52)} ج" },
        B1.Calc("ot", "⏰ أوفر تايم", listOf("المرتب الشهري", "ساعات الأوفر تايم", "المعامل (1.35 / 1.7 / 2)")) { v -> "قيمة الساعة ${f(v[0] / 30 / 8)} ج، الأوفر تايم ${f(v[0] / 30 / 8 * v[1] * v[2])} ج" },
        B1.Calc("freel", "🧑‍💻 سعر الفريلانسر", listOf("المرتب اللي عايزه شهريًا", "مصاريف شهرية", "ساعات فعلية في الشهر")) { v -> if (v[2] <= 0) "اكتب الساعات" else "سعر الساعة: ${f((v[0] + v[1]) / v[2])} ج (قبل أي ضرايب)" },
        B1.Calc("carkm", "🚗 تكلفة الكيلو بالعربية", listOf("بنزين شهريًا", "صيانة وتأمين شهريًا", "كم في الشهر")) { v -> if (v[2] <= 0) "اكتب الكيلومترات" else "تكلفة الكيلو: ${f((v[0] + v[1]) / v[2])} ج" },
        B1.Calc("rvb", "🏘 إيجار ولا شراء (٥ سنين)", listOf("الإيجار الشهري", "ثمن الشقة", "الدفعة المقدمة", "فايدة الأقساط ٪", "سنين التقسيط")) { v ->
            val rent = v[0] * 60; val loan = v[1] - v[2]; val m = B1.loanPayment(loan, v[3], (v[4] * 12).toInt()); val paid5 = m * 60 + v[2]
            "إيجار ٥ سنين: ${f(rent)} ج\nشراء: قسط ${f(m)} ج، مدفوع في ٥ سنين ${f(paid5)} ج (بتبقى ملكك)"
        },
        B1.Calc("plan", "🗓 خطة لهدف في موعد", listOf("الهدف", "معاك دلوقتي", "باقي كام شهر", "العائد السنوي ٪")) { v ->
            val r = v[3] / 100 / 12; val n = v[2].toInt(); if (n <= 0) "اكتب شهور أكبر من صفر" else {
                val need = if (r == 0.0) (v[0] - v[1]) / n else (v[0] - v[1] * (1 + r).pow(n)) * r / ((1 + r).pow(n) - 1)
                "محتاج تحوش ${f(Math.max(0.0, need))} ج في الشهر"
            }
        },
        B1.Calc("raise", "🆙 الزيادة اللي تعوض التضخم", listOf("مرتبك", "التضخم ٪")) { v -> "محتاج مرتب ${f(v[0] * (1 + v[1] / 100))} ج (زيادة ${f(v[0] * v[1] / 100)} ج) عشان قوتك الشرائية متقلش" },
        B1.Calc("util", "💳 استخدام الكارت الائتماني", listOf("الرصيد المستخدم", "حد الكارت")) { v -> if (v[1] <= 0) "اكتب الحد" else "الاستخدام ${f(v[0] / v[1] * 100)}٪ ${if (v[0] / v[1] > 0.3) "(أعلى من ٣٠٪ المفضلة)" else "(كويس)"}" },
        B1.Calc("be", "⚖️ نقطة التعادل", listOf("تكاليف ثابتة", "سعر الوحدة", "تكلفة متغيرة للوحدة")) { v -> if (v[1] <= v[2]) "سعر البيع لازم يكون أعلى من التكلفة" else "تحتاج تبيع ${f0(Math.ceil(v[0] / (v[1] - v[2])))} وحدة عشان تتعادل" },
        B1.Calc("spread", "🔁 فرق سعر الصرف", listOf("المبلغ بالعملة", "سعر الشراء", "سعر البيع")) { v -> "الفرق: ${f(v[0] * (v[2] - v[1]))} ج (${f(if (v[1] == 0.0) 0.0 else (v[2] - v[1]) / v[1] * 100)}٪)" },
        B1.Calc("making", "💍 مصنعية الذهب", listOf("الوزن جرام", "سعر الجرام", "المصنعية للجرام")) { v -> "السعر الكامل: ${f(v[0] * (v[1] + v[2]))} ج\nالمصنعية: ${f(v[0] * v[2])} ج (${f(if (v[1] == 0.0) 0.0 else v[2] / v[1] * 100)}٪ من السعر)، مبتسترجعش في إعادة البيع غالبًا" },
        B1.Calc("fire", "🔥 رقم الاستقلال المالي", listOf("مصروفك الشهري")) { v -> "تحتاج حوالي ${f(v[0] * 12 * 25)} ج (قاعدة ٢٥ ضعف المصروف السنوي)" },
        B1.Calc("latte", "☕ أثر المصروف اليومي الصغير", listOf("بتصرف كام في اليوم", "عائد سنوي لو استثمرته ٪", "سنين")) { v ->
            "في السنة ${f(v[0] * 365)} ج\nلو استثمرتها شهريًا هتبقى ${f(B1.futureValueMonthly(v[0] * 30, v[1], v[2]))} ج بعد ${v[2].toInt()} سنة"
        },
        B1.Calc("stack", "🏷 خصمين فوق بعض", listOf("السعر", "خصم أول ٪", "خصم تاني ٪")) { v ->
            val p = v[0] * (1 - v[1] / 100) * (1 - v[2] / 100); "بعد الخصمين: ${f(p)} ج (الخصم الفعلي ${f((1 - p / v[0]) * 100)}٪)"
        },
        B1.Calc("share", "🧮 نسبة من الدخل", listOf("المبلغ", "دخلك الشهري")) { v -> if (v[1] <= 0) "اكتب الدخل" else "${f(v[0] / v[1] * 100)}٪ من دخلك" },
        B1.Calc("hajj", "🕋 ادخار لمصروف كبير", listOf("التكلفة", "عدد السنين")) { v -> if (v[1] <= 0) "اكتب السنين" else "${f(v[0] / (v[1] * 12))} ج في الشهر (من غير عائد)" },
        B1.Calc("tuition", "🎓 مصاريف مدارس", listOf("مصاريف الطفل في السنة", "عدد الأطفال", "زيادة سنوية ٪", "كام سنة")) { v ->
            var tot = 0.0; var cur = v[0] * v[1]; for (i in 0 until v[3].toInt()) { tot += cur; cur *= 1 + v[2] / 100 }; "إجمالي ${v[3].toInt()} سنين: ${f(tot)} ج (محتاج ${f(tot / (v[3] * 12))} ج في الشهر)"
        },
        B1.Calc("avg", "📏 متوسط ٣ أرقام", listOf("رقم ١", "رقم ٢", "رقم ٣")) { v -> "المتوسط ${f(v.average())}، الأكبر ${f(v.max())}، الأصغر ${f(v.min())}" },
        B1.Calc("elec", "💡 تكلفة جهاز كهرباء", listOf("القدرة بالواط", "ساعات التشغيل يوميًا", "سعر الكيلوواط")) { v ->
            val kwh = v[0] / 1000 * v[1] * 30; "استهلاك ${f(kwh)} كيلوواط شهريًا = ${f(kwh * v[2])} ج في الشهر"
        }
    )
}

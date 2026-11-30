package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

/** level: 0 معلومة، 1 تنبيه، 2 مهم/تحذير، 3 إيجابي */
data class Advice(val key: String, val icon: String, val title: String, val text: String, val level: Int)

object Advisor {
    private const val DAY = 86_400_000L
    private fun fmt(v: Double) = "%,.0f".format(Locale.US, v)
    private fun dayStart(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private fun monthStartOf(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private fun median(l: List<Double>): Double { val s = l.sorted(); return if (s.isEmpty()) 0.0 else if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

    fun advise(list: List<Tx>, budget: Double, goals: List<Goal>, balances: Map<String, Double>, now: Long = System.currentTimeMillis()): List<Advice> {
        if (list.isEmpty()) return listOf(Advice("empty", "👋", "ابدأ من هنا", "اضغط \"استيراد الرسائل\" من الإعدادات وهنرتب لك فلوسك لوحدنا. بعدها هتلاقي هنا نصايح يومية عن صرفك.", 0))
        val out = list.filter { it.type == "OUT" }
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val day = cal.get(Calendar.DAY_OF_MONTH); val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val ms = monthStartOf(now)
        val res = mutableListOf<Advice>()

        // 1) ميزانية
        val spent = out.filter { it.date >= ms }.sumOf { it.amount }
        if (budget > 0) {
            val fc = Insights.forecast(spent, now)
            if (spent >= budget) res += Advice("budget", "⚠", "عديت ميزانية الشهر", "صرفت ${fmt(spent)} من ${fmt(budget)} ج. حاول تأجل أي صرف مش ضروري لحد أول الشهر.", 2)
            else if (fc > budget) {
                val allow = Insights.dailyAllowance(budget, spent, now)
                res += Advice("budget", "📈", "هتعدي الميزانية بالمعدل ده", "لو كملت بنفس المعدل هتوصل ${fmt(fc)} ج (أكتر بـ ${fmt(fc - budget)}). متزودش عن ${fmt(allow)} ج في اليوم.", 2)
            } else res += Advice("budget", "✅", "ماشي كويس", "تقدر تصرف ${fmt(Insights.dailyAllowance(budget, spent, now))} ج النهارده من غير ما تعدي ميزانيتك.", 3)
        } else {
            val sug = Insights.suggestBudget(list, now)
            if (sug > 0) res += Advice("nobudget", "🎯", "حدد ميزانية شهرية", "بناءً على صرفك اللي فات الميزانية المناسبة حوالي ${fmt(sug)} ج. تقدر تعتمدها من كارت الميزانية.", 1)
        }

        // 2) عملية كبيرة غير معتادة النهارده
        val today0 = dayStart(now)
        val base = out.filter { it.date in (today0 - 60 * DAY) until today0 }
        if (base.size >= 5) {
            val med = median(base.map { it.amount })
            val big = out.filter { it.date >= today0 }.filter { it.amount >= maxOf(200.0, 3 * med) }.maxByOrNull { it.amount }
            if (big != null) res += Advice("unusual", "🔔", "عملية كبيرة مش معتادة", "${fmt(big.amount)} ج" + (if (big.party.isNotBlank()) " لـ ${big.party}" else "") + " النهارده، أكتر بكتير من المعتاد عندك (حوالي ${fmt(med)} ج). لو مش انت، راجع حسابك.", 2)
        }

        // 3) فئة زادت عن نفس الفترة الشهر اللي فات
        val lastMs = monthStartOf(ms - 1)
        val curCat = out.filter { it.date >= ms }.groupBy { Category.of(it) }.mapValues { e -> e.value.sumOf { it.amount } }
        val prevCat = out.filter { it.date in lastMs until (lastMs + (day.toLong()) * DAY) }.groupBy { Category.of(it) }.mapValues { e -> e.value.sumOf { it.amount } }
        val jump = curCat.filter { (c, v) -> v >= 300 && (prevCat[c] ?: 0.0) > 0 && v >= 1.3 * prevCat[c]!! }.maxByOrNull { (c, v) -> v - prevCat[c]!! }
        if (jump != null) { val p = prevCat[jump.key]!!; res += Advice("catjump", "📊", "صرفك على ${jump.key} زاد", "زاد ${(100 * (jump.value - p) / p).toInt()}% عن نفس الفترة الشهر اللي فات (${fmt(jump.value)} ج بدل ${fmt(p)} ج).", 1) }

        // 4) نصيحة توفير
        val disc = listOf("🍔 أكل وشراب", "🛍 تسوق", "🚗 مواصلات")
        val top = curCat.filterKeys { it in disc }.maxByOrNull { it.value }
        if (top != null && day >= 5) {
            val proj = top.value / day * days
            if (proj >= 300) res += Advice("save", "💡", "فرصة توفير", "بالمعدل الحالي هتصرف ${fmt(proj)} ج على ${top.key} الشهر ده. لو قللتها 20% توفر حوالي ${fmt(Math.round(proj * 0.2 / 10.0) * 10.0)} ج.", 1)
        }

        // 5) ملخص أسبوعي
        val w1 = out.filter { it.date >= now - 7 * DAY }.sumOf { it.amount }
        val w0 = out.filter { it.date in (now - 14 * DAY) until (now - 7 * DAY) }.sumOf { it.amount }
        if (w1 > 0 || w0 > 0) {
            val t = if (w0 <= 0) "صرفت ${fmt(w1)} ج آخر 7 أيام." else if (w1 <= w0) "صرفت ${fmt(w1)} ج آخر 7 أيام، أقل بـ ${fmt(w0 - w1)} ج من الأسبوع اللي قبله. كمل كده." else "صرفت ${fmt(w1)} ج آخر 7 أيام، أكتر بـ ${fmt(w1 - w0)} ج من الأسبوع اللي قبله."
            res += Advice("week", "🗓", "ملخص الأسبوع", t, if (w0 > 0 && w1 <= w0) 3 else 0)
        }

        // 6) أهداف مربوطة بسلوك التوفير الفعلي
        val g = goals.firstOrNull { it.saved < it.target }
        if (g != null) {
            val from = now - 28 * DAY
            val net = list.filter { it.date >= from }.sumOf { if (it.type == "IN") it.amount else -it.amount }
            val weekly = net / 4
            val rem = g.target - g.saved
            res += if (weekly > 0) Advice("goal", "🎯", "هدفك: ${g.name}", "فاضل ${fmt(rem)} ج. بمعدل فايضك الأخير (${fmt(weekly)} ج في الأسبوع) هتحققه بعد حوالي ${Math.ceil(rem / weekly).toInt()} أسبوع.", 0)
            else Advice("goal", "🎯", "هدفك: ${g.name}", "فاضل ${fmt(rem)} ج، بس صرفك آخر شهر أعلى من دخلك. قلل مصاريف عشان تقدر توفر.", 1)
        }

        // 7) رصيد قليل
        balances.filter { it.value in 0.0..100.0 }.forEach { (w, v) -> res += Advice("low_$w", "🪫", "رصيد $w قليل", "الرصيد ${fmt(v)} ج بس. اشحن أو حوّل قبل ما تحتاجه.", 1) }

        // 8) دفعات متكررة قربت
        Insights.compute(list, now).recurring.forEach { r ->
            val dd = Insights.daysUntil(r.next, now)
            if (dd in 0..3) res += Advice("due_${r.party}", "⏰", "دفعة ${r.party} قربت", "بتدفع ${fmt(r.amount)} ج كل شهر، والدفعة الجاية خلال ${if (dd == 0) "النهارده" else "$dd يوم"}. جهّز المبلغ.", 2)
        }
        return res.sortedByDescending { if (it.level == 3) 0 else it.level }
    }

    /** إشعار يومي (مرة في اليوم بعد 9 الصبح): أهم التنبيهات + ملخص الأسبوع يوم الجمعة */
    fun dailyNotify(c: Context) {
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.HOUR_OF_DAY) < 9) return
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        val key = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        if (sp.getInt("daily_key", 0) == key) return
        sp.edit().putInt("daily_key", key).apply()
        val list = kotlinx.coroutines.runBlocking { DupReview.visible(c, AppDb.get(c).dao().snapshot()) }
        val adv = advise(list, BudgetStore.get(c), Goals.load(c), Wallets.load(c).mapValues { it.value.first })
        val pick = adv.filter { it.level == 2 && it.key != "unusual" }.take(2) + (if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) adv.filter { it.key == "week" } else emptyList())
        pick.forEach { Notify.push(c, it.icon + " " + it.title, it.text) }
    }
}

@Composable
fun SmartTodayCard(list: List<Tx>) {
    val ctx = LocalContext.current
    val adv = remember(list) { Advisor.advise(list, BudgetStore.get(ctx), Goals.load(ctx), Wallets.load(ctx).mapValues { it.value.first }) }
    if (adv.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    val shown = if (all) adv else adv.take(3)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Text("النهارده تعرف إيه", fontWeight = FontWeight.Bold)
        shown.forEach { a ->
            val col = when (a.level) { 2 -> Th.c(0xFFE5484D); 1 -> Th.c(0xFFF59F00); 3 -> Color(0xFF0B9E6F); else -> Th.c(0xFF3D5A54) }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                Text(a.icon, fontSize = 18.sp, modifier = Modifier.padding(end = 8.dp))
                Column { Text(a.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = col); Text(a.text, fontSize = 12.sp, color = Th.c(0xFF3D5A54), lineHeight = 18.sp) }
            }
        }
        if (adv.size > 3) TextButton(onClick = { all = !all }) { Text(if (all) "إخفاء" else "كل النصايح (${adv.size})", fontSize = 11.sp) }
    }
}

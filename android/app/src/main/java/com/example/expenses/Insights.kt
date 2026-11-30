package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

data class Recurring(val party: String, val amount: Double, val times: Int, val next: Long = 0L)
data class InsightData(val thisMonth: Double, val lastMonth: Double, val top: List<Pair<String, Double>>, val recurring: List<Recurring>)

object Insights {
    private fun ym(ms: Long): Int { val c = Calendar.getInstance().apply { timeInMillis = ms }; return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) }

    fun compute(list: List<Tx>, now: Long = System.currentTimeMillis()): InsightData {
        val cur = ym(now)
        val out = list.filter { it.type == "OUT" }
        val thisM = out.filter { ym(it.date) == cur }
        val lastM = out.filter { ym(it.date) == cur - 1 }
        val top = thisM.groupBy { Category.of(it) }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.take(3).map { it.key to it.value }
        // دفع متكرر: نفس الطرف ونفس المبلغ في 3 شهور مختلفة على الأقل
        val rec = out.filter { it.party.isNotBlank() }.groupBy { it.party.trim().lowercase() to it.amount }
            .filter { e -> e.value.map { ym(it.date) }.distinct().size >= 3 }
            .map { e -> Recurring(e.value.first().party, e.key.second, e.value.map { ym(it.date) }.distinct().size, nextDue(e.value.maxOf { it.date })) }
            .sortedByDescending { it.amount }.take(3)
        return InsightData(thisM.sumOf { it.amount }, lastM.sumOf { it.amount }, top, rec)
    }

    /** الدفعة المتكررة الجاية: بعد شهر من آخر دفعة */
    fun nextDue(last: Long): Long = Calendar.getInstance().apply { timeInMillis = last; add(Calendar.MONTH, 1) }.timeInMillis
    fun daysUntil(ms: Long, now: Long = System.currentTimeMillis()): Int = Math.floorDiv(ms - now, 86_400_000L).toInt()

    /** توقع صرف آخر الشهر بناءً على المعدل الحالي */
    fun forecast(spent: Double, now: Long = System.currentTimeMillis()): Double {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val day = c.get(Calendar.DAY_OF_MONTH); val days = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        return spent / day * days
    }
    /** المسموح صرفه يوميًا لباقي الشهر (بما فيه النهارده) */
    fun dailyAllowance(budget: Double, spent: Double, now: Long = System.currentTimeMillis()): Double {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val left = c.getActualMaximum(Calendar.DAY_OF_MONTH) - c.get(Calendar.DAY_OF_MONTH) + 1
        return ((budget - spent) / left).coerceAtLeast(0.0)
    }
    /** ميزانية مقترحة: متوسط آخر 3 شهور كاملة × 0.9 مقرّبة لأقرب 100. 0 لو مفيش بيانات */
    fun suggestBudget(list: List<Tx>, now: Long = System.currentTimeMillis()): Double {
        val cur = ym(now)
        val by = list.filter { it.type == "OUT" && ym(it.date) in (cur - 3)..(cur - 1) }.groupBy { ym(it.date) }.mapValues { e -> e.value.sumOf { it.amount } }
        if (by.isEmpty()) return 0.0
        val avg = by.values.average() * 0.9
        return Math.round(avg / 100.0) * 100.0
    }

    fun csv(list: List<Tx>): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        fun q(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""
        return "date,type,amount,party,sender\n" + list.sortedByDescending { it.date }.take(1500).joinToString("\n") {
            "${f.format(Date(it.date))},${it.type},${it.amount},${q(it.party)},${q(it.sender)}"
        }
    }
}

@Composable
fun InsightsCard(list: List<Tx>) {
    val ctx = LocalContext.current
    val d = Insights.compute(list)
    if (list.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row {
            Text("تحليل الصرف", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); InfoDot("تحليل الصرف", "تحليلات بتتحسب من عمليات الصرف المسجلة على جهازك بس، ومش بتتبعت لحد.")
            TextButton(onClick = {
                if (Paywall.gated(ctx, "export")) { android.widget.Toast.makeText(ctx, "التصدير للمشتركين فقط", android.widget.Toast.LENGTH_LONG).show(); return@TextButton }
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, Insights.csv(list)).putExtra(android.content.Intent.EXTRA_SUBJECT, "B Cash backup.csv")
                ctx.startActivity(android.content.Intent.createChooser(i, "تصدير CSV").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("تصدير CSV") }
        }
        val atmOut = list.filter { it.party == "ATM سحب" }.sumOf { it.amount }; val atmIn = list.filter { it.party == "ATM إيداع" }.sumOf { it.amount }
        if (atmOut > 0 || atmIn > 0) Text("🏧 ماكينة ATM · سحب %,.0f ج.م · إيداع %,.0f ج.م".format(Locale.US, atmOut, atmIn), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
        val diff = d.thisMonth - d.lastMonth
        Text("الشهر ده: %,.0f ج.م".format(Locale.US, d.thisMonth) + " · الشهر اللي فات: %,.0f".format(Locale.US, d.lastMonth), fontSize = 12.sp, color = Color(0xFF6B8580))
        if (d.lastMonth > 0) Text((if (diff > 0) "▲ زاد " else "▼ قل ") + "%,.0f ج.م عن الشهر اللي فات".format(Locale.US, Math.abs(diff)), fontSize = 12.sp, color = if (diff > 0) Th.c(0xFFE5484D) else Color(0xFF0B9E6F), fontWeight = FontWeight.SemiBold)
        d.top.forEach { (c, v) -> Text("$c  %,.0f ج.م".format(Locale.US, v), fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)) }
        if (d.recurring.isNotEmpty()) {
            Text("مدفوعات متكررة", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            d.recurring.forEach { r ->
                val dd = Insights.daysUntil(r.next)
                val due = if (dd in 0..3) " ⏰ مستحقة خلال $dd يوم" else if (dd < 0) " (متأخرة؟)" else " · الجاية بعد $dd يوم"
                Text("${r.party}: %,.0f ج.م × ${r.times} شهور".format(Locale.US, r.amount) + due, fontSize = 11.sp, color = if (dd in 0..3) Th.c(0xFFF59F00) else Color(0xFF6B8580))
            }
        }
    }
}

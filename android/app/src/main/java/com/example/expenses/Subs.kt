package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

/** كشف الصرف الشهري المتكرر (اشتراكات محتملة) من العمليات. تقديري ومش مؤكد. */
object Subs {
    data class Found(val party: String, val avg: Double, val months: Int, val last: Long)

    fun detect(list: List<Tx>, now: Long = System.currentTimeMillis()): List<Found> {
        fun ym(t: Long): Int { val c = Calendar.getInstance().apply { timeInMillis = t }; return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) }
        return list.filter { it.type == "OUT" && it.party.isNotBlank() }.groupBy { it.party.trim() }.mapNotNull { (p, v) ->
            val byMonth = v.groupBy { ym(it.date) }
            if (byMonth.size < 3) return@mapNotNull null
            val amts = byMonth.values.map { it.first().amount }
            val avg = amts.average()
            if (avg <= 0 || amts.any { Math.abs(it - avg) > avg * 0.1 }) return@mapNotNull null
            val months = byMonth.keys.sorted()
            val consecutive = months.zipWithNext().count { (a, b) -> b - a == 1 }
            if (consecutive < 2) return@mapNotNull null
            val last = v.maxOf { it.date }
            if (now - last > 45L * 86_400_000L) return@mapNotNull null
            Found(p, avg, byMonth.size, last)
        }.sortedByDescending { it.avg }
    }
}

@Composable
fun SubsCard(list: List<Tx>) {
    val f = Subs.detect(list)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔁 صرف شهري متكرر (اشتراكات محتملة)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
            Spacer(Modifier.width(8.dp))
            InfoDot("صرف شهري متكرر", "بنلاقي الجهات اللي دفعت لها 3 شهور على الأقل ورا بعض، وفي آخر 45 يوم، بمبلغ متقارب (فرق أقل من 10%). ده تخمين من الأنماط، مش تأكيد إنه اشتراك. راجعها بنفسك.")
        }
        if (f.isEmpty()) Text("مفيش صرف متكرر واضح لسه.", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 6.dp))
        f.take(8).forEach { Text("${it.party}: حوالي ${"%,.0f".format(Locale.US, it.avg)} ج كل شهر (${it.months} شهور)", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 5.dp)) }
        if (f.isNotEmpty()) Text("الإجمالي التقريبي ${"%,.0f".format(Locale.US, f.sumOf { it.avg })} ج في الشهر", fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

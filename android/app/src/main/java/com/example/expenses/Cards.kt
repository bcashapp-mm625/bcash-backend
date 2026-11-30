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
import java.util.Locale

/** استخراج آخر 4 أرقام للكارت من نص الرسالة (لو موجودة بشكل واضح فقط). */
object Cards {
    private val rx = listOf(
        Regex("(?:\\*{2,}|[xX]{2,}|•{2,})\\s*(\\d{4})(?!\\d)"),
        Regex("(?:ينتهي|تنتهي|منتهي)\\s*(?:ب|بـ)?\\s*(\\d{4})(?!\\d)")
    )
    fun last4(body: String): String? {
        val b = body.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
        for (r in rx) r.find(b)?.let { return it.groupValues[1] }
        return null
    }
    data class Row(val last4: String, val count: Int, val out: Double)
    fun summary(l: List<Tx>): List<Row> =
        l.mapNotNull { t -> last4(t.body)?.let { it to t } }.groupBy { it.first }
            .map { (k, v) -> Row(k, v.size, v.filter { it.second.type == "OUT" }.sumOf { it.second.amount }) }
            .sortedByDescending { it.count }
}

@Composable
fun CardsCard(l: List<Tx>) {
    val rows = Cards.summary(l)
    if (rows.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💳 حسب الكارت", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp))
            InfoDot("حسب الكارت", "بنقرأ آخر 4 أرقام من نص الرسالة لو مكتوبة بوضوح (زي ****1234). الرسايل اللي مفيهاش رقم كارت مش بتدخل هنا. الأرقام لعمليات الفترة المختارة.")
        }
        rows.take(8).forEach { Text("كارت ····${it.last4}: ${it.count} عملية · صرف ${"%,.0f".format(Locale.US, it.out)} ج", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 5.dp)) }
    }
}

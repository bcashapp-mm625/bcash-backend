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

/** ميزانية أسبوعية (الأسبوع بيبدأ السبت) + ترحيل المتبقي من الشهر اللي فات */
object Budget2 {
    val ver = mutableStateOf(0)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun weekly(c: Context): Double { ver.value; return sp(c).getFloat("wbudget", 0f).toDouble() }
    fun setWeekly(c: Context, v: Double) { sp(c).edit().putFloat("wbudget", v.toFloat()).apply(); ver.value++ }
    fun rollover(c: Context): Boolean { ver.value; return sp(c).getBoolean("rollover", false) }
    fun setRollover(c: Context, v: Boolean) { sp(c).edit().putBoolean("rollover", v).apply(); ver.value++ }

    fun weekStart(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val back = (c.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        c.add(Calendar.DAY_OF_YEAR, -back)
        return c.timeInMillis
    }
    /** المتبقي من الشهر اللي فات (لو الميزانية كانت محددة ومتعدتش) */
    fun carry(budget: Double, lastMonthSpent: Double): Double = if (budget <= 0) 0.0 else maxOf(0.0, budget - lastMonthSpent)
    fun lastMonthRange(now: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val end = c.timeInMillis; c.add(Calendar.MONTH, -1); return c.timeInMillis to end
    }
}

@Composable
fun WeeklyBudgetCard(list: List<Tx>) {
    val ctx = LocalContext.current
    var dlg by remember { mutableStateOf(false) }
    var txt by remember { mutableStateOf("") }
    val wb = Budget2.weekly(ctx)
    val spent = list.filter { it.type == "OUT" && it.date >= Budget2.weekStart() }.sumOf { it.amount }
    val ratio = if (wb > 0) (spent / wb).toFloat() else 0f
    val col = when { ratio >= 1f -> Color(0xFFE5484D); ratio >= .8f -> Color(0xFFF59F00); else -> Color(0xFF0B9E6F) }
    val mb = BudgetStore.get(ctx)
    val ro = Budget2.rollover(ctx)
    val (a, b) = Budget2.lastMonthRange()
    val carry = Budget2.carry(mb, list.filter { it.type == "OUT" && it.date in a until b }.sumOf { it.amount })
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ميزانية الأسبوع", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); InfoDot("ميزانية الأسبوع", "نفس فكرة ميزانية الشهر لكن لآخر أسبوع، والمتبقي ممكن يتنقل للأسبوع الجاي لو فعّلت الترحيل.")
            TextButton(onClick = { txt = if (wb > 0) wb.toLong().toString() else ""; dlg = true }) { Text(if (wb > 0) "تعديل" else "حدد ميزانية") }
        }
        if (wb > 0) {
            Text("صرفت %,.0f من %,.0f ج.م (من السبت)".format(Locale.US, spent, wb), fontSize = 12.sp, color = col, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Th.c(0xFFE8EFEC))) { Box(Modifier.fillMaxWidth(ratio.coerceIn(0.02f, 1f)).fillMaxHeight().background(col)) }
            if (ratio >= 1f) Text("⚠ عديت ميزانية الأسبوع", fontSize = 11.sp, color = col, modifier = Modifier.padding(top = 4.dp))
        } else Text("حدد ميزانية أسبوعية لو بتحب تتابع بالأسبوع.", fontSize = 11.sp, color = Color.Gray)
        if (mb > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text("ترحيل المتبقي للشهر الجاي", fontSize = 12.sp)
                if (ro) Text("متبقي الشهر اللي فات %,.0f، ميزانيتك الفعلية الشهر ده %,.0f ج.م".format(Locale.US, carry, mb + carry), fontSize = 11.sp, color = Color(0xFF0B9E6F))
            }
            Switch(checked = ro, onCheckedChange = { Budget2.setRollover(ctx, it) })
        }
    }
    if (dlg) AlertDialog(onDismissRequest = { dlg = false }, title = { Text("ميزانية الأسبوع (ج.م)") },
        text = { OutlinedTextField(txt, { txt = it }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)) },
        confirmButton = { TextButton(onClick = { Budget2.setWeekly(ctx, txt.toDoubleOrNull() ?: 0.0); dlg = false }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = false }) { Text("إلغاء") } })
}

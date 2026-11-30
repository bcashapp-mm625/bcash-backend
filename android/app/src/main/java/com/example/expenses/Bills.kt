package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

/** فاتورة شهرية متكررة: اسم، مبلغ تقريبي، يوم في الشهر (1-28). محلي بس. */
data class Bill(val id: Long, val name: String, val amount: Double, val day: Int)

object Bills {
    val ver = mutableStateOf(0)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun list(c: Context): List<Bill> {
        ver.value
        val a = runCatching { JSONArray(sp(c).getString("bills", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Bill(o.getLong("id"), o.optString("n"), o.optDouble("a"), o.optInt("d", 1)) }
    }
    private fun save(c: Context, l: List<Bill>) { sp(c).edit().putString("bills", JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.name).put("a", it.amount).put("d", it.day) }).toString()).apply(); ver.value++ }
    fun add(c: Context, b: Bill) = save(c, list(c) + b)
    fun remove(c: Context, id: Long) = save(c, list(c).filter { it.id != id })

    /** عدد الأيام لحد الاستحقاق الجاي (0 = النهاردة) */
    fun daysUntil(day: Int, now: Calendar = Calendar.getInstance()): Int {
        val d = day.coerceIn(1, 28)
        val today = now.get(Calendar.DAY_OF_MONTH)
        if (d >= today) return d - today
        val left = now.getActualMaximum(Calendar.DAY_OF_MONTH) - today
        return left + d
    }
}

@Composable
fun BillsBanner() {
    val ctx = LocalContext.current
    val soon = Bills.list(ctx).map { it to Bills.daysUntil(it.day) }.filter { it.second <= 3 }.sortedBy { it.second }
    if (soon.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFFFF4DB)).padding(12.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🔔 فواتير قربت", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF9A6700)); Spacer(Modifier.width(8.dp)); InfoDot("🔔 فواتير قربت", "فواتير متكررة سجلتها وموعدها قرب. التنبيه بيعتمد على إن خدمة التطبيق شغالة في الخلفية.") }
        soon.forEach { (b, d) -> Text("${b.name} · ${"%,.0f".format(Locale.US, b.amount)} ج · " + (if (d == 0) "النهاردة" else if (d == 1) "بكرة" else "بعد $d أيام"), fontSize = 12.sp, color = Th.ink) }
    }
}

@Composable
fun BillsCard() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val l = Bills.list(ctx)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).clickable { open = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🧾 الفواتير المتكررة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp)); InfoDot("🧾 الفواتير المتكررة", "فواتير بتتكرر كل شهر (كهربا، نت...) بتسجلها بنفسك مع يوم الاستحقاق. التطبيق بينبهك قبل الميعاد.") }
            Text(if (l.isEmpty()) "ضيف الكهربا والنت والموبايل وهنفكرك قبلها بـ 3 أيام" else "${l.size} فاتورة · إجمالي ${"%,.0f".format(Locale.US, l.sumOf { it.amount })} ج في الشهر", fontSize = 11.sp, color = Th.muted)
        }
        Text("فتح", color = Color(0xFF0B9E6F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
    if (open) {
        var name by remember { mutableStateOf("") }; var amt by remember { mutableStateOf("") }; var day by remember { mutableStateOf("") }
        val dd = day.toIntOrNull()
        AlertDialog(onDismissRequest = { open = false }, title = { Text("الفواتير المتكررة") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                l.sortedBy { Bills.daysUntil(it.day) }.forEach { b ->
                    val d = Bills.daysUntil(b.day)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(b.name, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text("${"%,.0f".format(Locale.US, b.amount)} ج · يوم ${b.day} · " + (if (d == 0) "النهاردة" else "بعد $d يوم"), fontSize = 11.sp, color = Th.muted) }
                        TextButton(onClick = { Bills.remove(ctx, b.id) }) { Text("حذف", fontSize = 11.sp, color = Color(0xFFE5484D)) }
                    }
                }
                Divider(Modifier.padding(vertical = 8.dp))
                OutlinedTextField(name, { name = it }, label = { Text("الاسم (كهربا، نت...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amt, { amt = it }, label = { Text("المبلغ التقريبي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(day, { day = it }, label = { Text("يوم الاستحقاق (1 إلى 28)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(enabled = name.isNotBlank() && (amt.toDoubleOrNull() ?: 0.0) > 0 && dd != null && dd in 1..28, onClick = {
                    Bills.add(ctx, Bill(System.currentTimeMillis(), name.trim(), amt.toDouble(), dd!!)); name = ""; amt = ""; day = ""
                }) { Text("➕ إضافة") }
                Text("التذكير بيظهر كبانر في الرئيسية لما الفاتورة تقرب (3 أيام). وكمان إشعار قبلها بيوم وفي يومها بعد 9 الصبح (لو خدمة التطبيق شغالة).", fontSize = 10.sp, color = Th.muted)
            } },
            confirmButton = { TextButton(onClick = { open = false }) { Text("تم") } })
    }
}

object BillAlert {
    /** إشعار قبل الاستحقاق بيوم وفي يوم الاستحقاق، بعد 9 الصبح، مرة واحدة لكل فاتورة في اليوم */
    fun due(days: Int, hour: Int) = days <= 1 && hour >= 9
    fun check(c: Context) {
        val cal = Calendar.getInstance()
        val bills = Bills.list(c)
        if (bills.isEmpty()) return
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        bills.forEach { b ->
            val d = Bills.daysUntil(b.day, cal)
            val k = "bn_" + b.id
            if (due(d, cal.get(Calendar.HOUR_OF_DAY)) && sp.getInt(k, 0) != dayKey) {
                sp.edit().putInt(k, dayKey).apply()
                Notify.push(c, "🧾 فاتورة " + b.name, (if (d == 0) "مستحقة النهاردة" else "مستحقة بكرة") + " · حوالي %,.0f ج.م".format(Locale.US, b.amount))
            }
        }
    }
}

/** تقويم الفواتير: كل فاتورة بتاريخها الجاي ومجموع المستحق في 7 و30 يوم. */
@Composable
fun BillsCalendarCard() {
    val ctx = LocalContext.current
    val l = Bills.list(ctx)
    if (l.isEmpty()) return
    val now = Calendar.getInstance()
    val rows = l.map { it to Bills.daysUntil(it.day, now) }.sortedBy { it.second }
    val fmt = java.text.SimpleDateFormat("EEEE d MMMM", Locale("ar"))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("📅 الفواتير القادمة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp))
            InfoDot("الفواتير القادمة", "كل فاتورة سجلتها مع تاريخ استحقاقها الجاي. المجموع بيحسب الفواتير المسجلة بس، ومش بيتأكد إنها اتدفعت.")
        }
        rows.forEach { (b, d) ->
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, d) }
            Text("${fmt.format(c.time)} · ${b.name} · ${"%,.0f".format(Locale.US, b.amount)} ج", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 5.dp))
        }
        val w = rows.filter { it.second <= 7 }.sumOf { it.first.amount }
        Text("مستحق خلال 7 أيام: ${"%,.0f".format(Locale.US, w)} ج · خلال 30 يوم: ${"%,.0f".format(Locale.US, rows.sumOf { it.first.amount })} ج", fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

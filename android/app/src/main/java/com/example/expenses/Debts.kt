package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

/** ديون: لي (owedToMe=true) أو عليّ. محلي بس. */
data class Debt(val id: Long, val person: String, val amount: Double, val owedToMe: Boolean, val due: Long, val paid: Boolean, val note: String)

object Debts {
    val ver = mutableStateOf(0)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun list(c: Context): List<Debt> {
        ver.value
        val a = runCatching { JSONArray(sp(c).getString("debts", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Debt(o.getLong("id"), o.optString("p"), o.optDouble("a"), o.optBoolean("m"), o.optLong("d"), o.optBoolean("x"), o.optString("n")) }
    }
    private fun save(c: Context, l: List<Debt>) {
        sp(c).edit().putString("debts", JSONArray(l.map { JSONObject().put("id", it.id).put("p", it.person).put("a", it.amount).put("m", it.owedToMe).put("d", it.due).put("x", it.paid).put("n", it.note) }).toString()).apply(); ver.value++
    }
    fun add(c: Context, d: Debt) = save(c, list(c) + d)
    fun setPaid(c: Context, id: Long, paid: Boolean) = save(c, list(c).map { if (it.id == id) it.copy(paid = paid) else it })
    fun remove(c: Context, id: Long) = save(c, list(c).filter { it.id != id })
    /** (لي، عليّ، متأخر) على غير المسددة */
    fun totals(l: List<Debt>, now: Long = System.currentTimeMillis()): Triple<Double, Double, Int> {
        val open = l.filter { !it.paid }
        return Triple(open.filter { it.owedToMe }.sumOf { it.amount }, open.filter { !it.owedToMe }.sumOf { it.amount }, open.count { it.due > 0 && it.due < now })
    }
}

@Composable
fun DebtsCard() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val l = Debts.list(ctx)
    val (toMe, onMe, late) = Debts.totals(l)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).clickable { open = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("💸 الديون (ليّ وعليّ)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp)); InfoDot("💸 الديون (ليّ وعليّ)", "ديون بتسجلها بنفسك: فلوس ليك عند حد أو عليك لحد. مش بتتحسب من الرسائل ومش بتدخل في الدخل والصرف.") }
            Text("ليّ ${"%,.0f".format(Locale.US, toMe)} · عليّ ${"%,.0f".format(Locale.US, onMe)}" + if (late > 0) " · متأخر $late" else "", fontSize = 11.sp, color = if (late > 0) Color(0xFFE5484D) else Th.muted)
        }
        Text("فتح", color = Color(0xFF0B9E6F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
    if (open) DebtsDialog { open = false }
}

@Composable
private fun DebtsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val l = Debts.list(ctx)
    val df = remember { SimpleDateFormat("yyyy/MM/dd", Locale.US) }
    var person by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var toMe by remember { mutableStateOf(true) }
    var due by remember { mutableStateOf(0L) }
    AlertDialog(onDismissRequest = onClose, title = { Text("الديون") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (l.isEmpty()) Text("مفيش ديون مسجلة.", fontSize = 12.sp)
            l.sortedWith(compareBy({ it.paid }, { if (it.due == 0L) Long.MAX_VALUE else it.due })).forEach { d ->
                val late = !d.paid && d.due > 0 && d.due < System.currentTimeMillis()
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (d.owedToMe) "ليّ عند " else "عليّ لـ ") + d.person + (if (d.paid) " ✓" else ""), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("%,.2f".format(Locale.US, d.amount) + (if (d.due > 0) " · استحقاق " + df.format(Date(d.due)) else "") + (if (late) " · متأخر" else ""), fontSize = 11.sp, color = if (late) Color(0xFFE5484D) else Th.muted)
                    }
                    TextButton(onClick = { Debts.setPaid(ctx, d.id, !d.paid) }) { Text(if (d.paid) "رجّع" else "تم السداد", fontSize = 11.sp) }
                    TextButton(onClick = { Debts.remove(ctx, d.id) }) { Text("حذف", fontSize = 11.sp, color = Color(0xFFE5484D)) }
                }
            }
            Divider(Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = toMe, onClick = { toMe = true }, label = { Text("ليّ") })
                FilterChip(selected = !toMe, onClick = { toMe = false }, label = { Text("عليّ") })
            }
            OutlinedTextField(person, { person = it }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(amt, { amt = it }, label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = {
                val c = Calendar.getInstance()
                android.app.DatePickerDialog(ctx, { _, y, m, d -> due = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0) }.timeInMillis }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }) { Text(if (due > 0) "الاستحقاق: " + df.format(Date(due)) else "تاريخ الاستحقاق (اختياري)") }
            TextButton(enabled = person.isNotBlank() && (amt.toDoubleOrNull() ?: 0.0) > 0, onClick = {
                Debts.add(ctx, Debt(System.currentTimeMillis(), person.trim(), amt.toDouble(), toMe, due, false, "")); person = ""; amt = ""; due = 0L
            }) { Text("➕ إضافة") }
        } },
        confirmButton = { TextButton(onClick = onClose) { Text("تم") } })
}

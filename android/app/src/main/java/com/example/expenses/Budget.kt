package com.example.expenses

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

object Category {
    private val rules = listOf(
        "🍔 أكل وشراب" to Regex("مطعم|كافيه|cafe|coffee|talabat|طلبات|elmenus|المنيوس|mcdonald|kfc|بيتزا|pizza|مخبز|حلواني"),
        "🚗 مواصلات" to Regex("uber|اوبر|أوبر|careem|كريم|indrive|بنزين|petrol|mobil|وطنية|كوبري|ازدحام|inDrive", RegexOption.IGNORE_CASE),
        "💡 فواتير وشحن" to Regex("كهرباء|مياه|غاز|انترنت|إنترنت|فاتورة|شحن|فوري|fawry|aman|امان|باقة|recharge", RegexOption.IGNORE_CASE),
        "🛍 تسوق" to Regex("amazon|امازون|أمازون|jumia|جوميا|noon|نون|سوق|ماركت|market|carrefour|كارفور|spinneys|hyper|هايبر|مول|mall", RegexOption.IGNORE_CASE),
        "🏥 صحة" to Regex("صيدلية|pharmacy|عيادة|مستشفى|معمل|دكتور|رشيتا|اسعاف|صحة")
    )
    /** قواعد المستخدم: لو الطرف/المرسل فيه الكلمة → التصنيف ده (بتتقدم على القواعد الجاهزة) */
    @Volatile var custom: List<Pair<String, String>> = emptyList()
    val names = listOf("🍔 أكل وشراب", "🚗 مواصلات", "💡 فواتير وشحن", "🛍 تسوق", "🏥 صحة", "🎓 تعليم", "🏠 سكن وإيجار", "🎮 ترفيه", "🎁 هدايا وتبرعات", "🔁 تحويلات ومدفوعات أخرى")
    fun of(t: Tx): String {
        val low = (t.party + " " + t.sender).lowercase()
        custom.firstOrNull { low.contains(it.first.lowercase()) }?.let { return it.second }
        val s = t.party + " " + t.body + " " + t.sender
        return rules.firstOrNull { it.second.containsMatchIn(s) }?.first ?: if (t.type == "OUT") "🔁 تحويلات ومدفوعات أخرى" else "💰 دخل"
    }
}

object BudgetStore {
    fun get(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getFloat("budget", 0f).toDouble()
    fun set(c: Context, v: Double) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putFloat("budget", v.toFloat()).apply()
    fun monthStart(): Long = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun csv(list: List<Tx>): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder("date,type,amount,party,sender,phone,category\n")
        list.sortedBy { it.date }.forEach { t ->
            sb.append(f.format(Date(t.date))).append(',').append(t.type).append(',').append(t.amount).append(',')
                .append('"').append(t.party.replace("\"", "'")).append("\",\"").append(t.sender.replace("\"", "'")).append("\",").append(t.phone).append(",\"").append(Category.of(t)).append("\"\n")
        }
        return sb.toString()
    }
}

@Composable
fun BudgetCard(list: List<Tx>) {
    val ctx = LocalContext.current
    var budget by remember { mutableStateOf(BudgetStore.get(ctx)) }
    var dlg by remember { mutableStateOf(false) }
    var txt by remember { mutableStateOf("") }
    val spent = list.filter { it.type == "OUT" && it.date >= BudgetStore.monthStart() }.sumOf { it.amount }
    val ratio = if (budget > 0) (spent / budget).toFloat() else 0f
    val col = when { ratio >= 1f -> Color(0xFFE5484D); ratio >= .8f -> Color(0xFFF59F00); else -> Color(0xFF0B9E6F) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ميزانية الشهر", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); InfoDot("ميزانية الشهر", "الحد اللي حطيته للشهر. الشريط بيوضح اللي صرفته لحد دلوقتي من عمليات الصرف بس، من غير التحويلات بين محافظك.")
            TextButton(onClick = { txt = if (budget > 0) budget.toLong().toString() else ""; dlg = true }) { Text(if (budget > 0) "تعديل" else "حدد ميزانية") }
            TextButton(onClick = {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "B Cash").putExtra(Intent.EXTRA_TEXT, BudgetStore.csv(list)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(Intent.createChooser(i, "تصدير العمليات CSV").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("تصدير CSV") }
        }
        if (budget > 0) {
            Text("صرفت %,.0f من %,.0f ج.م (%d%%)".format(Locale.US, spent, budget, (ratio * 100).toInt()), fontSize = 12.sp, color = col, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Th.c(0xFFE8EFEC))) {
                Box(Modifier.fillMaxWidth(ratio.coerceIn(0.02f, 1f)).fillMaxHeight().background(col))
            }
            if (ratio >= 1f) Text("⚠ عديت الميزانية", fontSize = 11.sp, color = col, modifier = Modifier.padding(top = 4.dp))
            else if (ratio >= .8f) Text("قربت تخلص ميزانية الشهر", fontSize = 11.sp, color = col, modifier = Modifier.padding(top = 4.dp))
            val fc = Insights.forecast(spent)
            Text("المتوقع آخر الشهر: %,.0f ج.م".format(Locale.US, fc) + if (fc > budget) " (هتعدي الميزانية)" else "", fontSize = 11.sp, color = if (fc > budget) Color(0xFFE5484D) else Color(0xFF6B8580), modifier = Modifier.padding(top = 4.dp))
            if (ratio < 1f) Text("تقدر تصرف %,.0f ج.م في اليوم لحد آخر الشهر".format(Locale.US, Insights.dailyAllowance(budget, spent)), fontSize = 11.sp, color = Color(0xFF6B8580))
        } else Text("حدد ميزانية شهرية وهنتابع صرفك ونحذرك قبل ما تخلص.", fontSize = 11.sp, color = Color.Gray)
        val sug = Insights.suggestBudget(list)
        if (sug > 0 && sug.toLong() != budget.toLong()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("مقترح: %,.0f ج.م (متوسط آخر 3 شهور −10%%)".format(Locale.US, sug), fontSize = 11.sp, color = Color(0xFF0B9E6F), modifier = Modifier.weight(1f))
            TextButton(onClick = { BudgetStore.set(ctx, sug); budget = sug }) { Text("اعتمد", fontSize = 11.sp) }
        }
    }
    if (dlg) AlertDialog(
        onDismissRequest = { dlg = false }, title = { Text("ميزانية الشهر (ج.م)") },
        text = { OutlinedTextField(txt, { txt = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
        confirmButton = { TextButton(onClick = { val v = txt.toDoubleOrNull() ?: 0.0; BudgetStore.set(ctx, v); budget = v; dlg = false }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = false }) { Text("إلغاء") } }
    )
}

@Composable
fun CategoryCard(list: List<Tx>) {
    val out = list.filter { it.type == "OUT" }
    val total = out.sumOf { it.amount }.coerceAtLeast(1.0)
    val cats = out.groupBy { Category.of(it) }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
    if (cats.isEmpty()) return
    Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Text("الصرف حسب النوع", fontWeight = FontWeight.Bold)
        cats.forEach { (n, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(n, fontSize = 12.sp); Text("%,.0f ج (%d%%)".format(Locale.US, v, (100 * v / total).toInt()), fontSize = 12.sp, color = Color.Gray) }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Th.c(0xFFE3F6EF))) { Box(Modifier.fillMaxWidth((v / total).toFloat()).fillMaxHeight().background(Color(0xFF0B9E6F))) }
        }
    }
}

object CatBudget {
    private fun p(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun get(c: Context, cat: String) = p(c).getFloat("cbud_$cat", 0f).toDouble()
    fun set(c: Context, cat: String, v: Double) = p(c).edit().putFloat("cbud_$cat", v.toFloat()).apply()
    /** حالة الفئة: 0 عادي، 1 قربت (80%+)، 2 عديت */
    fun status(spent: Double, limit: Double): Int = if (limit <= 0) 0 else if (spent >= limit) 2 else if (spent >= limit * 0.8) 1 else 0
}

@Composable
fun CategoryBudgetCard(list: List<Tx>) {
    val ctx = LocalContext.current
    var ver by remember { mutableStateOf(0) }
    var edit by remember { mutableStateOf<String?>(null) }
    var txt by remember { mutableStateOf("") }
    val start = BudgetStore.monthStart()
    val cats = list.filter { it.type == "OUT" && it.date >= start }.groupBy { Category.of(it) }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
    if (cats.isEmpty()) return
    key(ver) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
            Text("ميزانية كل فئة (الشهر ده)", fontWeight = FontWeight.Bold)
            cats.forEach { (n, v) ->
                val lim = CatBudget.get(ctx, n)
                val st = CatBudget.status(v, lim)
                val col = when (st) { 2 -> Color(0xFFE5484D); 1 -> Color(0xFFF59F00); else -> Color(0xFF0B9E6F) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("%,.0f".format(Locale.US, v) + if (lim > 0) " / %,.0f ج".format(Locale.US, lim) else " ج", fontSize = 12.sp, color = col, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { txt = if (lim > 0) lim.toLong().toString() else ""; edit = n }) { Text(if (lim > 0) "تعديل" else "حد", fontSize = 11.sp) }
                }
                if (lim > 0) Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Th.c(0xFFE8EFEC))) { Box(Modifier.fillMaxWidth((v / lim).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(col)) }
                if (st == 2) Text("⚠ عديت حد الفئة دي", fontSize = 11.sp, color = col)
            }
        }
    }
    edit?.let { cat ->
        AlertDialog(onDismissRequest = { edit = null }, title = { Text("حد شهري: $cat") },
            text = { OutlinedTextField(txt, { txt = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text("0 = من غير حد") }) },
            confirmButton = { TextButton(onClick = { CatBudget.set(ctx, cat, txt.toDoubleOrNull() ?: 0.0); edit = null; ver++ }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("إلغاء") } })
    }
}

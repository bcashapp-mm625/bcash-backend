package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

/** فترة مخصصة (من–إلى) للإحصائيات */
object StatRange {
    var from = androidx.compose.runtime.mutableStateOf(System.currentTimeMillis() - 30 * 86_400_000L)
    var to = androidx.compose.runtime.mutableStateOf(System.currentTimeMillis())
}

object Reports {
    data class Cmp(val curIn: Double, val curOut: Double, val prevIn: Double, val prevOut: Double)
    /** الشهر الحالي (من أول الشهر) مقابل نفس عدد الأيام من الشهر اللي فات */
    fun monthCompare(all: List<Tx>, now: Long = System.currentTimeMillis()): Cmp {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val start = c.timeInMillis
        val elapsed = now - start
        c.add(Calendar.MONTH, -1)
        val pStart = c.timeInMillis; val pEnd = pStart + elapsed
        fun sum(t: String, a: Long, b: Long) = all.filter { it.type == t && it.date in a..b }.sumOf { it.amount }
        return Cmp(sum("IN", start, now), sum("OUT", start, now), sum("IN", pStart, pEnd), sum("OUT", pStart, pEnd))
    }
    fun top(l: List<Tx>, n: Int) = l.filter { it.type == "OUT" }.sortedByDescending { it.amount }.take(n)
    fun merchants(l: List<Tx>, n: Int): List<Triple<String, Int, Double>> =
        l.filter { it.type == "OUT" && it.party.isNotBlank() }.groupBy { Alias.apply(it.party.trim()) }.map { (k, v) -> Triple(k, v.size, v.sumOf { it.amount }) }.sortedByDescending { it.third }.take(n)
    data class Wrapped(val year: Int, val inc: Double, val out: Double, val count: Int, val topMerchant: Pair<String, Double>?, val topCategory: Pair<String, Double>?, val bigOut: Tx?, val busyMonth: Int?, val avgMonthOut: Double)
    fun wrapped(all: List<Tx>, year: Int): Wrapped {
        val cal = Calendar.getInstance()
        val y = all.filter { cal.timeInMillis = it.date; cal.get(Calendar.YEAR) == year }
        val outs = y.filter { it.type == "OUT" }
        val byMonth = outs.groupBy { cal.timeInMillis = it.date; cal.get(Calendar.MONTH) }.mapValues { e -> e.value.sumOf { it.amount } }
        val months = maxOf(1, byMonth.size)
        return Wrapped(year, y.filter { it.type == "IN" }.sumOf { it.amount }, outs.sumOf { it.amount }, y.size,
            merchants(y, 1).firstOrNull()?.let { it.first to it.third },
            outs.groupBy { Category.of(it) }.map { (k, v) -> k to v.sumOf { it.amount } }.maxByOrNull { it.second },
            outs.maxByOrNull { it.amount }, byMonth.maxByOrNull { it.value }?.key, outs.sumOf { it.amount } / months)
    }
    /** متوسط صرف كل فئة في آخر 3 شهور كاملة (مش الشهر الحالي)، مرتب تنازلي */
    fun planNext(all: List<Tx>, now: Long = System.currentTimeMillis()): List<Pair<String, Double>> {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val end = c.timeInMillis; c.add(Calendar.MONTH, -3); val start = c.timeInMillis
        return all.filter { it.type == "OUT" && it.date in start until end }.groupBy { Category.of(it) }
            .map { (k, v) -> k to Math.round(v.sumOf { it.amount } / 3.0 / 10.0) * 10.0 }.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    fun netWorth(balances: Double, owedToMe: Double, iOwe: Double) = balances + owedToMe - iOwe
    /** قاعدة 50/30/20: احتياجات، رغبات، ادخار */
    fun rule(income: Double) = Triple(income * .5, income * .3, income * .2)
    fun pct(cur: Double, prev: Double): String = if (prev <= 0.0) (if (cur > 0) "جديد" else "-") else "%+d%%".format(Locale.US, Math.round((cur - prev) / prev * 100).toInt())
}

private fun m0(v: Double) = "%,.0f".format(Locale.US, v)

@Composable
fun StatsExtra(all: List<Tx>, l: List<Tx>) {
    val cmp = Reports.monthCompare(all)
    val fmt = SimpleDateFormat("d/M HH:mm", Locale.US)
    @Composable fun card(content: @Composable ColumnScope.() -> Unit) =
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp), content = content)
    card {
        Text("📊 الشهر ده مقابل الشهر اللي فات (لنفس عدد الأيام)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("الصرف", color = Th.muted, fontSize = 12.sp); Text("${m0(cmp.curOut)} مقابل ${m0(cmp.prevOut)} (${Reports.pct(cmp.curOut, cmp.prevOut)})", color = Color(0xFFE5484D), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("الدخل", color = Th.muted, fontSize = 12.sp); Text("${m0(cmp.curIn)} مقابل ${m0(cmp.prevIn)} (${Reports.pct(cmp.curIn, cmp.prevIn)})", color = Color(0xFF0B9E6F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (cmp.curIn > 0) card {
        val (n, w, sv) = Reports.rule(cmp.curIn)
        val spentPct = Math.round(cmp.curOut / cmp.curIn * 100).toInt()
        val saved = cmp.curIn - cmp.curOut
        Text("🧮 قاعدة 50/30/20 على دخل الشهر ده (${m0(cmp.curIn)})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        Text("احتياجات 50%: ${m0(n)} · رغبات 30%: ${m0(w)} · ادخار 20%: ${m0(sv)}", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 6.dp))
        Text("صرفت لحد دلوقتي $spentPct% من الدخل، والمتبقي ${m0(saved)}. الحد المقترح للصرف الكلي 80% (${m0(n + w)}).", fontSize = 12.sp, color = if (cmp.curOut > n + w) Color(0xFFE5484D) else Th.ink, modifier = Modifier.padding(top = 4.dp))
        Text("التقسيم بين احتياجات ورغبات تقديري، مش بيتحسب من تصنيفاتك.", fontSize = 10.sp, color = Th.muted, modifier = Modifier.padding(top = 4.dp))
    }
    run {
        val yr = Calendar.getInstance().get(Calendar.YEAR)
        val w = Reports.wrapped(all, yr)
        if (w.count >= 5) card {
            val mn = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
            Text("🎁 ملخص سنة $yr (Wrapped)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
            Text("دخل ${m0(w.inc)} · صرف ${m0(w.out)} · ${w.count} عملية", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 6.dp))
            w.topMerchant?.let { Text("أكتر جهة صرفت عليها: ${it.first} (${m0(it.second)})", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp)) }
            w.topCategory?.let { Text("أكتر تصنيف: ${it.first} (${m0(it.second)})", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp)) }
            w.bigOut?.let { Text("أكبر عملية صرف: ${m0(it.amount)} (${it.party.ifBlank { it.sender }})", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp)) }
            w.busyMonth?.let { Text("أكتر شهر صرف: ${mn[it]} · متوسط الصرف الشهري ${m0(w.avgMonthOut)}", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp)) }
        }
    }
    run {
        val c = androidx.compose.ui.platform.LocalContext.current
        val added = Wallets.added(c)
        val bals = Wallets.load(c).filterKeys { it in added }.values.map { it.first }
        val (dToMe, dOnMe, _) = Debts.totals(Debts.list(c))
        if (bals.isNotEmpty() || dToMe > 0 || dOnMe > 0) card {
            val net = Reports.netWorth(bals.sum(), dToMe, dOnMe)
            Text("🏦 صافي الثروة: ${m0(net)} ج", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
            Text("أرصدة المحافظ ${m0(bals.sum())} + ليّ ${m0(dToMe)} - عليّ ${m0(dOnMe)}", fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(top = 4.dp))
            Text("الأرصدة من آخر رسالة رصيد لكل محفظة، والديون من اللي سجلته بإيدك.", fontSize = 10.sp, color = Th.muted, modifier = Modifier.padding(top = 3.dp))
        }
    }
    run {
        val c = androidx.compose.ui.platform.LocalContext.current
        val plan = Reports.planNext(all)
        if (plan.isNotEmpty()) card {
            Text("🗓 تخطيط ميزانية الشهر الجاي (متوسط آخر 3 شهور)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
            plan.take(6).forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(k, fontSize = 12.sp, color = Th.ink); Text(m0(v) + " ج", fontSize = 12.sp, color = Th.muted) } }
            Text("الإجمالي المقترح: ${m0(plan.sumOf { it.second })} ج", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Th.ink, modifier = Modifier.padding(top = 6.dp))
            androidx.compose.material3.TextButton(onClick = { plan.forEach { (k, v) -> CatBudget.set(c, k, v) }; android.widget.Toast.makeText(c, "اتحطت كحدود للفئات", android.widget.Toast.LENGTH_SHORT).show() }) { Text("اعتمدها كحدود للفئات", fontSize = 12.sp) }
        }
    }
    val top = Reports.top(l, 10)
    if (top.isNotEmpty()) card {
        Text("🔝 أكبر 10 مصروفات في الفترة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        top.forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${i + 1}. " + (t.party.ifBlank { t.sender.ifBlank { "عملية" } }) + " · " + fmt.format(Date(t.date)), Modifier.weight(1f), fontSize = 12.sp, color = Th.ink, maxLines = 1)
                Text("-" + m0(t.amount), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE5484D))
            }
        }
    }
    val mer = Reports.merchants(l, 10)
    if (mer.isNotEmpty()) card {
        Text("🏪 تقرير حسب التاجر/الجهة (الصرف)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        mer.forEach { (n, c, s) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$n ($c)", Modifier.weight(1f), fontSize = 12.sp, color = Th.ink, maxLines = 1)
                Text("-" + m0(s), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE5484D))
            }
        }
    }
}

object Export {
    fun esc(s: String): String { val t = s.replace("\r", " ").replace("\n", " "); return if (t.any { it == ',' || it == '"' }) "\"" + t.replace("\"", "\"\"") + "\"" else t }
    fun csv(list: List<Tx>, note: (Tx) -> String = { "" }, tags: (Tx) -> List<String> = { emptyList() }): String {
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder("التاريخ,النوع,المبلغ,الطرف,المرسل,الرقم,الوسوم,الملاحظة\n")
        list.sortedBy { it.date }.forEach { t ->
            sb.append(listOf(f.format(Date(t.date)), if (t.type == "IN") "دخل" else "صرف", "%.2f".format(Locale.US, t.amount), t.party, t.sender, t.phone, tags(t).joinToString(" "), note(t)).joinToString(",") { esc(it) }).append("\n")
        }
        return sb.toString()
    }
    fun share(c: android.content.Context, list: List<Tx>) {
        val dir = java.io.File(c.getExternalFilesDir(null), "Download").also { it.mkdirs() }
        val file = java.io.File(dir, "bcash-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".csv")
        file.writeText("\uFEFF" + csv(list, { TxMeta.note(c, it) }, { TxMeta.tags(c, it) }), Charsets.UTF_8)
        val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", file)
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/csv").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        c.startActivity(android.content.Intent.createChooser(i, "تصدير CSV").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

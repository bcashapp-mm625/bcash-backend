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

/** جمعية: قسط شهري، عدد الأعضاء، شهر البداية (سنة*12+شهر)، دوري */
data class Jam3eya(val id: Long, val name: String, val monthly: Double, val members: Int, val startYm: Int, val myTurn: Int)

object Tools {
    val ver = mutableStateOf(0)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun ym(cal: Calendar = Calendar.getInstance()) = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    fun jams(c: Context): List<Jam3eya> {
        ver.value
        val a = runCatching { JSONArray(sp(c).getString("jams", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Jam3eya(o.getLong("id"), o.optString("n"), o.optDouble("m"), o.optInt("k", 1), o.optInt("s"), o.optInt("t", 1)) }
    }
    private fun save(c: Context, l: List<Jam3eya>) { sp(c).edit().putString("jams", JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.name).put("m", it.monthly).put("k", it.members).put("s", it.startYm).put("t", it.myTurn) }).toString()).apply(); ver.value++ }
    fun addJam(c: Context, j: Jam3eya) = save(c, jams(c) + j)
    fun removeJam(c: Context, id: Long) = save(c, jams(c).filter { it.id != id })

    data class JamStatus(val month: Int, val finished: Boolean, val paid: Double, val payout: Double, val monthsToTurn: Int, val remainingToPay: Double)
    fun status(j: Jam3eya, nowYm: Int): JamStatus {
        val m = (nowYm - j.startYm + 1).coerceAtLeast(0)
        val paidMonths = minOf(m, j.members)
        val toTurn = j.myTurn - m
        return JamStatus(m, m > j.members, paidMonths * j.monthly, j.monthly * j.members, toTurn, (j.members - paidMonths) * j.monthly)
    }
    /** تقسيم فاتورة: (نصيب الفرد شامل الإكرامية، إجمالي الإكرامية) */
    fun split(total: Double, people: Int, tipPct: Double): Pair<Double, Double> {
        val p = maxOf(1, people); val tip = total * tipPct / 100
        return Math.round((total + tip) / p * 100) / 100.0 to Math.round(tip * 100) / 100.0
    }

    /** أسماء الأصحاب من حقل نص (فاصلة أو سطر)، من غير فاضي ولا تكرار. */
    fun friendNames(raw: String): List<String> =
        raw.split(',', '،', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    /** دين "لي" لكل صاحب بنصيبه. مفيش اسم = مفيش دين، ومفيش مبلغ = مفيش دين. */
    fun splitDebts(names: List<String>, per: Double, note: String, now: Long): List<Debt> =
        if (per <= 0.0) emptyList() else names.mapIndexed { i, n -> Debt(now + i, n, per, true, 0L, false, note) }
}

@Composable
fun ToolsCard() {
    val ctx = LocalContext.current
    var jamOpen by remember { mutableStateOf(false) }
    var splitOpen by remember { mutableStateOf(false) }
    val js = Tools.jams(ctx)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).clickable { jamOpen = true }) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🤝 الجمعيات", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp)); InfoDot("🤝 الجمعيات", "بتسجل جمعيتك وأدوارها وأقساطها بنفسك. الأرقام للمتابعة بس ومش بتتخصم من أي محفظة.") }
            Text(if (js.isEmpty()) "تابع قسطك ودورك" else "${js.size} جمعية", fontSize = 11.sp, color = Th.muted)
        }
        Column(Modifier.weight(1f).clickable { splitOpen = true }) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🍽 تقسيم فاتورة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp)); InfoDot("🍽 تقسيم فاتورة", "بيقسم مبلغ على عدد الأشخاص حسب اللي تدخله. حساب بسيط ومش بيسجل عمليات.") }
            Text("مع الأصحاب والإكرامية", fontSize = 11.sp, color = Th.muted)
        }
    }
    if (splitOpen) {
        AlertDialog(onDismissRequest = { splitOpen = false }, title = { Text("تقسيم فاتورة") },
            text = { SplitBillBody("", "2", "0", "") { names, per ->
                Tools.splitDebts(names, per, "تقسيم فاتورة", System.currentTimeMillis()).forEach { Debts.add(ctx, it) }
                android.widget.Toast.makeText(ctx, "اتسجل ${names.size} دين ليك في الديون", android.widget.Toast.LENGTH_SHORT).show(); splitOpen = false
            } }, confirmButton = { TextButton(onClick = { splitOpen = false }) { Text("تم") } })
    }
    if (jamOpen) {
        var nm by remember { mutableStateOf("") }; var mo by remember { mutableStateOf("") }; var mem by remember { mutableStateOf("") }; var turn by remember { mutableStateOf("") }
        val k = mem.toIntOrNull(); val tn = turn.toIntOrNull()
        AlertDialog(onDismissRequest = { jamOpen = false }, title = { Text("الجمعيات") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                js.forEach { j ->
                    val s = Tools.status(j, Tools.ym())
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(j.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("الشهر ${s.month.coerceAtMost(j.members)} من ${j.members} · دفعت ${"%,.0f".format(Locale.US, s.paid)} · باقي ${"%,.0f".format(Locale.US, s.remainingToPay)}", fontSize = 11.sp, color = Th.muted)
                            Text(if (s.finished) "الجمعية خلصت" else if (s.monthsToTurn > 0) "دورك بعد ${s.monthsToTurn} شهر وهتقبض ${"%,.0f".format(Locale.US, s.payout)}" else if (s.monthsToTurn == 0) "دورك الشهر ده: ${"%,.0f".format(Locale.US, s.payout)}" else "دورك عدّى (قبضت ${"%,.0f".format(Locale.US, s.payout)})", fontSize = 11.sp, color = Color(0xFF0B9E6F))
                        }
                        TextButton(onClick = { Tools.removeJam(ctx, j.id) }) { Text("حذف", fontSize = 11.sp, color = Color(0xFFE5484D)) }
                    }
                }
                Divider(Modifier.padding(vertical = 8.dp))
                OutlinedTextField(nm, { nm = it }, label = { Text("اسم الجمعية") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mo, { mo = it }, label = { Text("القسط الشهري") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mem, { mem = it }, label = { Text("عدد الأعضاء (= عدد الشهور)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(turn, { turn = it }, label = { Text("دورك (رقم الشهر اللي بتقبض فيه)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(enabled = nm.isNotBlank() && (mo.toDoubleOrNull() ?: 0.0) > 0 && k != null && k > 1 && tn != null && tn in 1..k, onClick = {
                    Tools.addJam(ctx, Jam3eya(System.currentTimeMillis(), nm.trim(), mo.toDouble(), k!!, Tools.ym(), tn!!)); nm = ""; mo = ""; mem = ""; turn = ""
                }) { Text("➕ إضافة (بتبدأ الشهر ده)") }
            } }, confirmButton = { TextButton(onClick = { jamOpen = false }) { Text("تم") } })
    }
}

@Composable
internal fun SplitBillBody(tot0: String, ppl0: String, tip0: String, fr0: String, onAddDebts: (List<String>, Double) -> Unit) {
    var tot by remember { mutableStateOf(tot0) }; var ppl by remember { mutableStateOf(ppl0) }; var tip by remember { mutableStateOf(tip0) }; var fr by remember { mutableStateOf(fr0) }
    val t = tot.toDoubleOrNull(); val n = ppl.toIntOrNull()
    Column {
        OutlinedTextField(tot, { tot = it }, label = { Text("إجمالي الفاتورة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(ppl, { ppl = it }, label = { Text("عدد الأفراد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(tip, { tip = it }, label = { Text("إكرامية %") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(fr, { fr = it }, label = { Text("أسماء الأصحاب (اختياري)") }, placeholder = { Text("مثال: أحمد، منى") }, modifier = Modifier.fillMaxWidth())
        if (t != null && n != null && n > 0) {
            val (per, tp) = Tools.split(t, n, tip.toDoubleOrNull() ?: 0.0)
            Text("على كل فرد: ${"%,.2f".format(Locale.US, per)} ج (الإكرامية ${"%,.2f".format(Locale.US, tp)})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            val names = Tools.friendNames(fr)
            if (names.isNotEmpty()) TextButton(onClick = { onAddDebts(names, per) }) { Text("سجّلهم ديون ليا (${names.size})") }
        }
    }
}

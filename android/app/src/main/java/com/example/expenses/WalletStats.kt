package com.example.expenses

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

/** أنواع المدفوعات والاشتراكات اللي بتتخصم من رصيد الرقم (صرف بس) */
object Services {
    private fun n(s: String) = s.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); 'أ', 'إ', 'آ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; else -> it } }.joinToString("").lowercase()
    private val kinds = listOf(
        "📶 باقات" to Regex("باقه|bundle|ميجا|جيجا|فليكس|flex|نت منزلي"),
        "📱 شحن رصيد وكروت" to Regex("شحن|كارت|كرت|top.?up|recharge|voucher|رصيد لرقم"),
        "🧾 فواتير" to Regex("فاتوره|كهرباء|مياه|غاز|bill|سداد|تسديد|تليفون ارضي|انترنت ارضي"),
        "🔁 اشتراكات" to Regex("اشتراك|subscription|netflix|spotify|shahid|شاهد|youtube|anghami|انغامي|osn|watch ?it"),
        "🛒 مدفوعات وشراء" to Regex("شراء|purchase|\\bpos\\b|fawry|فوري|مدفوعات|merchant|تاجر|\\bqr\\b|دفع ل|دفع عبر")
    )
    /** نوع الخدمة لو العملية صرف وفيها كلمات خدمة، وإلا null */
    fun kind(t: Tx): String? {
        if (t.type != "OUT") return null
        val s = n(t.party + " " + t.body)
        return kinds.firstOrNull { it.second.containsMatchIn(s) }?.first
    }
    fun isPerson(t: Tx): Boolean = t.party.isNotBlank() && !t.party.startsWith("ATM") && kind(t) == null
}

data class WalletSummary(
    val income: Double, val expense: Double, val count: Int,
    val received: List<Pair<String, Double>>, val sent: List<Pair<String, Double>>,
    val services: List<Pair<String, Double>>, val serviceTotal: Double, val monthSpent: Double
)

object WalletStats {
    fun summarize(list: List<Tx>, monthStart: Long): WalletSummary {
        val inc = list.filter { it.type == "IN" }; val out = list.filter { it.type == "OUT" }
        fun top(l: List<Tx>) = l.filter { Services.isPerson(it) || (it.type == "IN" && it.party.isNotBlank() && !it.party.startsWith("ATM")) }
            .groupBy { it.party.trim() }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }.take(5)
        val svc = out.mapNotNull { t -> Services.kind(t)?.let { it to t.amount } }.groupBy({ it.first }, { it.second }).map { it.key to it.value.sum() }.sortedByDescending { it.second }
        return WalletSummary(inc.sumOf { it.amount }, out.sumOf { it.amount }, list.size, top(inc), top(out), svc, svc.sumOf { it.second }, out.filter { it.date >= monthStart }.sumOf { it.amount })
    }
    /** الرصيد التقديري: آخر رصيد معروف + حركة العمليات اللي جت بعده ومفيهاش رصيد خاص بيها */
    fun estimate(lastBalance: Double, balTs: Long, list: List<Tx>): Double =
        lastBalance + list.filter { it.date > balTs + 1000 && Parser.rawBalance(it.body) == null }.sumOf { if (it.type == "IN") it.amount else -it.amount }

    /**
     * أرصدة الصفحة الرئيسية: لكل محفظة عندها رصيد مسجل، الرقم = آخر رصيد رسمي + الحركات اللي بعده.
     * بيرجع (الرقم, وقت آخر رصيد رسمي, هل الرقم تقديري). الحركة اللي جاية في رسالة فيها رصيد
     * مش بتتحسب مرتين: رسالة زي دي بتثبت الرصيد الرسمي بنفسها.
     */
    fun homeEstimates(balances: Map<String, Pair<Double, Long>>, txs: List<Tx>): Map<String, Triple<Double, Long, Boolean>> {
        val byWallet = txs.groupBy { Wallets.detect(it.sender, it.body) }
        return balances.mapValues { (w, b) ->
            val est = estimate(b.first, b.second, byWallet[w] ?: emptyList())
            Triple(est, b.second, Math.abs(est - b.first) > 0.005)
        }
    }

    /** نفس الحساب، بس الصفوف اللي المستخدم استبعدها (استبعاد محلي قابل للتراجع) مش بتتحسب. */
    fun homeEstimates(balances: Map<String, Pair<Double, Long>>, txs: List<Tx>, excluded: Set<String>): Map<String, Triple<Double, Long, Boolean>> =
        homeEstimates(balances, DupReview.visibleOf(txs, excluded))

    /**
     * الرقم الكبير في الرئيسية = مجموع أرقام المحافظ اللي بتظهر تحت بالظبط.
     * مفيش حساب تاني للرقم ده عشان ما يحصلش تعارض بينه وبين الكروت.
     */
    fun homeTotal(balances: Map<String, Pair<Double, Long>>, txs: List<Tx>, excluded: Set<String> = emptySet()): Double =
        homeEstimates(balances, txs, excluded).values.sumOf { it.first }
}

object WalletBudget {
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun get(c: Context, w: String) = sp(c).getFloat("wbud_$w", 0f).toDouble()
    fun set(c: Context, w: String, v: Double) = sp(c).edit().putFloat("wbud_$w", v.toFloat()).apply()
}

@Composable
fun WalletPanel(wallet: String, list: List<Tx>, onSvcFilter: () -> Unit, svcOn: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var dlg by remember { mutableStateOf("") }
    var txt by remember { mutableStateOf("") }
    var mType by remember { mutableStateOf("OUT") }
    var mParty by remember { mutableStateOf("") }
    val s = remember(list, wallet) { WalletStats.summarize(list, BudgetStore.monthStart()) }
    val bal = remember(tick, wallet) { Wallets.load(ctx)[wallet] }
    val est = bal?.let { WalletStats.estimate(it.first, it.second, list) }
    val wb = remember(tick, wallet) { WalletBudget.get(ctx, wallet) }
    val m = "%,.2f"
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Text(wallet, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) { Text("الرصيد", fontSize = 10.sp, color = Color.Gray); Text(bal?.let { m.format(Locale.US, it.first) + " ج" } ?: "غير متاح", fontWeight = FontWeight.Bold, color = Color(0xFF0E9A6B)) }
            Column(Modifier.weight(1f)) { Text("دخل", fontSize = 10.sp, color = Color.Gray); Text("+" + m.format(Locale.US, s.income), fontWeight = FontWeight.Bold, color = Color(0xFF0B9E6F)) }
            Column(Modifier.weight(1f)) { Text("صرف", fontSize = 10.sp, color = Color.Gray); Text("-" + m.format(Locale.US, s.expense), fontWeight = FontWeight.Bold, color = Th.c(0xFFE5484D)) }
        }
        if (est != null && bal != null && Math.abs(est - bal.first) > 0.009) Text("الرصيد التقديري بعد آخر حركة: " + m.format(Locale.US, est) + " ج (من عمليات جت بعد آخر رسالة رصيد)", fontSize = 11.sp, color = Th.c(0xFFF59F00), modifier = Modifier.padding(top = 4.dp))
        Row { TextButton(onClick = { txt = ""; dlg = "bal" }) { Text("تعديل الرصيد", fontSize = 11.sp) }; TextButton(onClick = { txt = ""; mParty = ""; mType = "OUT"; dlg = "tx" }) { Text("➕ عملية يدوية", fontSize = 11.sp) }; TextButton(onClick = { txt = if (wb > 0) wb.toLong().toString() else ""; dlg = "bud" }) { Text(if (wb > 0) "ميزانية المحفظة" else "حدد ميزانية", fontSize = 11.sp) } }
        if (wb > 0) {
            val r = (s.monthSpent / wb).toFloat(); val col = if (r >= 1f) Th.c(0xFFE5484D) else if (r >= .8f) Th.c(0xFFF59F00) else Color(0xFF0B9E6F)
            Text("صرف الشهر ده من المحفظة: %,.0f من %,.0f ج (%d%%)".format(Locale.US, s.monthSpent, wb, (r * 100).toInt()), fontSize = 11.sp, color = col, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(Th.c(0xFFE8EFEC))) { Box(Modifier.fillMaxWidth(r.coerceIn(0.02f, 1f)).fillMaxHeight().background(col)) }
        }
        if (s.received.isNotEmpty()) { Text("⬇ استلمت من", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)); s.received.forEach { Text("${it.first}: +" + m.format(Locale.US, it.second) + " ج", fontSize = 11.sp, color = Color(0xFF0B9E6F)) } }
        if (s.sent.isNotEmpty()) { Text("⬆ حولت إلى", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)); s.sent.forEach { Text("${it.first}: -" + m.format(Locale.US, it.second) + " ج", fontSize = 11.sp, color = Th.c(0xFFE5484D)) } }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🧾 اشتراكات ومدفوعات (اتخصمت من الرصيد)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onSvcFilter) { Text(if (svcOn) "عرض الكل" else "عرضها", fontSize = 11.sp) }
        }
        if (s.services.isEmpty()) Text("مفيش لسه.", fontSize = 11.sp, color = Color.Gray)
        s.services.forEach { Text("${it.first}: -" + m.format(Locale.US, it.second) + " ج", fontSize = 11.sp, color = Th.c(0xFFE5484D)) }
        if (s.services.size > 1) Text("إجمالي المدفوعات: -" + m.format(Locale.US, s.serviceTotal) + " ج", fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    if (dlg == "bal") AlertDialog(onDismissRequest = { dlg = "" }, title = { Text("رصيد $wallet") },
        text = { OutlinedTextField(txt, { txt = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) },
        confirmButton = { TextButton(enabled = txt.toDoubleOrNull() != null, onClick = { val a = txt.toDouble(); val now = System.currentTimeMillis(); Wallets.set(ctx, wallet, a, now); tick++; dlg = ""; scope.launch { withContext(Dispatchers.IO) { runCatching { Api.pushBalance(ctx, wallet, a, now, true) } } } }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = "" }) { Text("إلغاء") } })
    if (dlg == "bud") AlertDialog(onDismissRequest = { dlg = "" }, title = { Text("ميزانية شهرية: $wallet") },
        text = { OutlinedTextField(txt, { txt = it }, singleLine = true, placeholder = { Text("0 = من غير ميزانية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
        confirmButton = { TextButton(onClick = { WalletBudget.set(ctx, wallet, txt.toDoubleOrNull() ?: 0.0); tick++; dlg = "" }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = "" }) { Text("إلغاء") } })
    if (dlg == "tx") AlertDialog(onDismissRequest = { dlg = "" }, title = { Text("عملية يدوية على $wallet") },
        text = { Column {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(mType == "OUT", { mType = "OUT" }, { Text("صرف") }); FilterChip(mType == "IN", { mType = "IN" }, { Text("دخل") }) }
            OutlinedTextField(txt, { txt = it }, singleLine = true, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(mParty, { mParty = it }, singleLine = true, label = { Text("الاسم أو الوصف (اختياري)") })
        } },
        confirmButton = { TextButton(enabled = (txt.toDoubleOrNull() ?: 0.0) > 0, onClick = {
            val a = txt.toDouble(); val now = System.currentTimeMillis(); val ty = mType; val p = mParty.trim(); dlg = ""
            scope.launch { withContext(Dispatchers.IO) { runCatching { AppDb.get(ctx).dao().insert(Tx(amount = a, type = ty, party = p, sender = wallet, body = "[يدوي] " + p, date = now)) } }; tick++ }
        }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = "" }) { Text("إلغاء") } })
}

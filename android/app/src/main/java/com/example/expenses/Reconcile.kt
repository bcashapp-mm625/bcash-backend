package com.example.expenses

import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class Gap(val wallet: String, val date: Long, val expected: Double, val actual: Double, val account: String = "", val since: Long = 0L) { val diff get() = actual - expected }

/** مطابقة الرصيد: لكل محفظة، بنقارن الرصيد في رسالة العملية بالرصيد السابق ± المبلغ ± الرسوم. لو فيه فرق ممكن رسالة فاتتك. */
object Reconcile {
    private val feeRx = Regex("""(?:رسوم|عمولة|عموله|مصاريف|fees?|charges?)[^\d\n]{0,15}(\d[\d,]*(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    fun fee(body: String): Double {
        val t = body.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); '٫' -> '.'; '٬' -> ','; else -> it } }.joinToString("")
        return feeRx.find(t)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    }
    private val acctRx = Regex("""(?:بطاقة|بطاقه|كارت|حساب|card|acct|account|a/c)[^\d\n]{0,15}(?:[*xX•]{0,12})(\d{4})(?!\d)|[*xX•]{2,}(\d{4})(?!\d)""", RegexOption.IGNORE_CASE)
    /** آخر ٤ أرقام للحساب/الكارت لو الرسالة ذكرتهم صراحة، وإلا فاضي (نفس سلوك قبل كده). */
    fun account(body: String): String {
        val t = body.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); else -> it } }.joinToString("")
        val m = acctRx.find(t) ?: return ""
        return m.groupValues[1].ifEmpty { m.groupValues[2] }
    }
    /** تلميح بسيط من إشارة الفرق: الرصيد الفعلي أقل من المتوقع = غالبا صرف فاتك، وأكتر = غالبا دخل فاتك. */
    fun hint(g: Gap): String = if (g.diff < 0) "غالبا فاتك صرف حوالي %,.2f".format(Locale.US, -g.diff) else "غالبا فاتك دخل حوالي %,.2f".format(Locale.US, g.diff)
    /** عدد الرسائل اللي في "محتاج مراجعة" من نفس المحفظة (ونفس الحساب لو معروف) جوه فترة الفرق: سبب محتمل، مش تأكيد. */
    fun pendingReview(g: Gap, items: List<ReviewItem>): Int = items.count {
        it.date > g.since && it.date <= g.date && Wallets.detect(it.sender, it.body) == g.wallet &&
            (g.account.isEmpty() || account(it.body).let { a -> a.isEmpty() || a == g.account })
    }
    fun gaps(txs: List<Tx>, tol: Double = 0.51): List<Gap> {
        val out = ArrayList<Gap>()
        txs.filter { !it.body.startsWith("[يدوي]") }.groupBy { Wallets.detect(it.sender, it.body) to account(it.body) }.forEach { (key, l) ->
            val (w, acct) = key
            var prev: Double? = null
            var prevDate = 0L
            l.sortedWith(compareBy({ it.date }, { it.id })).forEach { t ->
                // رسالة من غير رصيد اتحركت فيها فلوس فعلا: مش هنعرف الرصيد بعدها، فنبدأ السلسلة من أول رصيد جاي بدل ما نطلع فرق وهمي.
                val b = Parser.rawBalance(t.body) ?: run { prev = null; return@forEach }
                val p = prev
                if (p != null) {
                    val exp = if (t.type == "IN") p + t.amount else p - t.amount - fee(t.body)
                    if (Math.abs(exp - b) > tol) out.add(Gap(w, t.date, exp, b, acct, prevDate))
                }
                prev = b
                prevDate = t.date
            }
        }
        return out.sortedByDescending { it.date }
    }
}

/** إخفاء فرق معين على الموبايل ده بس. المفتاح: المحفظة + الحساب + الرصيد اللي في الرسالة، فلو الأرقام اتغيرت بيرجع يظهر. مبيمسحش أي بيانات. */
object GapDismiss {
    fun key(g: Gap) = g.wallet + "|" + g.account + "|" + "%.2f".format(Locale.US, g.actual)
    private fun sp(c: android.content.Context) = c.getSharedPreferences("bcash", android.content.Context.MODE_PRIVATE)
    fun all(c: android.content.Context): Set<String> = sp(c).getStringSet("gap_dismissed", emptySet())!!.toSet()
    @Synchronized fun dismiss(c: android.content.Context, g: Gap) { sp(c).edit().putStringSet("gap_dismissed", (all(c) + key(g)).toList().takeLast(200).toSet()).apply() }
    fun visible(gs: List<Gap>, dismissed: Set<String>): List<Gap> = gs.filter { key(it) !in dismissed }
}

object Diag {
    fun explain(sender: String, body: String): List<String> {
        val l = ArrayList<String>()
        l.add("المحفظة/المصدر: " + Wallets.detect(sender, body) + (Banks.detect(sender)?.let { " (بنك معروف من المرسل)" } ?: ""))
        val k = Classifier.classify(body)
        l.add("التصنيف: " + when (k) { Kind.TRANSACTION -> "عملية مالية"; Kind.BALANCE -> "رسالة رصيد"; Kind.OTP -> "رمز تحقق (بيتجاهل)"; Kind.PROMO -> "إعلان/عرض (بيتجاهل)"; Kind.FAILED -> "عملية فاشلة (بتتجاهل)"; Kind.OTHER -> "غير مالية/غير واضحة" })
        val p = Parser.parse(body)
        if (p != null) l.add("القراءة: " + (if (p.type == "IN") "دخل" else "صرف") + " %,.2f".format(Locale.US, p.amount) + (if (p.party.isNotBlank()) " | الطرف: ${p.party}" else ""))
        else l.add("القراءة: مفيش عملية اتقرت" + (if (k == Kind.TRANSACTION || Classifier.needsReview(body)) " (هتروح لـ\"محتاج مراجعة\")" else ""))
        Parser.rawBalance(body)?.let { l.add("الرصيد في الرسالة: %,.2f".format(Locale.US, it)) }
        val f = Reconcile.fee(body); if (f > 0) l.add("الرسوم: %,.2f".format(Locale.US, f))
        return l
    }
}

@Composable
fun ReconcileCard(list: List<Tx>) {
    val added = Wallets.added(androidx.compose.ui.platform.LocalContext.current)
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    var dtick by remember { mutableStateOf(0) }
    val g = remember(list.size, added, dtick) { GapDismiss.visible(Reconcile.gaps(list), GapDismiss.all(ctx0)).filter { it.wallet in added && System.currentTimeMillis() - it.date < 30L * 86400000 }.distinctBy { it.wallet to it.account } }
    val st = ImportRun.state.value
    if (g.isEmpty()) {
        if (st is ImportState.Done && ImportRun.gapWalletsBefore.isNotEmpty()) {
            val closed = ImportRun.closedWallets(ImportRun.gapWalletsBefore, emptySet())
            ImportClosedCard(st, closed) { ImportRun.state.value = ImportState.Idle; ImportRun.gapWalletsBefore = emptySet() }
        }
        return
    }
    val fmt = remember { java.text.SimpleDateFormat("d/M HH:mm", Locale("ar")) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.c(0xFFFFF0E0)).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("⚠ فرق في الرصيد", fontWeight = FontWeight.Bold, color = Color(0xFF9A4A00)); Spacer(Modifier.width(8.dp)); InfoDot("⚠ فرق في الرصيد", "الرصيد المسجل في رسالة مختلف عن اللي التطبيق حاسبه من العمليات. غالبا فيه رسالة ناقصة، استورد الرسائل تاني.") }
        g.forEach { Text("${it.wallet}${if (it.account.isNotEmpty()) " (حساب/كارت المنتهي بـ ${it.account})" else ""}: المتوقع %,.2f والرسالة قالت %,.2f (فرق %,.2f) عند ${fmt.format(java.util.Date(it.date))}. ${Reconcile.hint(it)} (تقريبي، الرسوم ممكن تأثر).".format(Locale.US, it.expected, it.actual, it.diff), fontSize = 11.sp, color = Color(0xFF9A4A00)); val nrv = Reconcile.pendingReview(it, ReviewStore.load(ctx0)); if (nrv > 0) Text("فيه $nrv رسالة في \"محتاج مراجعة\" في نفس الفترة، ممكن تكون هي السبب. راجعها الأول.", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9A4A00)); TextButton(onClick = { GapDismiss.dismiss(ctx0, it); dtick++ }) { Text("تجاهل الفرق ده", fontSize = 11.sp) } }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        ImportGapAction(ImportRun.state.value) {
            ImportRun.gapWalletsBefore = g.map { it.wallet }.toSet()
            if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                ImportRun.state.value = ImportState.Failed("إذن الرسائل مش مفعل. فعّله من الإعدادات واضغط تاني")
            } else scope.launch { val sk = java.util.concurrent.ConcurrentHashMap<String, Int>(); ImportRun.run({ sk.toMap() }) { p -> Importer.importInbox(ctx.applicationContext, 2000, p, sk) } }
        }
    }
}

@Composable
fun DiagCard() {
    var open by remember { mutableStateOf(false) }
    var s by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<String>>(emptyList()) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Text("🔍 تشخيص رسالة", fontWeight = FontWeight.Bold)
        Text("الصق رسالة وشوف إزاي التطبيق هيقراها وليه. بيتحلل على الموبايل بس.", fontSize = 10.sp, color = Color.Gray)
        if (!open) TextButton(onClick = { open = true }) { Text("افتح") } else {
            OutlinedTextField(s, { s = it }, label = { Text("المرسل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(b, { b = it }, label = { Text("نص الرسالة") }, modifier = Modifier.fillMaxWidth())
            Button(enabled = b.isNotBlank(), onClick = { res = Diag.explain(s, b) }) { Text("حلل") }
            res.forEach { Text(it, fontSize = 12.sp) }
        }
    }
}

/** بعد الاستيراد لو الفرق اتقفل: الكارت بيفضل ويقول أنهي محفظة والنتيجة، لحد ما المستخدم يقفله. */
@Composable
fun ImportClosedCard(st: ImportState.Done, closed: List<String>, onDismiss: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFE3F6EF)).padding(14.dp)) {
        Text(if (st.newCount > 0) "✔ فرق الرصيد اتقفل" else "الاستيراد خلص", fontWeight = FontWeight.Bold, color = Color(0xFF0B6B4B))
        if (closed.isNotEmpty()) Text("المحفظة: " + closed.joinToString("، "), fontSize = 11.sp, color = Color(0xFF0B6B4B))
        Text(ImportRun.label(st), fontSize = 11.sp, color = Color(0xFF0B6B4B))
        if (st.newCount == 0) Text("مفيش رسائل جديدة اتضافت، فالفرق اختفى لسبب تاني مش من الاستيراد.", fontSize = 11.sp, color = Color(0xFF0B6B4B))
        TextButton(onClick = onDismiss) { Text("تمام") }
    }
}

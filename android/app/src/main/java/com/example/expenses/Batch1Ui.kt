package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** حفظ قوائم بسيطة محليًا: كل سطر = حقول مفصولة بـ US */
object B1Store {
    private const val US = '\u001f'
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun load(c: Context, key: String): List<List<String>> =
        (sp(c).getString("b1_$key", "") ?: "").split('\n').filter { it.isNotBlank() }.map { it.split(US) }
    fun save(c: Context, key: String, rows: List<List<String>>) {
        sp(c).edit().putString("b1_$key", rows.joinToString("\n") { r -> r.joinToString(US.toString()) { it.replace('\n', ' ').replace(US, ' ') } }).apply()
    }
}

fun b1Num(s: String): Double? = B1.norm(s).replace("٫", ".").replace(",", ".").trim().toDoubleOrNull()

@Composable
fun MoreToolsCard() {
    val ctx0 = LocalContext.current
    val all by remember { AppDb.get(ctx0).dao().all() }.collectAsState(initial = emptyList())
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card)
            .clickable { open = true }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("🧰 تحليلات وحاسبات (٦٠+ أداة)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
            Text("بحث ذكي، تحليل صرفك، قرض، زكاة، ذهب، ادخار، تصدير", fontSize = 11.sp, color = Th.muted)
        }
    }
    if (open) MoreToolsDialog(all) { open = false }
}

@Composable
fun MoreToolsDialog(all: List<Tx>, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val names = listOf("📊 تحليلات", "🧠 أعمق", "🛡 نصب", "🔎 بحث", "🧮 حاسبات", "📌 متابعة", "📤 تصدير")
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Th.bg) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("أدوات وتحليلات", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Th.ink, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text("إغلاق") }
                }
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = Th.bg) {
                    names.forEachIndexed { i, n -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(n, fontSize = 13.sp) }) }
                }
                when (tab) {
                    0 -> InsightsTab(all)
                    1 -> DeeperTab(all)
                    2 -> ScamTab()
                    3 -> SearchTab(all)
                    4 -> CalcsTab()
                    5 -> TrackersTab(all)
                    else -> ExportTab(all)
                }
            }
        }
    }
}

@Composable
private fun InsightsTab(all: List<Tx>) {
    val list = remember(all.size) { B1.insights(all) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
        items(list) { i ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.card).padding(12.dp)) {
                Text(i.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
                Spacer(Modifier.height(4.dp))
                Text(i.text, fontSize = 13.sp, color = Th.muted)
            }
        }
    }
}

@Composable
private fun SearchTab(all: List<Tx>) {
    var q by remember { mutableStateOf("") }
    val res = remember(q, all.size) { if (q.isBlank()) emptyList() else B1.search(all, q) }
    val fmt = remember { SimpleDateFormat("d/M HH:mm", Locale.US) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(q, { q = it }, label = { Text("اكتب زي: صرفت اكتر من 500 الشهر ده") }, modifier = Modifier.fillMaxWidth())
        Text("جرّب: استلمت من علي - فودافون امبارح - اقل من 50 الاسبوع", fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(vertical = 4.dp))
        if (q.isNotBlank()) {
            val tot = res.sumOf { if (it.type == "IN") it.amount else -it.amount }
            Text("${res.size} عملية، الصافي ${B1.f(tot)} ج", fontWeight = FontWeight.Bold, color = Th.ink)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(res.take(200)) { t ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Th.card).padding(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(t.party.ifBlank { t.sender }, fontSize = 13.sp, color = Th.ink, fontWeight = FontWeight.Bold)
                        Text(fmt.format(Date(t.date)), fontSize = 11.sp, color = Th.muted)
                    }
                    Text((if (t.type == "IN") "+" else "-") + B1.f(t.amount), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Th.ink)
                }
            }
        }
    }
}

@Composable
private fun CalcsTab() {
    var openId by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
        items((B1.calcs + B2.calcs + B3.calcs + B4.calcs + B6.calcs + B7.calcs + B9.calcs + B10.calcs).distinctBy { it.id }) { c ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.card).padding(12.dp)) {
                Text(c.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Th.ink, modifier = Modifier.fillMaxWidth().clickable { openId = if (openId == c.id) "" else c.id })
                if (openId == c.id) CalcForm(c)
            }
        }
    }
}

@Composable
private fun CalcForm(c: B1.Calc) {
    val vals = remember(c.id) { mutableStateListOf<String>().also { l -> c.labels.forEach { _ -> l.add("") } } }
    var res by remember(c.id) { mutableStateOf("") }
    Column(Modifier.padding(top = 8.dp)) {
        c.labels.forEachIndexed { i, l -> OutlinedTextField(vals[i], { vals[i] = it }, label = { Text(l) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) }
        Button(onClick = {
            val n = vals.map { b1Num(it) }
            res = if (n.any { it == null }) "اكتب كل الأرقام" else runCatching { c.run(n.map { it!! }) }.getOrDefault("الأرقام دي مش مظبوطة")
        }, modifier = Modifier.padding(top = 6.dp)) { Text("احسب") }
        if (res.isNotBlank()) Text(res, color = Th.ink, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun TrackersTab(allTx: List<Tx> = emptyList()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        var which by remember { mutableStateOf(0) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("الأقساط", "أمنيات", "صافي ثروتي", "دين الأصحاب", "حدود المحافظ", "حدود الجهات", "أهدافي", "فواتير", "قايمة مشتريات", "سجل أسعار", "دخل متوقع", "سجل بنزين").forEachIndexed { i, n ->
                FilterChip(selected = which == i, onClick = { which = i }, label = { Text(n) })
            }
        }
        Spacer(Modifier.height(8.dp))
        when (which) {
            0 -> ListTracker("inst", "الأقساط", listOf("اسم القسط", "القسط الشهري", "باقي كام شهر")) { rows ->
                val m = rows.sumOf { b1Num(it.getOrElse(1) { "" }) ?: 0.0 }
                val rem = rows.sumOf { (b1Num(it.getOrElse(1) { "" }) ?: 0.0) * (b1Num(it.getOrElse(2) { "" }) ?: 0.0) }
                "عليك ${B1.f(m)} ج كل شهر، وباقي ${B1.f(rem)} ج إجمالي"
            }
            1 -> ListTracker("wish", "الأمنيات", listOf("الحاجة", "السعر")) { rows ->
                "إجمالي الأمنيات ${B1.f(rows.sumOf { b1Num(it.getOrElse(1) { "" }) ?: 0.0 })} ج"
            }
            3 -> ListTracker("ledger", "دفتر ديون الأصحاب", listOf("الاسم", "المبلغ", "ليا / عليا")) { rows -> B2.ledger(rows) }
            4 -> ListTracker("wlim", "حد شهري لكل محفظة", listOf("اسم المحفظة (زي ما بتظهر)", "الحد الشهري")) { rows ->
                B2.walletLimits(allTx, System.currentTimeMillis(), rows.mapNotNull { r -> (b1Num(r.getOrElse(1) { "" }))?.let { r[0].trim() to it } }.toMap())
            }
            5 -> ListTracker("mbud", "حد شهري لكل جهة", listOf("اسم الجهة (محل/تطبيق)", "الحد الشهري")) { rows -> B8.merchantBudgets(allTx, System.currentTimeMillis(), rows) }
            6 -> ListTracker("goals2", "أهدافي", listOf("الهدف", "المطلوب", "اللي جمعته")) { rows -> B8.goals(rows) }
            7 -> ListTracker("bills2", "فواتيري", listOf("الفاتورة", "المبلغ", "يوم الاستحقاق (١-٢٨)")) { rows -> B8.bills(rows, System.currentTimeMillis()) }
            8 -> ListTracker("shop2", "قايمة مشتريات", listOf("الصنف", "السعر", "العدد")) { rows -> B8.shopping(rows) }
            9 -> ListTracker("price2", "سجل أسعار", listOf("الصنف", "السعر")) { rows -> B8.priceLog(rows) }
            10 -> ListTracker("inc2", "دخل متوقع", listOf("المصدر", "القيمة الشهرية")) { rows -> B8.expectedIncome(rows, allTx, System.currentTimeMillis()) }
            11 -> ListTracker("car2", "سجل بنزين", listOf("تسمية", "كم من آخر مرة", "لترات", "التكلفة")) { rows -> B8.carLog(rows) }
            else -> ListTracker("nw", "صافي الثروة", listOf("البند", "المبلغ", "نوع (أصل/التزام)")) { rows ->
                val a = rows.filter { !it.getOrElse(2) { "" }.contains("التزام") }.sumOf { b1Num(it.getOrElse(1) { "" }) ?: 0.0 }
                val l = rows.filter { it.getOrElse(2) { "" }.contains("التزام") }.sumOf { b1Num(it.getOrElse(1) { "" }) ?: 0.0 }
                "أصول ${B1.f(a)} ج - التزامات ${B1.f(l)} ج = صافي ${B1.f(a - l)} ج"
            }
        }
    }
}

@Composable
private fun ListTracker(key: String, title: String, fields: List<String>, summary: (List<List<String>>) -> String) {
    val ctx = LocalContext.current
    var rows by remember(key) { mutableStateOf(B1Store.load(ctx, key)) }
    val input = remember(key) { mutableStateListOf<String>().also { l -> fields.forEach { _ -> l.add("") } } }
    Column {
        Text(title, fontWeight = FontWeight.Bold, color = Th.ink)
        Text(summary(rows), fontSize = 12.sp, color = Th.muted, modifier = Modifier.padding(vertical = 4.dp))
        fields.forEachIndexed { i, f -> OutlinedTextField(input[i], { input[i] = it }, label = { Text(f) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) }
        Button(onClick = {
            if (input[0].isNotBlank()) {
                rows = rows + listOf(input.toList()); B1Store.save(ctx, key, rows)
                for (i in input.indices) input[i] = ""
            }
        }, modifier = Modifier.padding(vertical = 6.dp)) { Text("إضافة") }
        rows.forEachIndexed { idx, r ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Th.card).padding(8.dp).padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.joinToString(" - "), fontSize = 12.sp, color = Th.ink, modifier = Modifier.weight(1f))
                TextButton(onClick = { rows = rows.filterIndexed { i, _ -> i != idx }; B1Store.save(ctx, key, rows) }) { Text("حذف") }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ExportTab(all: List<Tx>) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var duplicates by remember { mutableStateOf(false) }
    if (duplicates) DupDialog { duplicates=false }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick={duplicates=true}) { Text("مراجعة عمليات متشابهة · بدون حذف تلقائي") }
        Text("ملف بكل عملياتك (${all.size}) تحتفظ بيه. محتاجه لو غيرت الموبايل أو عملت إعادة تثبيت.", color = Th.muted, fontSize = 13.sp)
        Button(onClick = {
            msg = runCatching { b1ShareFile(ctx, "json", "application/json", B1.exportJson(all)); "تم تجهيز الملف" }.getOrElse { "فشل التصدير: " + (it.message ?: "") }
        }) { Text("📤 تصدير JSON كامل") }
        Button(onClick = {
            msg = runCatching { Export.share(ctx, all); "تم تجهيز الملف" }.getOrElse { "فشل التصدير: " + (it.message ?: "") }
        }) { Text("📤 تصدير CSV (يفتح في Excel)") }
        val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                msg = "جاري الاستيراد..."
                val app = ctx.applicationContext
                Thread {
                    val res = runCatching {
                        val text = app.contentResolver.openInputStream(uri)!!.use { String(it.readBytes(), Charsets.UTF_8) }
                        kotlinx.coroutines.runBlocking {
                            val dao = AppDb.get(app).dao()
                            val parsed = B11.parseAny(text, Prefs.phone(app))
                            val fresh = B11.dedupe(parsed, dao.snapshot())
                            var added = 0
                            fresh.forEach { if (dao.insert(it) > 0) added++ }
                            "اتقرا ${parsed.size} عملية، واتضاف $added جديدة (والباقي مكرر)"
                        }
                    }.getOrElse { "فشل الاستيراد: ملف مش مظبوط" }
                    android.os.Handler(android.os.Looper.getMainLooper()).post { msg = res }
                }.start()
            }
        }
        OutlinedButton(onClick = { picker.launch("*/*") }) { Text("📥 استيراد من ملف JSON أو CSV (بتاع B Cash)") }
        var dg by remember { mutableStateOf(Digest.enabled(ctx)) }
        OutlinedButton(onClick = { dg = !dg; Digest.setEnabled(ctx, dg) }) { Text(if (dg) "📊 ملخص اليوم بالليل: شغال (اضغط للإيقاف)" else "📊 ملخص اليوم بالليل: واقف (اضغط للتشغيل)") }
        if (msg.isNotBlank()) Text(msg, color = Th.ink)
        Text("للنسخة المشفرة بكلمة سر: من إعدادات الأمان في الشاشة الرئيسية.", color = Th.muted, fontSize = 12.sp)
    }
}

fun b1ShareFile(c: Context, ext: String, mime: String, text: String) {
    val dir = java.io.File(c.getExternalFilesDir(null), "Download").also { it.mkdirs() }
    val file = java.io.File(dir, "bcash-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + "." + ext)
    file.writeText(text, Charsets.UTF_8)
    val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", file)
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType(mime).putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    c.startActivity(android.content.Intent.createChooser(i, "تصدير").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun DeeperTab(all: List<Tx>) {
    val ctx = LocalContext.current
    var day by remember { mutableStateOf((ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).getInt("cycle_day", 1)).toString()) }
    val now = System.currentTimeMillis()
    val d = day.toIntOrNull() ?: 1
    val list = remember(all.size, day) {
        B2.cycleSummary(all, now, d) + B2.deeper(all, now, { t -> TxMeta.tags(ctx, t) }, runCatching { detectSubs(all) }.getOrDefault(emptyList())) + B6.health(all, now) + B7.insights(all, now) + B5.insights(all, now) + listOf(B1.Insight("ملخص أسبوعي للمشاركة", B2.digest(all, now)))
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
        item {
            OutlinedTextField(day, { day = it.filter { c -> c.isDigit() }.take(2); day.toIntOrNull()?.let { v -> if (v in 1..28) ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putInt("cycle_day", v).apply() } },
                label = { Text("يوم نزول المرتب (١ إلى ٢٨)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        items(list) { i ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.card).padding(12.dp)) {
                Text(i.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
                Spacer(Modifier.height(4.dp))
                Text(i.text, fontSize = 13.sp, color = Th.muted)
            }
        }
        item { Button(onClick = { runCatching { b1ShareFile(ctx, "txt", "text/plain", B2.digest(all, now)) } }) { Text("📤 شارك الملخص الأسبوعي") } }
    }
}

@Composable
private fun ScamTab() {
    val ctx = LocalContext.current
    var txt by remember { mutableStateOf("") }
    var scan by remember { mutableStateOf(listOf<Pair<String, B2.ScamResult>>()) }
    var scanned by remember { mutableStateOf(false) }
    val res = remember(txt) { if (txt.isBlank()) null else B2.scam(txt) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
        item {
            Text("الصق أي رسالة تشك فيها. الفحص بيتم على تليفونك ومفيش حاجة بتتبعت.", fontSize = 12.sp, color = Th.muted)
            OutlinedTextField(txt, { txt = it }, label = { Text("نص الرسالة") }, modifier = Modifier.fillMaxWidth())
            if (res != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Th.card).padding(12.dp)) {
                Text("${res.level} (${res.score}/100)", fontWeight = FontWeight.Bold, color = Th.ink)
                res.reasons.forEach { Text("• $it", fontSize = 12.sp, color = Th.muted) }
                if (res.reasons.isEmpty()) Text("مفيش علامات نصب واضحة، بس خليك حذر دايمًا.", fontSize = 12.sp, color = Th.muted)
            }
            Button(onClick = {
                scan = runCatching {
                    val l = ArrayList<Pair<String, B2.ScamResult>>()
                    ctx.contentResolver.query(android.net.Uri.parse("content://sms/inbox"), arrayOf("address", "body"), null, null, "date DESC")?.use {
                        var n = 0
                        while (it.moveToNext() && n < 400) { n++; val a = it.getString(0) ?: ""; val b = it.getString(1) ?: ""; val r = B2.scam(b); if (r.score >= 30) l.add(a to r) }
                    }
                    l.toList()
                }.getOrDefault(emptyList()); scanned = true
            }, modifier = Modifier.padding(top = 8.dp)) { Text("🔎 افحص آخر ٤٠٠ رسالة عندي") }
            if (scanned) Text(if (scan.isEmpty()) "مفيش رسائل مشبوهة" else "${scan.size} رسالة مشبوهة:", fontWeight = FontWeight.Bold, color = Th.ink)
        }
        items(scan) { (a, r) ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Th.card).padding(10.dp)) {
                Text("$a: ${r.level} (${r.score})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
                Text(r.reasons.joinToString("، "), fontSize = 12.sp, color = Th.muted)
            }
        }
    }
}

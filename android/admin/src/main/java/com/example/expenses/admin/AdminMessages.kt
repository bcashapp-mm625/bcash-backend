package com.example.expenses.admin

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsRow(val id: Long, val user: String, val sender: String, val category: String, val body: String, val ts: String)

@Composable
fun AdminToolsCard(onLogout: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer).clickable { open = true }.padding(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text("📨 الرسائل والإدارة", fontWeight = FontWeight.Bold)
            Text("رسائل المحافظ (بموافقة المستخدم)، إحصائيات، أعلام الميزات، إعلانات، بلاغات", fontSize = 12.sp)
        }
    }
    if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            var tab by remember { mutableStateOf(0) }
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("الإدارة", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = { open = false }) { Text("إغلاق") }
                }
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 4.dp) {
                    listOf("الرسائل", "إحصائيات", "الأعلام", "إعلانات", "بلاغات", "تصنيف", "مؤشرات", "سجل العمليات", "قواعد", "مراجعة القواعد", "أعلام مدعومة", "الحساب").forEachIndexed { i, n -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(n) }) }
                }
                when (tab) {
                    0 -> MessagesTab()
                    1 -> StatsTab()
                    2 -> FlagsTab()
                    3 -> AnnTab()
                    4 -> BugsTab()
                    5 -> ReviewTab()
                    6 -> MetricsTab()
                    7 -> AuditTab()
                    8 -> RulesTab()
                    9 -> RulesReviewTab()
                    10 -> TypedFlagsTab()
                    else -> AccountTab(onLogout)
                }
            }
        }
    }
}

private fun parseRows(o: JSONObject): List<SmsRow> {
    val a = o.optJSONArray("items") ?: return emptyList()
    return (0 until a.length()).map { val x = a.getJSONObject(it); SmsRow(x.optLong("id"), x.optString("user"), x.optString("sender"), x.optString("category"), x.optString("body"), x.optString("ts")) }
}

private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
private val cats = listOf("" to "الكل", "income" to "دخل", "spend" to "صرف", "balance" to "رصيد", "fee" to "رسوم", "other" to "أخرى")
private fun fmtTs(s: String): String = runCatching {
    val d = java.time.OffsetDateTime.parse(s); SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(d.toInstant().toEpochMilli()))
}.getOrDefault(s)

@Composable
private fun MessagesTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var sender by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf(listOf<SmsRow>()) }
    var total by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load(append: Boolean) {
        busy = true
        scope.launch {
            val off = if (append) rows.size else 0
            val path = "/admin/messages?limit=50&offset=$off&q=${enc(q)}&sender=${enc(sender)}&category=$cat&from=${enc(from)}&to=${enc(to)}"
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, path) } }
            busy = false
            r.onSuccess { total = it.optInt("total"); val n = parseRows(it); rows = if (append) rows + n else n; msg = "" }.onFailure { msg = it.message ?: "خطأ" }
        }
    }
    LaunchedEffect(Unit) { load(false) }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        OutlinedTextField(q, { q = it }, label = { Text("بحث في نص الرسالة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(sender, { sender = it }, label = { Text("المرسل") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(from, { from = it }, label = { Text("من (2026-11-01)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(to, { to = it }, label = { Text("إلى") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            cats.forEach { (k, n) -> FilterChip(selected = cat == k, onClick = { cat = k }, label = { Text(n, fontSize = 11.sp) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { load(false) }, enabled = !busy) { Text(if (busy) "..." else "بحث") }
            Spacer(Modifier.width(8.dp))
            Text("الإجمالي: $total (الأحدث أولاً)", fontSize = 12.sp)
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            items(rows, key = { it.id }) { m ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp)) {
                    Text("${m.sender} | ${m.category} | ${m.user} | ${fmtTs(m.ts)}", fontSize = 11.sp)
                    Text(m.body, fontSize = 13.sp)
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/messages/${m.id}", "DELETE") } }
                            rows = rows.filter { it.id != m.id }; total = (total - 1).coerceAtLeast(0)
                        }
                    }) { Text("حذف") }
                }
            }
            if (rows.size < total) item { TextButton(onClick = { load(true) }, enabled = !busy) { Text("تحميل المزيد") } }
        }
    }
}

@Composable
private fun StatsTab() {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("جاري التحميل...") }
    LaunchedEffect(Unit) {
        text = withContext(Dispatchers.IO) {
            runCatching {
                val o = Api.raw(ctx, "/admin/overview"); val m = Api.raw(ctx, "/admin/messages/stats")
                val u = o.getJSONObject("users"); val k = m.getJSONObject("consent")
                val sb = StringBuilder()
                sb.append("المستخدمين: ${u.optInt("total")} (جدد 24 ساعة: ${u.optInt("d1")} | 7 أيام: ${u.optInt("d7")} | محظور: ${u.optInt("blocked")})\n")
                sb.append("بلاغات: ${o.optInt("bugs")}\n\nموافقات مشاركة الرسائل: شغالة ${k.optInt("on_")} | اتسحبت ${k.optInt("withdrawn")}\n")
                sb.append("رسائل مخزنة: ${m.optInt("total")} من ${m.optInt("users")} مستخدم\n\nحسب النوع:\n")
                val c = m.optJSONArray("categories"); if (c != null) for (i in 0 until c.length()) sb.append("• ${c.getJSONObject(i).optString("category")}: ${c.getJSONObject(i).optInt("n")}\n")
                sb.append("\nأكتر المرسلين:\n")
                val s = m.optJSONArray("senders"); if (s != null) for (i in 0 until s.length()) sb.append("• ${s.getJSONObject(i).optString("sender")}: ${s.getJSONObject(i).optInt("n")}\n")
                sb.toString()
            }.getOrElse { it.message ?: "خطأ" }
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) { item { Text(text, fontSize = 13.sp) } }
}

@Composable
private fun FlagsTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(listOf<Triple<String, String, String>>()) }
    var k by remember { mutableStateOf("") }
    var v by remember { mutableStateOf("on") }
    var msg by remember { mutableStateOf("") }
    fun load() { scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/flags") } }
        r.onSuccess { o -> val a = o.optJSONArray("items"); items = if (a == null) emptyList() else (0 until a.length()).map { Triple(a.getJSONObject(it).optString("k"), a.getJSONObject(it).optString("v"), a.getJSONObject(it).optString("note")) } }.onFailure { msg = it.message ?: "خطأ" }
    } }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Text("أعلام الميزات بتتقرأ من التطبيق (/api/v1/app/flags) وتقدر تشغل/تقفل أي ميزة عن بعد.", fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(k, { k = it }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(v, { v = it }, label = { Text("القيمة") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/flags/${enc(k)}", "PUT", JSONObject().put("v", v)) } }
                r.onFailure { msg = it.message ?: "خطأ" }; load()
            } }, enabled = k.isNotBlank()) { Text("حفظ") }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        LazyColumn { items(items) { (a, b, _) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$a = $b", Modifier.weight(1f))
                TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/flags/${enc(a)}", "DELETE") } }; load() } }) { Text("حذف") }
            }
        } }
    }
}

@Composable
private fun AnnTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(listOf<Triple<Long, String, String>>()) }
    var t by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    fun load() { scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/announcements") } }
        r.onSuccess { o -> val a = o.optJSONArray("items"); items = if (a == null) emptyList() else (0 until a.length()).map { Triple(a.getJSONObject(it).optLong("id"), a.getJSONObject(it).optString("title"), a.getJSONObject(it).optString("body")) } }.onFailure { msg = it.message ?: "خطأ" }
    } }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        OutlinedTextField(t, { t = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(b, { b = it }, label = { Text("النص") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/announcements", "POST", JSONObject().put("title", t).put("body", b)) } }
            r.onSuccess { t = ""; b = ""; msg = "تم النشر" }.onFailure { msg = it.message ?: "خطأ" }; load()
        } }, enabled = t.isNotBlank() && b.isNotBlank()) { Text("نشر إعلان") }
        if (msg.isNotEmpty()) Text(msg, fontSize = 12.sp)
        LazyColumn { items(items) { (id, a, c) ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(a, fontWeight = FontWeight.Bold); Text(c, fontSize = 12.sp)
                TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/announcements/$id", "DELETE") } }; load() } }) { Text("إخفاء") }
            }
        } }
    }
}

@Composable
private fun BugsTab() {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(listOf<String>()) }
    var msg by remember { mutableStateOf("جاري التحميل...") }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/bug-reports") } }
        r.onSuccess { o -> val a = o.optJSONArray("items"); items = if (a == null) emptyList() else (0 until a.length()).map { val x = a.getJSONObject(it); "${x.optString("user")} | v${x.optString("app_ver")} | ${fmtTs(x.optString("created_at"))}\n${x.optString("text")}" }; msg = if (items.isEmpty()) "مفيش بلاغات" else "" }
            .onFailure { msg = it.message ?: "خطأ" }
    }
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        item { if (msg.isNotEmpty()) Text(msg) }
        items(items) { Text(it, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) }
    }
}

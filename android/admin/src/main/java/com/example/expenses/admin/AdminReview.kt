package com.example.expenses.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val labelCats = listOf("income" to "دخل", "spend" to "صرف", "balance" to "رصيد", "fee" to "رسوم", "transfer" to "تحويل", "other" to "أخرى")

@Composable
fun ReviewTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(listOf<Triple<Long, String, String>>()) }
    var total by remember { mutableStateOf(0) }
    var err by remember { mutableStateOf("") }
    fun load() {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/messages/review?limit=30") } }
            r.onSuccess { o ->
                total = o.optInt("total"); err = ""
                val a = o.optJSONArray("items")
                items = if (a == null) emptyList() else (0 until a.length()).map { val x = a.getJSONObject(it); Triple(x.optLong("id"), x.optString("sender"), x.optString("body")) }
            }.onFailure { err = it.message ?: "فشل" }
        }
    }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Text("رسائل محتاجة تصنيف: $total", fontSize = 14.sp)
        if (err.isNotEmpty()) Text(err, fontSize = 12.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(items) { (id, sender, body) ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(8.dp)) {
                        Text(sender, fontSize = 12.sp)
                        Text(body, fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            labelCats.forEach { (k, n) ->
                                TextButton(contentPadding = PaddingValues(4.dp), onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/messages/$id/label", "PUT", JSONObject().put("category", k)) } }
                                        items = items.filter { it.first != id }; total = (total - 1).coerceAtLeast(0)
                                        if (items.isEmpty()) load()
                                    }
                                }) { Text(n, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
        TextButton(onClick = { load() }) { Text("تحديث") }
    }
}

@Composable
fun MetricsTab() {
    val ctx = LocalContext.current
    var txt by remember { mutableStateOf("...") }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/messages/metrics") } }
        txt = r.fold({ o ->
            val days = o.optJSONArray("days")
            val d = if (days == null) "" else (0 until days.length()).joinToString("\n") { days.getJSONObject(it).let { x -> x.optString("day") + "  :  " + x.optInt("n") } }
            val tot = o.optInt("total"); val lab = o.optInt("labeled")
            "إجمالي الرسائل: $tot\nمصنفة يدويًا: $lab\nمحتاجة تصنيف: ${o.optInt("unlabeled")}\nعدد المرسلين: ${o.optInt("senders")}\nنسبة التصنيف اليدوي: ${if (tot > 0) lab * 100 / tot else 0}%\n\nآخر 14 يوم:\n$d"
        }, { it.message ?: "فشل" })
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) { Text(txt, fontSize = 14.sp) }
}

@Composable
fun AuditTab() {
    val ctx = LocalContext.current
    var rows by remember { mutableStateOf(listOf<String>()) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/audit?limit=100") } }
        r.onSuccess { o ->
            val a = o.optJSONArray("items")
            rows = if (a == null) emptyList() else (0 until a.length()).map { val x = a.getJSONObject(it); x.optString("ts").take(16).replace('T', ' ') + "  " + x.optString("admin_email") + "  " + x.optString("method") + " " + x.optString("path") + "  " + x.optInt("status") }
        }.onFailure { err = it.message ?: "فشل" }
    }
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        if (err.isNotEmpty()) item { Text(err) }
        items(rows) { Text(it, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp)) }
    }
}

package com.example.expenses.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

@Composable
fun RulesTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("[]") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/parser-rules", "GET", null) } }
        r.onSuccess { text = (it.optJSONArray("rules")?.toString(2)) ?: "[]" }.onFailure { msg = it.message ?: "فشل التحميل" }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("قواعد قراءة الرسائل", fontSize = 16.sp)
        Text("بتتجرب في التطبيق بس لو القارئ الأساسي معرفش الرسالة. كل قاعدة: name, rx (regex), type (IN أو OUT), amount (رقم جروب المبلغ), party (رقم جروب الطرف اختياري). حد أقصى ٥٠ قاعدة.", fontSize = 12.sp)
        OutlinedTextField(text, { text = it }, label = { Text("JSON") }, minLines = 8, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = {
            val arr = runCatching { org.json.JSONArray(text) }.getOrNull()
            if (arr == null) { msg = "الـ JSON مش مظبوط"; return@Button }
            busy = true; msg = ""
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/parser-rules", "POST", JSONObject().put("rules", arr)) } }
                busy = false
                r.onSuccess { msg = "اتحفظ (${it.optInt("count")} قاعدة). التطبيقات هتاخدها عند الفتح." }.onFailure { msg = it.message ?: "فشل" }
            }
        }) { Text(if (busy) "..." else "حفظ") }
        if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp)
    }
}

package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** إعلانات الأدمن + أعلام الميزات عن بعد + إرسال بلاغ مشكلة */
object RemoteCfg {
    fun flags(c: android.content.Context): Map<String, String> {
        val o = Api.raw(c, "/api/v1/app/flags", "GET", null).optJSONObject("flags") ?: return emptyMap()
        return o.keys().asSequence().associateWith { o.optString(it) }
    }
    fun announcements(c: android.content.Context): List<Pair<String, String>> {
        val a = Api.raw(c, "/api/v1/app/announcements", "GET", null).optJSONArray("items") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).optString("title") to a.getJSONObject(it).optString("body") }
    }
    fun report(c: android.content.Context, text: String) {
        Api.raw(c, "/api/v1/app/bug-report", "POST", JSONObject().put("text", text).put("ver", BuildConfig.VERSION_NAME))
    }
}

@Composable
fun NewsAndReportCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var news by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var txt by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    if (Prefs.token(ctx) == null) return
    LaunchedEffect(Unit) { news = withContext(Dispatchers.IO) { runCatching { RemoteCfg.announcements(ctx) }.getOrDefault(emptyList()) } }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Text("📣 أخبار B Cash وبلاغ مشكلة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        if (news.isEmpty()) Text("مفيش إعلانات حاليًا", fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(top = 4.dp))
        news.take(3).forEach { (t, b) -> Text("• $t: $b", fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 4.dp)) }
        OutlinedTextField(txt, { txt = it }, label = { Text("اكتب المشكلة اللي واجهتك") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Button(onClick = {
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { RemoteCfg.report(ctx, txt) } }
                if (r.isSuccess) { txt = ""; msg = "وصل البلاغ، شكرًا" } else msg = "فشل: " + (r.exceptionOrNull()?.message ?: "")
            }
        }, enabled = txt.isNotBlank(), modifier = Modifier.padding(top = 6.dp)) { Text("ابعت البلاغ") }
        if (msg.isNotBlank()) Text(msg, fontSize = 12.sp, color = Th.ink)
    }
}

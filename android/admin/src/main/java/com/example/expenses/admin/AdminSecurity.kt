package com.example.expenses.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun AdminSecurityCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var role by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(false) }
    var mandatory by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var admins by remember { mutableStateOf<List<String>>(emptyList()) }
    var audit by remember { mutableStateOf<List<String>>(emptyList()) }
    var showAudit by remember { mutableStateOf(false) }
    var newEmail by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf("support") }
    var tick by remember { mutableStateOf(0) }
    fun run(f: () -> String) { scope.launch { msg = withContext(Dispatchers.IO) { runCatching(f).getOrElse { it.message ?: "خطأ" } }; tick++ } }
    LaunchedEffect(tick, showAudit) {
        withContext(Dispatchers.IO) {
            runCatching {
                val s = Api.raw(ctx, "/admin/2fa"); role = s.optString("role"); enabled = s.optBoolean("enabled"); mandatory = s.optBoolean("mandatory")
                if (role == "super") {
                    val a = Api.raw(ctx, "/admin/admins").optJSONArray("admins")
                    admins = (0 until (a?.length() ?: 0)).map { val o = a!!.getJSONObject(it); o.optString("email") + " | " + o.optString("role") + (if (o.optBoolean("totp_on")) " | 2FA" else "") + " | " + o.optString("id") }
                    if (showAudit) { val l = Api.raw(ctx, "/admin/audit?limit=40").optJSONArray("items"); audit = (0 until (l?.length() ?: 0)).map { val o = l!!.getJSONObject(it); o.optString("ts").take(16).replace('T', ' ') + " " + o.optString("admin_email").substringBefore('@') + " " + o.optString("method") + " " + o.optString("path").removePrefix("/api/v1/admin") + " " + o.optInt("status") } }
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp)) {
        Text("🔐 أمان الأدمن", fontWeight = FontWeight.Bold)
        Text("دورك: $role", fontSize = 12.sp, color = Color.Gray)
        Text(if (enabled) "التحقق بخطوتين: مفعّل" else "التحقق بخطوتين: مقفول", fontSize = 12.sp)
        if (!enabled && secret.isEmpty()) Button(onClick = { run { val r = Api.raw(ctx, "/admin/2fa/setup", "POST", JSONObject()); secret = r.optString("secret"); "ضيف المفتاح ده في تطبيق المصادقة (Google Authenticator مثلا) واكتب الرمز" } }) { Text("تفعيل 2FA") }
        if (secret.isNotEmpty()) {
            Text("المفتاح (نوع: وقت): $secret", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("الرمز من التطبيق") }, singleLine = true)
            Button(enabled = code.length == 6, onClick = { val c = code; run { Api.raw(ctx, "/admin/2fa/verify", "POST", JSONObject().put("code", c)); secret = ""; code = ""; "اتفعّل التحقق بخطوتين" } }) { Text("تأكيد") }
        }
        if (role == "super") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("2FA إجباري لكل الأدمن", Modifier.weight(1f), fontSize = 13.sp)
                Switch(mandatory, { v -> run { Api.raw(ctx, "/admin/settings/mandatory-2fa", "PUT", JSONObject().put("on", v)); if (v) "اتفعّل الإجباري" else "اتقفل الإجباري" } })
            }
            Text("لما يتفعّل، أي أدمن من غير 2FA مش هيقدر يستخدم اللوحة غير يفعّله. فعّل 2FA لنفسك الأول.", fontSize = 10.sp, color = Color.Gray)
            Text("الأدمن والأدوار (super=كل حاجة، support=الدعم والمستخدمين قراءة، finance=الاشتراكات والخطط):", fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            admins.forEach { l -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.substringBeforeLast(" | "), Modifier.weight(1f), fontSize = 11.sp)
                TextButton(onClick = { val id = l.substringAfterLast(" | "); run { Api.raw(ctx, "/admin/admins/$id", "DELETE"); "اتشال" } }) { Text("شيل", fontSize = 11.sp, color = Color(0xFFC62828)) }
            } }
            OutlinedTextField(newEmail, { newEmail = it }, label = { Text("إيميل مستخدم موجود") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("support", "finance", "super").forEach { r -> FilterChip(newRole == r, { newRole = r }, { Text(r, fontSize = 11.sp) }) }
                TextButton(enabled = newEmail.contains("@"), onClick = { val e = newEmail.trim(); run { Api.raw(ctx, "/admin/admins", "POST", JSONObject().put("email", e).put("role", newRole)); newEmail = ""; "اتضاف/اتعدّل" } }) { Text("إضافة") }
            }
            TextButton(onClick = { showAudit = !showAudit }) { Text(if (showAudit) "إخفاء سجل التدقيق" else "سجل التدقيق (آخر 40)") }
            if (showAudit) audit.forEach { Text(it, fontSize = 10.sp) }
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = Color(0xFF0E9A6B))
    }
}

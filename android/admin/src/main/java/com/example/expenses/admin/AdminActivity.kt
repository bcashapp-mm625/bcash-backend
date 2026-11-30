package com.example.expenses.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF3DDC97), surface = Color(0xFF0E1726), background = Color(0xFF0E1726), onSurface = Color.White, onBackground = Color.White, surfaceVariant = Color(0xFF1A2740), onSurfaceVariant = Color(0xFFB7C3D9), secondaryContainer = Color(0xFF1F3A57), onSecondaryContainer = Color.White, outline = Color(0xFF3A4C6B))) { Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1726)) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) { AdminRoot() } } } }
    }
}

@Composable
fun AdminRoot() {
    val ctx = LocalContext.current
    var ok by remember { mutableStateOf(Prefs.token(ctx) != null) }
    if (!ok) AdminLogin(onOk = { ok = true })
    else AdminHome(onLogout = { Api.logout(ctx); ok = false })
}

@Composable
fun AdminLogin(onOk: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(Prefs.email(ctx) ?: "") }
    var pass by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(Prefs.baseUrl(ctx)) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("B Cash Admin", style = MaterialTheme.typography.headlineMedium, color = Color(0xFF253555))
        Text("لوحة إدارة المستخدمين", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(email, { email = it }, label = { Text("البريد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text("كلمة المرور") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("رمز التحقق بخطوتين (لو مفعّل)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(server, { server = it }, label = { Text("عنوان الـ API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(enabled = !busy && email.isNotBlank() && pass.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true
            msg = ""
            Prefs.setBaseUrl(ctx, server)
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.login(ctx, email.trim(), pass, code) } }
                busy = false
                if (r.isSuccess) onOk() else msg = r.exceptionOrNull()?.message ?: "خطأ"
            }
        }) { Text(if (busy) "..." else "دخول") }
        if (msg.isNotEmpty()) Text(msg, color = Color(0xFFC62828))
    }
}

@Composable
fun Dashboard(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val users = remember { mutableStateListOf<U>() }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val reload: () -> Unit = {
        scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching { Api.users(ctx) } }
            busy = false
            r.onSuccess { list -> users.clear(); users.addAll(list) }
                .onFailure { msg = it.message ?: "خطأ" }
        }
    }
    var upd by remember { mutableStateOf<Api.Upd?>(null) }
    var nTitle by remember { mutableStateOf("") }
    var nBody by remember { mutableStateOf("") }
    var nTarget by remember { mutableStateOf<U?>(null) }
    var showNotify by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    LaunchedEffect(Unit) {
        reload()
        upd = withContext(Dispatchers.IO) { runCatching { Api.checkUpdate(ctx, BuildConfig.VERSION_CODE) }.getOrNull() }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("B Cash Admin", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF253555))
            TextButton(onClick = onLogout) { Text("خروج") }
        }
        upd?.let { u ->
            Card(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("في نسخة جديدة ${u.name}", color = Color(0xFF0E9A6B))
                    if (u.notes.isNotBlank()) Text(u.notes, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        msg = "بينزّل التحديث، وهيفتح التثبيت أول ما يخلص"
                        Updater.download(ctx, u.url, u.name) {
                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }) { Text("تحديث") }
                }
            }
        }
        Button(onClick = { nTarget = null; showNotify = true }, modifier = Modifier.fillMaxWidth()) { Text("إرسال إشعار لكل المستخدمين") }
        if (showNotify) {
            AlertDialog(
                onDismissRequest = { showNotify = false },
                title = { Text(if (nTarget == null) "إشعار لكل المستخدمين" else "إشعار إلى ${nTarget!!.email}") },
                text = { Column {
                    OutlinedTextField(nTitle, { nTitle = it }, label = { Text("العنوان") }, singleLine = true)
                    OutlinedTextField(nBody, { nBody = it }, label = { Text("النص") })
                } },
                confirmButton = { TextButton(enabled = nTitle.isNotBlank(), onClick = {
                    showNotify = false
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Api.adminNotify(ctx, nTitle.trim(), nBody.trim(), nTarget?.id) } }
                        msg = if (r.isSuccess) "تم إرسال الإشعار" else (r.exceptionOrNull()?.message ?: "خطأ")
                        if (r.isSuccess) { nTitle = ""; nBody = "" }
                    }
                }) { Text("إرسال") } },
                dismissButton = { TextButton(onClick = { showNotify = false }) { Text("إلغاء") } }
            )
        }
        detail?.let { d ->
            var subs by remember(d) { mutableStateOf(d.u.subs) }
            var old by remember(d) { mutableStateOf(d.u.old) }
            AlertDialog(
                onDismissRequest = { detail = null; reload() },
                title = { Text(d.u.email) },
                text = {
                    androidx.compose.foundation.lazy.LazyColumn {
                        item {
                            Text("دخل ${"%.2f".format(d.u.income)} | صرف ${"%.2f".format(d.u.expense)} | عمليات ${d.u.count}", style = MaterialTheme.typography.bodySmall)
                            Text("اتسجل: ${d.created.take(10)}", style = MaterialTheme.typography.bodySmall)
                            Text(d.profile, style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = subs, onCheckedChange = { v -> subs = v; scope.launch { withContext(Dispatchers.IO) { runCatching { Api.setFlags(ctx, d.u.id, v, null) } } } })
                                Spacer(Modifier.width(8.dp)); Text("قسم الاشتراكات")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = old, onCheckedChange = { v -> old = v; scope.launch { withContext(Dispatchers.IO) { runCatching { Api.setFlags(ctx, d.u.id, null, v) } } } })
                                Spacer(Modifier.width(8.dp)); Text("السماح برسائل ما قبل التثبيت")
                            }
                            Text("الأرقام المضافة (${d.devices.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            if (d.devices.isEmpty()) Text("مفيش أرقام لسه", style = MaterialTheme.typography.bodySmall)
                        }
                        items(d.devices) { v ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("${v.label} · ${v.phone.ifBlank { "بدون رقم" }}")
                                    Text("${v.platform} | عمليات ${v.count} | دخل ${"%.0f".format(v.income)} | صرف ${"%.0f".format(v.expense)}", style = MaterialTheme.typography.bodySmall)
                                    Text("آخر ظهور: ${v.lastSeen.take(16).replace('T', ' ')}", style = MaterialTheme.typography.bodySmall)
                                    if (v.balances.isNotBlank()) Text(v.balances, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { detail = null; reload() }) { Text("إغلاق") } }
            )
        }
        AdminToolsCard(onLogout)
        Text("المستخدمين: ${users.size}   |   المحظورين: ${users.count { it.blocked }}   |   العمليات: ${users.sumOf { it.count }}")
        TextButton(enabled = !busy, onClick = { reload() }) { Text(if (busy) "..." else "تحديث") }
        if (msg.isNotEmpty()) Text(msg, color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall)
        var uq by remember { mutableStateOf("") }
        var uf by remember { mutableStateOf(0) }
        val shown = users.filter { u -> (uq.isBlank() || u.email.contains(uq.trim(), true)) && when (uf) { 1 -> u.blocked; 2 -> u.subs && !u.blocked; 3 -> u.count == 0; else -> true } }
        OutlinedTextField(uq, { uq = it }, label = { Text("بحث بالإيميل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("الكل", "محظور", "مشترك", "بدون عمليات").forEachIndexed { i, t -> FilterChip(selected = uf == i, onClick = { uf = i }, label = { Text(t, style = MaterialTheme.typography.labelSmall) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("المعروض ${shown.size}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(enabled = shown.isNotEmpty(), onClick = {
                val csv = StringBuilder("email,income,expense,count,blocked,subscribed\n")
                shown.forEach { u -> csv.append(u.email.replace(",", " ")).append(',').append(u.income).append(',').append(u.expense).append(',').append(u.count).append(',').append(u.blocked).append(',').append(u.subs).append('\n') }
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, "B Cash users").putExtra(android.content.Intent.EXTRA_TEXT, csv.toString())
                runCatching { ctx.startActivity(android.content.Intent.createChooser(i, "تصدير المستخدمين CSV").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("📤 تصدير CSV") }
        }
        Divider(Modifier.padding(vertical = 8.dp))
        LazyColumn {
            items(shown, key = { it.id }) { u ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.email)
                            Text("دخل ${"%.0f".format(u.income)} | صرف ${"%.0f".format(u.expense)} | عمليات ${u.count}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { scope.launch { val r = withContext(Dispatchers.IO) { runCatching { Api.detail(ctx, u.id) } }; r.onSuccess { detail = it }.onFailure { msg = it.message ?: "خطأ" } } }) { Text("تفاصيل") }
                        TextButton(onClick = { nTarget = u; showNotify = true }) { Text("إشعار") }
                        Text(if (u.blocked) "محظور" else "نشط")
                        Switch(checked = !u.blocked, onCheckedChange = { on ->
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { runCatching { Api.setBlocked(ctx, u.id, !on) } }
                                if (r.isSuccess) {
                                    val i = users.indexOfFirst { it.id == u.id }
                                    if (i >= 0) users[i] = users[i].copy(blocked = !on)
                                } else msg = r.exceptionOrNull()?.message ?: "خطأ"
                            }
                        })
                    }
                }
            }
        }
    }
}

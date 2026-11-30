package com.example.expenses.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CARD2 = Color(0xFF1A2740)
private val MINT2 = Color(0xFF3DDC97)
private val MUTED2 = Color(0xFFB7C3D9)

@Composable
fun SupportTab() {
    val ctx = LocalContext.current
    var threads by remember { mutableStateOf<List<Api.Thread>>(emptyList()) }
    var open by remember { mutableStateOf<Api.Thread?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(open) {
        while (true) {
            runCatching { withContext(Dispatchers.IO) { Api.threads(ctx) } }.onSuccess { threads = it; err = "" }.onFailure { err = it.message ?: "خطأ" }
            delay(5000)
        }
    }
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("رسائل الدعم", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp); Spacer(Modifier.width(8.dp)); AInfo("رسائل الدعم", "رسائل المستخدمين لفريق الدعم. افتح الرسالة واكتب ردك، والرد بيوصل للمستخدم.") }
        if (err.isNotBlank()) Text(err, color = Color(0xFFFF6B6B), fontSize = 12.sp)
        if (threads.isEmpty()) Text("مفيش رسائل لسه.", color = MUTED2, modifier = Modifier.padding(top = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(threads, key = { it.id }) { t ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CARD2).clickable { open = t }.padding(12.dp)) {
                    Text(t.name.ifBlank { t.email }, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text((if (t.fromAdmin) "أنت: " else "") + t.last, color = if (t.fromAdmin) MUTED2 else MINT2, fontSize = 12.sp, maxLines = 1)
                    Text(t.lastAt.take(16).replace('T', ' '), color = MUTED2, fontSize = 10.sp)
                }
            }
        }
    }
    open?.let { AdminChat(it) { open = null } }
}

@Composable
fun AdminChat(t: Api.Thread, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Api.Msg>() }
    var text by remember { mutableStateOf("") }
    val ls = rememberLazyListState()
    LaunchedEffect(t.id) {
        while (true) {
            val last = msgs.maxOfOrNull { it.id } ?: 0L
            val r = withContext(Dispatchers.IO) { runCatching { Api.msgs(ctx, t.id, last, true) } }
            r.onSuccess { l -> l.filter { n -> msgs.none { it.id == n.id } }.forEach { msgs.add(it) } }
            r.onFailure { delay(3000) }
        }
    }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) ls.animateScrollToItem(msgs.size - 1) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Column(Modifier.fillMaxSize().background(Color(0xFF0E1726))) {
                Row(Modifier.fillMaxWidth().background(CARD2).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name.ifBlank { t.email }, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClose) { Text("إغلاق") }
                }
                LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = ls, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                    items(msgs, key = { it.id }) { m ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromAdmin) Arrangement.Start else Arrangement.End) {
                            Text(m.body, Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).background(if (m.fromAdmin) Color(0xFF14573F) else CARD2).padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().background(CARD2).padding(8.dp).navigationBarsPadding().imePadding(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("اكتب ردك...") }, shape = RoundedCornerShape(24.dp), maxLines = 3)
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val b = text.trim(); if (b.isEmpty()) return@Button
                        text = ""
                        scope.launch { withContext(Dispatchers.IO) { runCatching { Api.sendMsg(ctx, t.id, b) } } }
                    }, shape = RoundedCornerShape(24.dp)) { Text("إرسال") }
                }
            }
        }
    }
}

@Composable
fun VersionsCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var vs by remember { mutableStateOf<List<Api.Ver>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) { runCatching { withContext(Dispatchers.IO) { Api.versions(ctx) } }.onSuccess { vs = it } }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(CARD2).padding(14.dp)) {
        Text("سجل النسخ المنشورة", color = Color.White, fontWeight = FontWeight.Bold)
        if (vs.isEmpty()) Text("مفيش نسخ مسجلة بعد (بتتسجل من أول نسخة تتنشر بعد التحديث ده).", color = MUTED2, fontSize = 11.sp)
        vs.forEach { v ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${if (v.app == "admin") "أدمن" else "مستخدم"} ${v.name} (${v.code})", color = Color.White, fontSize = 13.sp)
                    Text(v.at.take(16).replace('T', ' ') + " · " + v.notes, color = MUTED2, fontSize = 10.sp, maxLines = 1)
                }
                TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.deleteVersion(ctx, v.id) } }; tick++ } }) { Text("حذف", color = Color(0xFFFF6B6B)) }
            }
        }
    }
}

@Composable
fun FeaturesCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var gated by remember { mutableStateOf(setOf<String>()) }
    var limit by remember { mutableStateOf("0") }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { runCatching { withContext(Dispatchers.IO) { Api.features(ctx) } }.onSuccess { gated = it.first; limit = it.second.toString() } }
    val all = listOf("stats" to "الإحصائيات", "subs" to "الاشتراكات المكتشفة", "support" to "الدعم الفني", "export" to "تصدير CSV")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CARD2).padding(14.dp)) {
        Text("مميزات الاشتراك", color = Color.White, fontWeight = FontWeight.Bold)
        Text("اختار المميزات اللي محتاجة اشتراك (بتشتغل لما الاشتراكات تكون مفعّلة).", color = MUTED2, fontSize = 11.sp)
        all.forEach { (k, n) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = k in gated, onCheckedChange = { on -> gated = if (on) gated + k else gated - k })
                Spacer(Modifier.width(8.dp)); Text(n, color = Color.White, fontSize = 13.sp)
            }
        }
        OutlinedTextField(limit, { limit = it.filter(Char::isDigit).take(4) }, label = { Text("أقصى عدد أرقام لغير المشترك (0 = بلا حد)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.setFeatures(ctx, gated, limit.toIntOrNull() ?: 0) } }
                status = if (r.isSuccess) "تم الحفظ" else (r.exceptionOrNull()?.message ?: "خطأ")
            }
        }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("حفظ") }
        if (status.isNotBlank()) Text(status, color = MINT2, fontSize = 12.sp)
    }
}


@Composable
fun ApkUploadCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<java.io.File?>(null) }
    var info by remember { mutableStateOf<ApkInfo?>(null) }
    var notes by remember { mutableStateOf("") }
    var published by remember { mutableStateOf(-1) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = "بقرأ الملف..."
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val f = java.io.File(ctx.cacheDir, "upload.apk"); if (f.exists()) f.delete()
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                val i = ApkTools.inspect(ctx, f)
                published = if (i.app.isNotEmpty()) runCatching { Api.publishedCode(ctx, i.app) }.getOrDefault(-1) else -1
                f to i
            } }
            r.onSuccess { (f, i) -> file = f; info = i; status = if (i.error != null) i.error else "" }
             .onFailure { status = "مقدرتش أقرأ الملف: " + (it.message ?: "") }
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(CARD2).padding(14.dp)) {
        Text("رفع نسخة APK جديدة", color = Color.White, fontWeight = FontWeight.Bold)
        Text("اختار ملف APK من الموبايل. بتأكد إنه تطبيق B Cash بنفس المفتاح قبل ما يتنشر، وبعدها المستخدمين بيتحدثوا منه.", color = MUTED2, fontSize = 11.sp)
        Button(enabled = !busy, onClick = { pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) }, modifier = Modifier.padding(top = 8.dp)) { Text("اختيار ملف APK") }
        val i = info
        if (i != null && i.error == null) {
            Text("${if (i.app == "admin") "تطبيق الأدمن" else "تطبيق المستخدم"} · نسخة ${i.versionName} (${i.versionCode}) · %.1f MB".format(i.size / 1048576.0), color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text(if (i.signedSame) "✔ نفس مفتاح التوقيع" else "⚠ مفتاح التوقيع مختلف (مش هيتحدّث فوق النسخة الحالية)", color = if (i.signedSame) MINT2 else Color(0xFFFFC857), fontSize = 11.sp)
            Text("SHA-256: " + i.sha.take(16) + "…" + i.sha.takeLast(8), color = MUTED2, fontSize = 10.sp)
            val older = published >= 0 && i.versionCode <= published
            if (published >= 0) Text(if (older) "⚠ رقم النسخة (${i.versionCode}) مش أكبر من المنشور حاليا ($published). مش هتتنشر." else "✔ رقم النسخة أكبر من المنشور ($published)", color = if (older) Color(0xFFFFB4B4) else MINT2, fontSize = 12.sp)
            else Text("مقدرتش أتأكد من رقم النسخة المنشورة حاليا.", color = MUTED2, fontSize = 12.sp)
            OutlinedTextField(notes, { notes = it }, label = { Text("ملاحظات النسخة") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), singleLine = true)
            Button(enabled = !busy && i.signedSame && published >= 0 && i.versionCode > published, modifier = Modifier.padding(top = 6.dp), onClick = {
                val f = file ?: return@Button
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching {
                        val chunk = 3 * 1024 * 1024
                        val parts = ((f.length() + chunk - 1) / chunk).toInt()
                        f.inputStream().use { ins ->
                            for (p in 0 until parts) {
                                val buf = ByteArray(minOf(chunk.toLong(), f.length() - p.toLong() * chunk).toInt())
                                var off = 0; while (off < buf.size) { val n = ins.read(buf, off, buf.size - off); if (n < 0) break; off += n }
                                withContext(Dispatchers.Main) { status = "برفع الجزء ${p + 1} من $parts..." }
                                Api.uploadPart(ctx, i.app, p, parts, buf)
                            }
                        }
                        Api.putVersion(ctx, i.app, i.versionCode, i.versionName, Prefs.baseUrl(ctx).trimEnd('/') + "/api/v1/app/apk/" + i.app, notes.ifBlank { "نسخة ${i.versionName}" })
                    } }
                    busy = false
                    status = if (r.isSuccess) "✔ اترفعت ونُشرت نسخة ${i.versionName}" else "فشل: " + (r.exceptionOrNull()?.message ?: "")
                    if (r.isSuccess) { info = null; file = null; notes = "" }
                }
            }) { Text("رفع ونشر") }
        }
        if (status.isNotBlank()) Text(status, color = if (status.startsWith("✔")) MINT2 else MUTED2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

data class ApkInfo(val app: String, val versionName: String, val versionCode: Int, val size: Long, val signedSame: Boolean, val error: String? = null, val sha: String = "")

object ApkTools {
    fun inspect(c: android.content.Context, f: java.io.File): ApkInfo {
        val pm = c.packageManager
        val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        val pi = pm.getPackageArchiveInfo(f.absolutePath, flags) ?: return ApkInfo("", "", 0, f.length(), false, "الملف مش APK صالح")
        val app = when (pi.packageName) { "com.bcash.app" -> "user"; "com.bcash.admin" -> "admin"; else -> return ApkInfo("", "", 0, f.length(), false, "الملف ده مش تطبيق B Cash (${pi.packageName})") }
        val mine = pm.getPackageInfo(c.packageName, flags).signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet() ?: emptySet()
        val theirs = pi.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet() ?: emptySet()
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return ApkInfo(app, pi.versionName ?: "", pi.longVersionCode.toInt(), f.length(), mine.isNotEmpty() && mine == theirs, null, md.digest().joinToString("") { "%02x".format(it) })
    }
}

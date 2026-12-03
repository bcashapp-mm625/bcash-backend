package com.example.expenses.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

/** "vip, beta" أو بفاصلة عربية أو سطر جديد -> قايمة وسوم من غير # ولا تكرار. السيرفر بيعمل نفس التنضيف. */
internal fun parseTags(raw: String): List<String> =
    raw.split(',', '،', '\n').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinctBy { it }.take(12)

/** المستخدم بيظهر لو البحث (إيميل) بيطابقه، ولو فيه وسم مختار لازم يكون عنده الوسم ده. */
internal fun matchesUser(email: String, tags: List<String>, q: String, tag: String): Boolean =
    (q.isBlank() || email.contains(q.trim(), true) || tags.any { it.contains(q.trim().removePrefix("#"), true) }) && (tag.isEmpty() || tags.any { it.equals(tag, true) })

/** الوسم بيتكتب إنجليزي جوه جملة عربية، فبنعزله LTR عشان الـ # يفضل قبل الكلمة مش بعدها. */
internal fun tagLabel(t: String) = "\u2066#$t\u2069"

internal fun allTags(map: Map<String, List<String>>): List<String> =
    map.values.flatten().groupingBy { it.lowercase() }.eachCount().entries.sortedByDescending { it.value }.map { e -> map.values.flatten().first { it.lowercase() == e.key } }.take(15)

@Composable
internal fun TagFilterRow(tags: List<String>, selected: String, onPick: (String) -> Unit) {
    if (tags.isEmpty()) return
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { t -> FilterChip(selected = selected.equals(t, true), onClick = { onPick(if (selected.equals(t, true)) "" else t) }, label = { Text(tagLabel(t), fontSize = 11.sp) }) }
    }
}

@Composable
internal fun UserNotesCard(tags0: String, note0: String, status: String, onSave: (List<String>, String) -> Unit) {
    var tags by remember(tags0) { mutableStateOf(tags0) }
    var note by remember(note0) { mutableStateOf(note0) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF223454)).padding(10.dp)) {
        Text("📝 ملاحظات داخلية (الأدمن بس)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
        OutlinedTextField(tags, { tags = it }, label = { Text("وسوم (VIP, beta)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        OutlinedTextField(note, { note = it }, label = { Text("ملاحظة") }, minLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = { onSave(parseTags(tags), note.trim()) }) { Text("💾 حفظ") }
            if (status.isNotBlank()) Text(status, fontSize = 11.sp, color = Color(0xFF3DDC97))
        }
        Text("المستخدم مبيشوفهاش، وكل حفظ بيتسجل في سجل الأدمن.", fontSize = 10.sp, color = Color(0xFFB7C3D9))
    }
}

@Composable
internal fun UserNotesHost(userId: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tags by remember(userId) { mutableStateOf("") }
    var note by remember(userId) { mutableStateOf("") }
    var status by remember(userId) { mutableStateOf("") }
    var loaded by remember(userId) { mutableStateOf(false) }
    LaunchedEffect(userId) {
        withContext(Dispatchers.IO) { runCatching { Api.userNotes(ctx, userId) } }
            .onSuccess { tags = it.first.joinToString(", "); note = it.second; loaded = true }
            .onFailure { status = "مش قادر أحمّل الملاحظات: " + (it.message ?: "") }
    }
    if (loaded) UserNotesCard(tags, note, status) { t, n ->
        scope.launch {
            status = "..."
            withContext(Dispatchers.IO) { runCatching { Api.saveUserNotes(ctx, userId, t, n) } }
                .onSuccess { status = "اتحفظ" }.onFailure { status = it.message ?: "خطأ" }
        }
    } else if (status.isNotBlank()) Text(status, fontSize = 11.sp, color = Color(0xFFB7C3D9))
}

/** بيحفظ CSV في مجلد التطبيق وبيفتح مشاركة. الملف فيه إيميلات المستخدمين، فمبيتبعتش لأي مكان غير اللي الأدمن يختاره. */
internal fun shareUsersCsv(c: android.content.Context, csv: String) {
    if (csv.isBlank()) throw Api.Err("الملف فاضي")
    val dir = java.io.File(c.getExternalFilesDir(null), "Download").also { it.mkdirs() }
    val f = java.io.File(dir, "bcash-users.csv"); f.writeText(csv)
    val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", f)
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/csv").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    c.startActivity(android.content.Intent.createChooser(i, "تصدير المستخدمين").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

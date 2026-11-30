package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

/** إدارة كل الأرقام: إضافة / تعديل / حذف */
@Composable
fun NumbersDialog(onClose: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Api.Dev>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<Api.Dev?>(null) }   // null + adding=true => إضافة
    var adding by remember { mutableStateOf(false) }
    var delAsk by remember { mutableStateOf<Api.Dev?>(null) }
    var pairing by remember { mutableStateOf(false) }
    if (pairing) PairDialog { pairing=false }
    var label by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    LaunchedEffect(tick) { runCatching { withContext(Dispatchers.IO) { Api.devices(ctx) } }.onSuccess { list = it; msg = "" }.onFailure { msg = "مفيش اتصال بالسيرفر" } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("أرقامي (${list.size})") },
        text = {
            Column {
                if (msg.isNotBlank()) Text(msg, color = Th.c(0xFFE5484D), fontSize = 12.sp)
                if (list.isEmpty() && msg.isBlank()) Text("مفيش أرقام لسه. اضغط إضافة رقم.", fontSize = 12.sp)
                LazyColumn(Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list, key = { it.id }) { d ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Th.c(0xFFF1F6F4)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.phone.ifBlank { "بدون رقم" }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(d.label + (if (d.id == Prefs.deviceId(ctx)) " · الموبايل ده" else ""), fontSize = 11.sp, color = Color(0xFF6B8580))
                            }
                            TextButton(enabled = d.id == Prefs.deviceId(ctx), onClick = { edit = d; adding = false; label = d.label; phone = d.phone }) { Text("تعديل") }
                            TextButton(onClick = { delAsk = d }) { Text("حذف", color = Th.c(0xFFE5484D)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { pairing=true }) { Text("ربط جهاز · أكواد التحقق") } },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق") } }
    )
    if (adding || edit != null) AlertDialog(
        onDismissRequest = { adding = false; edit = null },
        title = { Text(if (edit != null) "تعديل بيانات غير موثقة" else "إضافة رقم") },
        text = { Column {
            OutlinedTextField(label, { label = it }, label = { Text("الاسم (مثال: فودافون كاش)") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, label = { Text("الرقم (مثال 01012345678)") }, singleLine = true)
        } },
        confirmButton = { TextButton(enabled = phone.filter { it.isDigit() }.length >= 8, onClick = {
            val old = edit; val l = label.trim().ifBlank { "رقم" }; val p = phone.trim()
            val lim = Paywall.numLimit(ctx)
            if (old == null && lim > 0 && list.size >= lim) { adding = false; msg = Paywall.limitMsg(ctx); return@TextButton }
            adding = false; edit = null
            scope.launch {
                val r = withContext(Dispatchers.IO) {
                    runCatching {
                        if (old != null && old.id == Prefs.deviceId(ctx)) Api.registerDevice(ctx, l, p) else Api.addNumber(ctx, l, p)
                        if (old != null && !(old.phone == p && old.label == l)) Api.deleteDevice(ctx, old.id)
                    }
                }
                msg = if (r.isSuccess) "" else "فشل: " + (r.exceptionOrNull()?.message ?: "")
                tick++; onChanged()
            }
        }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { adding = false; edit = null }) { Text("إلغاء") } }
    )
    delAsk?.let { d -> AlertDialog(
        onDismissRequest = { delAsk = null },
        title = { Text("حذف ${d.phone}؟") },
        text = { Text("الرقم هيتشال من حسابك. عملياته المسجلة على السيرفر مش هتتمسح.", fontSize = 12.sp) },
        confirmButton = { TextButton(onClick = {
            delAsk = null
            scope.launch { withContext(Dispatchers.IO) { runCatching { Api.deleteDevice(ctx, d.id) } }; tick++; onChanged() }
        }) { Text("حذف", color = Th.c(0xFFE5484D)) } },
        dismissButton = { TextButton(onClick = { delAsk = null }) { Text("إلغاء") } }
    ) }
}

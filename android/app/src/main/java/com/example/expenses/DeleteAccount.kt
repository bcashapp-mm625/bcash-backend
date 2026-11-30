package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** حذف الحساب وكل بياناته على السيرفر + مسح العمليات المحلية. لا رجوع فيه. */
@Composable
fun DeleteAccountCard(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var em by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFFDEBEC)).padding(14.dp)) {
        Text("🗑 حذف حسابي وكل بياناتي", fontWeight = FontWeight.Bold, color = Color(0xFFE5484D))
        Text("بيمسح الحساب والأجهزة والرسائل من السيرفر ويمسح العمليات من الموبايل. مفيش رجوع.", fontSize = 10.sp, color = Th.muted)
        TextButton(onClick = { open = true; err = "" }) { Text("حذف الحساب", color = Color(0xFFE5484D)) }
    }
    if (open) AlertDialog(onDismissRequest = { if (!busy) open = false }, title = { Text("تأكيد حذف الحساب") },
        text = { Column {
            Text("اكتب كلمة السر للتأكيد. لو دخلت بجوجل ومفيش كلمة سر، اكتب إيميلك بالكامل.", fontSize = 12.sp)
            OutlinedTextField(pw, { pw = it }, label = { Text("كلمة السر") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(em, { em = it }, label = { Text("الإيميل (لحساب جوجل بس)") }, singleLine = true)
            if (err.isNotEmpty()) Text(err, color = Color(0xFFE5484D), fontSize = 12.sp)
        } },
        confirmButton = { TextButton(enabled = !busy && (pw.isNotBlank() || em.isNotBlank()), onClick = {
            busy = true; err = ""
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.deleteAccount(ctx, pw, em) } }
                if (r.isSuccess) {
                    withContext(Dispatchers.IO) { runCatching { AppDb.get(ctx).dao().deleteAll() } }
                    Api.logout(ctx); Prefs.setLocal(ctx, false); busy = false; open = false; onLogout()
                } else { busy = false; err = r.exceptionOrNull()?.message ?: "حصل خطأ" }
            }
        }) { Text("احذف نهائيا", color = Color(0xFFE5484D)) } },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("إلغاء") } })
}

/** تسجيل خروج من كل الأجهزة التانية (الجهاز ده بيفضل داخل بجلسة جديدة). */
@Composable
fun LogoutAllCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("📱 خروج من كل الأجهزة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink); Spacer(Modifier.width(8.dp))
            InfoDot("خروج من كل الأجهزة", "بيبطّل كل الجلسات القديمة لحسابك على أي موبايل تاني. الموبايل ده بيفضل داخل. مفيد لو فقدت موبايل أو شكيت إن حد دخل حسابك.")
        }
        TextButton(enabled = !busy, onClick = {
            busy = true; msg = ""
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.logoutAll(ctx) } }
                busy = false
                msg = if (r.isSuccess) "تم. الأجهزة التانية اتفصلت." else (r.exceptionOrNull()?.message ?: "حصل خطأ")
            }
        }) { Text(if (busy) "..." else "اخرج من كل الأجهزة التانية") }
        if (msg.isNotEmpty()) Text(msg, fontSize = 12.sp, color = Th.muted)
    }
}

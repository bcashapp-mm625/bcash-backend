package com.example.expenses.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

fun strongPassword(p: String): Boolean = p.length >= 12 && p.any { it.isLowerCase() } && p.any { it.isUpperCase() } && p.any { it.isDigit() } && p.any { !it.isLetterOrDigit() }

@Composable
fun AccountTab(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cur by remember { mutableStateOf("") }
    var np by remember { mutableStateOf("") }
    var np2 by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("تغيير بيانات دخول الأدمن", fontSize = 16.sp)
        Text("لازم كلمة المرور الحالية. الباسورد الجديد 12 حرف على الأقل فيه كبير وصغير ورقم ورمز. بعد التغيير هتسجل دخول من جديد.", fontSize = 12.sp)
        OutlinedTextField(cur, { cur = it }, label = { Text("كلمة المرور الحالية") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(np, { np = it }, label = { Text("كلمة المرور الجديدة (اختياري)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(np2, { np2 = it }, label = { Text("أكد كلمة المرور الجديدة") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(email, { email = it }, label = { Text("إيميل جديد (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy && cur.isNotEmpty() && (np.isNotEmpty() || email.isNotBlank()), onClick = {
            if (np.isNotEmpty() && np != np2) { msg = "التأكيد مش مطابق"; return@Button }
            if (np.isNotEmpty() && !strongPassword(np)) { msg = "الباسورد ضعيف: 12 حرف على الأقل + كبير + صغير + رقم + رمز"; return@Button }
            busy = true; msg = ""
            scope.launch {
                val b = JSONObject().put("current_password", cur)
                if (np.isNotEmpty()) b.put("new_password", np)
                if (email.isNotBlank()) b.put("new_email", email.trim())
                val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/account", "POST", b) } }
                busy = false
                r.onSuccess { msg = "تم التغيير. سجّل دخول من جديد."; Api.logout(ctx); onLogout() }
                 .onFailure { msg = it.message ?: "فشل" }
            }
        }) { Text(if (busy) "..." else "حفظ") }
        if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp)
    }
}

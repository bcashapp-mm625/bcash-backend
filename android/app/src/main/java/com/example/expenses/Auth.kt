package com.example.expenses


import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val WEB_CLIENT_ID = "73802983175-huocmj9iek9jrlf4i2e7q6b95dlf430h.apps.googleusercontent.com"

private suspend fun googleToken(ctx: Context): String {
    val act = ctx as? Activity ?: throw Exception("مش قادر أفتح تسجيل جوجل")
    val req = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()).build()
    val res = CredentialManager.create(act).getCredential(act, req)
    val cred = res.credential
    if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        return GoogleIdTokenCredential.createFrom(cred.data).idToken
    throw Exception("تسجيل جوجل فشل")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(Prefs.email(ctx) ?: "") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val green = Color(0xFF0E9A6B)
    val kb = { t: KeyboardType -> KeyboardOptions(keyboardType = t) }

    fun run(block: suspend () -> Unit) {
        busy = true; msg = ""
        scope.launch {
            val r = runCatching { block() }
            busy = false
            if (r.isSuccess) onDone() else msg = r.exceptionOrNull()?.message ?: "تعذر الاتصال بالسيرفر"
        }
    }

    Column(Modifier.fillMaxSize().background(Th.c(0xFFF3F7F5)).verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF0B7A55), Color(0xFF0E9A6B), Color(0xFF16C08A))))
                .padding(top = 56.dp, bottom = 56.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.bcash_logo), contentDescription = "B Cash", modifier = Modifier.size(96.dp))
            Spacer(Modifier.height(8.dp))
            Text("مصاريفك من رسايل المحفظة، أوتوماتيك", color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
        }
        Column(
            Modifier.padding(horizontal = 18.dp).offset(y = (-28).dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Th.card).padding(20.dp)
        ) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.c(0xFFEAF2EE)).padding(4.dp)) {
                listOf(false to "دخول", true to "حساب جديد").forEach { (r, t) ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (register == r) green else Color.Transparent)
                            .let { m -> m }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(onClick = { register = r; msg = "" }, modifier = Modifier.fillMaxWidth()) {
                            Text(t, color = if (register == r) Color.White else Th.c(0xFF3D5A4E), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (register) {
                OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(username, { username = it.filter { c -> c.isLetterOrDigit() && c.code < 128 || c == '_' || c == '.' } },
                    label = { Text("اسم المستخدم (إنجليزي)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(email, { email = it }, label = { Text(if (register) "البريد الإلكتروني" else "البريد أو اسم المستخدم أو الموبايل") }, singleLine = true,
                keyboardOptions = kb(KeyboardType.Email), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            if (register) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(phone, { phone = it }, label = { Text("رقم الموبايل") }, singleLine = true, keyboardOptions = kb(KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(pass, { pass = it }, label = { Text("كلمة المرور (6 أحرف على الأقل)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            if (msg.isNotEmpty()) Text(msg, color = Color(0xFFC62828), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(14.dp))
            val ok = email.isNotBlank() && pass.length >= 6 && (!register || (name.isNotBlank() && username.length >= 3 && phone.length >= 8))
            Button(
                enabled = !busy && ok, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = green),
                onClick = {
                    run {
                        withContext(Dispatchers.IO) {
                            if (register) Api.register(ctx, email.trim(), pass, name.trim(), username.trim(), phone.trim()) else Api.login(ctx, email.trim(), pass)
                        }
                    }
                }
            ) { Text(if (busy) "..." else if (register) "إنشاء الحساب" else "دخول", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f)); Text("  أو  ", color = Color.Gray, fontSize = 12.sp); HorizontalDivider(Modifier.weight(1f))
            }
            OutlinedButton(
                enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                onClick = { run { val t = googleToken(ctx); withContext(Dispatchers.IO) { Api.googleLogin(ctx, t) } } }
            ) {
                Text("G", color = Color(0xFF4285F4), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(Modifier.width(10.dp))
                Text("المتابعة بحساب Google", color = Color(0xFF1F2937), fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = { Prefs.setLocal(ctx, true); onDone() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("استخدام التطبيق بدون حساب", color = Color.Gray, fontSize = 12.sp)
            }
        }
    }
}

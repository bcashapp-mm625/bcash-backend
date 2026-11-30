package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** تشفير بسيط: PBKDF2 + AES-GCM. الملف = salt(16) + iv(12) + ciphertext */
object Crypto {
    private fun key(pass: String, salt: ByteArray, iter: Int = 120_000): SecretKeySpec {
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pass.toCharArray(), salt, iter, 256)).encoded
        return SecretKeySpec(k, "AES")
    }
    fun encrypt(data: ByteArray, pass: String): ByteArray {
        val r = SecureRandom(); val salt = ByteArray(16).also { r.nextBytes(it) }; val iv = ByteArray(12).also { r.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        return salt + iv + c.doFinal(data)
    }
    /** بيرجع null لو الباسورد غلط أو الملف تالف */
    fun decrypt(blob: ByteArray, pass: String): ByteArray? = runCatching {
        if (blob.size < 45) return null
        val salt = blob.copyOfRange(0, 16); val iv = blob.copyOfRange(16, 28)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        c.doFinal(blob, 28, blob.size - 28)
    }.getOrNull()
    fun hashPin(pin: String, salt: ByteArray): String = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded.joinToString("") { "%02x".format(it) }
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

object AppLock {
    val locked = mutableStateOf(false)
    val hide = mutableStateOf(false)
    private var lastBg = 0L
    private fun sp(c: Context) = c.getSharedPreferences("bcash_sec", Context.MODE_PRIVATE)
    fun hasPin(c: Context) = sp(c).getString("pin", null) != null
    fun autoSec(c: Context) = sp(c).getInt("auto", 60)
    fun setAuto(c: Context, s: Int) { sp(c).edit().putInt("auto", s).apply() }
    fun shotsBlocked(c: Context) = sp(c).getBoolean("noshot", false)
    fun setShots(c: Context, v: Boolean) { sp(c).edit().putBoolean("noshot", v).apply() }
    fun loadHide(c: Context) { hide.value = sp(c).getBoolean("hide", false) }
    fun setHide(c: Context, v: Boolean) { hide.value = v; sp(c).edit().putBoolean("hide", v).apply() }
    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(c).edit().putString("pin", Crypto.hex(salt) + ":" + Crypto.hashPin(pin, salt)).putInt("fails", 0).apply()
    }
    fun clearPin(c: Context) { sp(c).edit().remove("pin").apply(); locked.value = false }
    fun check(c: Context, pin: String): Boolean {
        val s = sp(c).getString("pin", null) ?: return true
        val (h, hs) = s.split(":").let { it[0] to it[1] }
        val ok = Crypto.hashPin(pin, Crypto.unhex(h)) == hs
        if (ok) { sp(c).edit().putInt("fails", 0).apply(); locked.value = false } else sp(c).edit().putInt("fails", sp(c).getInt("fails", 0) + 1).apply()
        return ok
    }
    fun fails(c: Context) = sp(c).getInt("fails", 0)
    fun onStart(c: Context, cold: Boolean) { loadHide(c); if (hasPin(c) && (cold || (lastBg > 0 && System.currentTimeMillis() - lastBg >= autoSec(c) * 1000L))) locked.value = true }
    fun onStop() { lastBg = System.currentTimeMillis() }
    fun mask(c: Boolean, s: String) = if (c) "••••" else s
}

@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    var f by remember { mutableStateOf(AppLock.fails(ctx)) }
    Column(Modifier.fillMaxSize().background(Color(0xFF0B3D33)).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("B Cash", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp)); Text("اكتب الرقم السري", color = Color.White)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(8); err = false }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), isError = err)
        if (err) Text("الرقم غلط" + if (f >= 5) " (محاولات كتير، استنى شوية)" else "", color = Th.c(0xFFFFB4B4), fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Button(enabled = pin.length >= 4, onClick = { if (!AppLock.check(ctx, pin)) { err = true; pin = ""; f = AppLock.fails(ctx); if (f >= 5) Thread.sleep(2000) } }) { Text("فتح") }
        Text("نسيت الرقم؟ امسح بيانات التطبيق من إعدادات أندرويد (بيمسح البيانات المحلية).", color = Color(0xFFB7D8CF), fontSize = 10.sp, modifier = Modifier.padding(top = 20.dp))
    }
}

object Backup {
    private val skip = Regex("token|pw|pass|secret|hw|device_id|jwt", RegexOption.IGNORE_CASE)
    suspend fun export(c: Context, pass: String): ByteArray {
        val o = org.json.JSONObject()
        val tx = org.json.JSONArray()
        AppDb.get(c).dao().snapshot().forEach { t -> tx.put(org.json.JSONObject().put("a", t.amount).put("t", t.type).put("p", t.party).put("s", t.sender).put("b", t.body).put("d", t.date).put("ph", t.phone)) }
        val pr = org.json.JSONObject()
        c.getSharedPreferences("bcash", Context.MODE_PRIVATE).all.forEach { (k, v) ->
            if (!skip.containsMatchIn(k) && (v is String || v is Boolean || v is Int || v is Long)) pr.put(k, org.json.JSONObject().put("k", v.javaClass.simpleName).put("v", v.toString()))
        }
        o.put("v", 1).put("tx", tx).put("prefs", pr)
        return Crypto.encrypt(("BCASHBK1" + o.toString()).toByteArray(Charsets.UTF_8), pass)
    }
    /** بيرجع عدد العمليات المستعادة أو -1 لو الباسورد غلط/الملف مش نسخة B Cash */
    suspend fun restore(c: Context, blob: ByteArray, pass: String): Int {
        val raw = Crypto.decrypt(blob, pass)?.toString(Charsets.UTF_8) ?: return -1
        if (!raw.startsWith("BCASHBK1")) return -1
        val o = org.json.JSONObject(raw.removePrefix("BCASHBK1"))
        val dao = AppDb.get(c).dao(); var n = 0
        val tx = o.getJSONArray("tx")
        for (i in 0 until tx.length()) { val j = tx.getJSONObject(i)
            if (dao.insert(Tx(amount = j.getDouble("a"), type = j.getString("t"), party = j.getString("p"), sender = j.getString("s"), body = j.getString("b"), date = j.getLong("d"), phone = j.optString("ph"))) > 0) n++ }
        val pr = o.getJSONObject("prefs"); val e = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit()
        pr.keys().forEach { k -> val j = pr.getJSONObject(k); val v = j.getString("v")
            when (j.getString("k")) { "Boolean" -> e.putBoolean(k, v.toBoolean()); "Integer" -> e.putInt(k, v.toInt()); "Long" -> e.putLong(k, v.toLong()); else -> e.putString(k, v) } }
        e.apply(); Wallets.version.value++
        return n
    }
}

@Composable
fun SecurityCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pinSet by remember { mutableStateOf(AppLock.hasPin(ctx)) }
    var dlg by remember { mutableStateOf("") } // pin / export / import
    var txt by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var auto by remember { mutableStateOf(AppLock.autoSec(ctx)) }
    var shots by remember { mutableStateOf(AppLock.shotsBlocked(ctx)) }
    var pending by remember { mutableStateOf<android.net.Uri?>(null) }
    val create = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null) { pending = u; txt = ""; dlg = "export" } }
    val open = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> if (u != null) { pending = u; txt = ""; dlg = "import" } }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🔒 الأمان والنسخ الاحتياطي", fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); InfoDot("🔒 الأمان والنسخ الاحتياطي", "النسخ الاحتياطي بيتشفر بكلمة سر من عندك. قاعدة البيانات على الجهاز نفسها مش مشفرة.") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("قفل التطبيق بالرقم السري", fontSize = 13.sp); Text(if (pinSet) "مفعّل" else "مقفول", fontSize = 10.sp, color = Color.Gray) }
            Switch(pinSet, { if (it) { txt = ""; dlg = "pin" } else { AppLock.clearPin(ctx); pinSet = false } })
        }
        if (pinSet) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("قفل تلقائي بعد", Modifier.weight(1f), fontSize = 12.sp)
            listOf(0 to "فورا", 60 to "دقيقة", 300 to "5 د").forEach { (s, l) -> FilterChip(auto == s, { auto = s; AppLock.setAuto(ctx, s) }, { Text(l, fontSize = 11.sp) }, modifier = Modifier.padding(horizontal = 2.dp)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("إخفاء الأرصدة", Modifier.weight(1f), fontSize = 13.sp)
            Switch(AppLock.hide.value, { AppLock.setHide(ctx, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("منع لقطات الشاشة", fontSize = 13.sp); Text("بيسري بعد إعادة فتح التطبيق", fontSize = 10.sp, color = Color.Gray) }
            Switch(shots, { shots = it; AppLock.setShots(ctx, it) })
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { create.launch("bcash-backup.bcb") }, Modifier.weight(1f)) { Text("نسخة مشفرة", fontSize = 12.sp) }
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text("استعادة نسخة", fontSize = 12.sp) }
        }
        Text("النسخة بتتشفر بكلمة سر من اختيارك (AES-256). لو نسيتها مفيش طريقة لفتحها. ملحوظة: قاعدة البيانات المحلية نفسها مش مشفرة.", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = Color(0xFF0E9A6B))
    }
    if (dlg.isNotEmpty()) AlertDialog(onDismissRequest = { dlg = "" },
        title = { Text(when (dlg) { "pin" -> "اختار رقم سري (4 إلى 8 أرقام)"; "export" -> "كلمة سر النسخة"; else -> "كلمة سر النسخة" }) },
        text = { OutlinedTextField(txt, { txt = if (dlg == "pin") it.filter { c -> c.isDigit() }.take(8) else it }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = if (dlg == "pin") KeyboardType.NumberPassword else KeyboardType.Password)) },
        confirmButton = { TextButton(enabled = if (dlg == "pin") txt.length in 4..8 else txt.length >= 6, onClick = {
            val d = dlg; val p = txt; val u = pending; dlg = ""; txt = ""
            if (d == "pin") { AppLock.setPin(ctx, p); pinSet = true; msg = "اتفعّل القفل" }
            else if (u != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val r = runCatching {
                    if (d == "export") { val b = Backup.export(ctx, p); ctx.contentResolver.openOutputStream(u)!!.use { it.write(b) }; "اتحفظت النسخة (${b.size / 1024} KB)" }
                    else { val b = ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() }; val n = Backup.restore(ctx, b, p); if (n < 0) "كلمة السر غلط أو الملف مش نسخة B Cash" else "اترجّع $n عملية جديدة" }
                }.getOrElse { "فشل: " + (it.message ?: "") }
                msg = r
            }
        }) { Text("تأكيد") } },
        dismissButton = { TextButton(onClick = { dlg = "" }) { Text("إلغاء") } })
}

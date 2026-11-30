package com.example.expenses

import android.content.Context
import android.net.Uri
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
import org.json.JSONArray
import org.json.JSONObject

/**
 * مشاركة رسائل المحافظ والبنوك لتحسين دقة القراءة. اختيارية بالكامل وبموافقة صريحة منفصلة.
 * مفيش أي رسالة بتتبعت قبل الموافقة. الرسائل الشخصية والعروض ورموز التحقق مش بتتبعت.
 */
object SmsShare {
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("sms_share_on", false)
    fun setEnabled(c: Context, v: Boolean) { sp(c).edit().putBoolean("sms_share_on", v).apply() }

    private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
    private val otpWords = Regex("otp|رمز التحقق|كود التحقق|رمز تحقق|كود التفعيل|verification code|one.time|password|كلمه المرور|كلمة المرور|الرقم السري|\\bpin\\b", RegexOption.IGNORE_CASE)

    /** null = الرسالة ممنوعة من المشاركة (رمز تحقق). غير كده بترجع نص بعد حذف أرقام الكروت والرقم القومي. */
    fun redact(raw: String): String? {
        var s = digits(raw).take(700)
        if (otpWords.containsMatchIn(s)) return null
        s = s.replace(Regex("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{1,7}\\b"), "[CARD]")
        s = s.replace(Regex("(?:\\*{2,}|[xX]{2,}|#{2,})\\s?\\d{3,6}"), "[CARD]")
        s = s.replace(Regex("(?i)(بطاقة|كارت|card)([^\\d]{0,15})\\d{4,}"), "$1$2[CARD]")
        s = s.replace(Regex("\\b\\d{14}\\b"), "[ID]")
        return s
    }

    fun category(body: String): String {
        val p = Parser.parse(body)
        return when {
            p != null && p.type == "IN" -> "income"
            p != null && p.type == "OUT" -> "spend"
            Parser.parseBalance(body) != null -> "balance"
            body.contains("رسوم") -> "fee"
            else -> "other"
        }
    }

    /** بس رسائل المحافظ/البنوك اللي المستخدم ضافها، ومعاملات أو رصيد فقط */
    fun eligible(c: Context, sender: String, body: String): Boolean {
        if (Wallets.detect(sender, body) !in Wallets.added(c)) return false
        val k = Classifier.classify(body)
        return k == Kind.TRANSACTION || k == Kind.BALANCE
    }

    private fun item(sender: String, body: String, ts: Long): JSONObject? {
        val r = redact(body) ?: return null
        return JSONObject().put("sender", sender.take(40)).put("body", r).put("ts", ts).put("category", category(body))
    }

    fun upload(c: Context, items: List<JSONObject>): Int {
        var saved = 0
        items.chunked(100).forEach { ch ->
            val r = Api.raw(c, "/api/v1/app/sms-samples", "POST", JSONObject().put("items", JSONArray(ch)))
            saved += r.optInt("saved", 0)
        }
        return saved
    }

    fun onNew(c: Context, sender: String, body: String, ts: Long) {
        if (!enabled(c) || Prefs.token(c) == null) return
        if (!eligible(c, sender, body)) return
        val it = item(sender, body, ts) ?: return
        upload(c, listOf(it))
    }

    fun uploadOld(c: Context, limit: Int = 500): Int {
        val list = ArrayList<JSONObject>()
        runCatching {
            c.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date"), null, null, "date DESC")?.use {
                while (it.moveToNext() && list.size < limit) {
                    val a = it.getString(0) ?: ""; val b = it.getString(1) ?: ""
                    if (eligible(c, a, b)) item(a, b, it.getLong(2))?.let { x -> list.add(x) }
                }
            }
        }
        return upload(c, list)
    }

    fun setConsent(c: Context, on: Boolean): Int {
        val r = Api.raw(c, "/api/v1/app/sms-consent", "POST", JSONObject().put("consent", on))
        setEnabled(c, on)
        return r.optInt("deleted", 0)
    }
}

@Composable
fun SmsShareCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(SmsShare.enabled(ctx)) }
    var ask by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    if (Prefs.token(ctx) == null) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Text("🔐 مشاركة رسائل المحافظ لتحسين الدقة (اختياري)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        Text(
            if (on) "المشاركة شغالة. بتتبعت بس رسائل محافظك وبنوكك اللي ضفتها، بعد حذف رموز التحقق وأرقام الكروت، وباسم مجهول."
            else "مقفولة. مفيش أي رسالة بتتبعت من تليفونك.", fontSize = 11.sp, color = Th.muted, modifier = Modifier.padding(vertical = 4.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!on) Button(onClick = { ask = true }, enabled = !busy) { Text("اقرأ وفعّل") }
            else {
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { SmsShare.uploadOld(ctx) } }
                        busy = false; msg = if (r.isSuccess) "اتبعت ${r.getOrNull()} رسالة قديمة" else "فشل: " + (r.exceptionOrNull()?.message ?: "")
                    }
                }, enabled = !busy) { Text("ابعت القديمة") }
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { SmsShare.setConsent(ctx, false) } }
                        busy = false
                        if (r.isSuccess) { on = false; msg = "تم سحب الموافقة وحذف ${r.getOrNull()} رسالة من السيرفر" } else msg = "فشل: " + (r.exceptionOrNull()?.message ?: "")
                    }
                }, enabled = !busy) { Text("سحب الموافقة وحذف") }
            }
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 12.sp, color = Th.ink, modifier = Modifier.padding(top = 6.dp))
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("موافقة مشاركة الرسائل") },
        text = {
            Text(
                "• هنبعت بس رسائل المحافظ والبنوك اللي ضفتها (عمليات ورصيد)، مش كل رسائلك.\n" +
                    "• بنمسح رموز التحقق (OTP) وأرقام الكروت والرقم القومي قبل الإرسال.\n" +
                    "• الأدمن بيشوفها باسم مجهول مش باسمك.\n" +
                    "• بتتخزن مشفرة، والغرض الوحيد تحسين قراءة الرسائل.\n" +
                    "• تقدر تسحب موافقتك في أي وقت، وبيتمسح كل اللي اتبعت.", fontSize = 13.sp
            )
        },
        confirmButton = {
            TextButton(onClick = {
                ask = false; busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { SmsShare.setConsent(ctx, true) } }
                    busy = false
                    if (r.isSuccess) { on = true; msg = "تم التفعيل" } else msg = "فشل: " + (r.exceptionOrNull()?.message ?: "")
                }
            }) { Text("موافق وفعّل") }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("لا") } }
    )
}

package com.example.expenses

import android.content.Context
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

/** تعلّم محلي: بيفتكر اختيارات المستخدم لشكل الرسالة (قالب) على الموبايل بس. مفيش حاجة بتتبعت لأي مكان. */
object Learn {
    private const val RS = '\u001e'; private const val US = '\u001f'
    /** قالب الرسالة: المرسل + أول كلمات من غير أرقام (الأرقام والمبالغ بتتشال) */
    fun template(sender: String, body: String): String {
        val words = body.lowercase().replace(Regex("[\\d٠-٩][\\d٠-٩.,٫٬]*"), " ").split(Regex("[^\\p{L}]+")).filter { it.length > 1 }.take(6)
        return sender.lowercase().filter { it.isLetter() } + "|" + words.joinToString(" ")
    }
    fun encode(m: Map<String, String>) = m.entries.joinToString(RS.toString()) { it.key.replace(RS, ' ').replace(US, ' ') + US + it.value }
    fun decode(s: String): Map<String, String> = s.split(RS).mapNotNull { r -> val p = r.split(US); if (p.size == 2 && p[0].isNotEmpty()) p[0] to p[1] else null }.toMap()
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("learn_on", true)
    fun setEnabled(c: Context, v: Boolean) { sp(c).edit().putBoolean("learn_on", v).apply() }
    fun shareOn(c: Context) = sp(c).getBoolean("learn_share", false)
    fun setShare(c: Context, v: Boolean) { sp(c).edit().putBoolean("learn_share", v).apply() }
    fun rules(c: Context) = decode(sp(c).getString("learn_rules", "") ?: "")
    @Synchronized fun record(c: Context, sender: String, body: String, kind: String) {
        if (!enabled(c)) return
        val m = rules(c).toMutableMap(); m[template(sender, body)] = kind
        val keep = m.entries.toList().takeLast(200).associate { it.key to it.value }
        sp(c).edit().putString("learn_rules", encode(keep)).apply()
    }
    fun lookup(c: Context, sender: String, body: String): String? = if (!enabled(c)) null else rules(c)[template(sender, body)]
    fun clear(c: Context) { sp(c).edit().remove("learn_rules").apply() }
}

@Composable
fun LearnCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Learn.enabled(ctx)) }
    var share by remember { mutableStateOf(Learn.shareOn(ctx)) }
    var n by remember { mutableStateOf(Learn.rules(ctx).size) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🧠 التعلّم والخصوصية", fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); InfoDot("🧠 التعلّم والخصوصية", "التطبيق بيتعلم من تصحيحاتك على جهازك بس. خيار المشاركة المجهولة حاليا مبيرفعش أي بيانات.") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("تعلّم من اختياراتي", fontSize = 13.sp); Text("لما تحدد دخل/صرف/تجاهل لرسالة محتاجة مراجعة، التطبيق يفتكر الشكل ده ويطبقه على الرسائل المشابهة. على موبايلك بس.", fontSize = 10.sp, color = Color.Gray) }
            Switch(on, { on = it; Learn.setEnabled(ctx, it) })
        }
        Text("اتعلم $n شكل رسالة.", fontSize = 11.sp, color = Color.Gray)
        if (n > 0) TextButton(onClick = { Learn.clear(ctx); n = 0 }) { Text("مسح اللي اتعلمه", fontSize = 12.sp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("المشاركة المجهولة (اختياري)", fontSize = 13.sp); Text("مقفولة افتراضيا. حاليا مفيش أي رفع بيحصل حتى لو فتحتها؛ لو اتفعلت مستقبلا هتبقى أعداد مجمعة بس، من غير أسماء أو أرقام أو مبالغ أو نص رسائل.", fontSize = 10.sp, color = Color.Gray) }
            Switch(share, { share = it; Learn.setShare(ctx, it) })
        }
        Text("رسايلك وبياناتك مبتتشاركش مع أي مستخدم تاني.", fontSize = 10.sp, color = Color(0xFF0E9A6B))
    }
}

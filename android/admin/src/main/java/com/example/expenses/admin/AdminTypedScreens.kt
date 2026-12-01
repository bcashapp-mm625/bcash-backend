package com.example.expenses.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// شاشتين بس: مراجعة/تفعيل قواعد القراءة، ومحرر الأعلام المدعومة (أربع مفاتيح).
// الألوان والنصوص زي الموكاب المعتمد بالظبط.

private val TBg = Color(0xFFF2F7F4)
private val TCard = Color(0xFFFFFFFF)
private val TInk = Color(0xFF10231B)
private val TMuted = Color(0xFF5C6F66)
private val TMint = Color(0xFF0B9E6F)
private val TWarn = Color(0xFFB42318)
private val TAmber = Color(0xFFFFF4E5)
private val TAmberInk = Color(0xFF8A5A00)
private val TNote = Color(0xFFE8F3EE)
private val TLine = Color(0xFFB9C7C0)
private val TDim = Color(0xFFA7B5AE)

data class ReviewRule(
    val name: String, val rx: String, val type: String,
    val amount: Int, val party: Int, val samples: Int, val conflicts: Int,
    val safe: Boolean = true, val safetyMsg: String = ""
)

data class ActiveSet(val version: Int, val at: String, val by: String, val count: Int)

data class ReviewState(
    val rules: List<ReviewRule> = emptyList(),
    val hash: String = "",
    val totalSamples: Int = 0,
    val active: ActiveSet? = null,
    val hasPrevious: Boolean = false,
    val rejected: Boolean = false,
    val loading: Boolean = true,
    val error: String = ""
)

data class TypedFlags(
    val parserRulesEnabled: Boolean = false,
    val feedIntervalSec: Int = 15,
    val min: Int = 15,
    val max: Int = 300,
    /** إظهار عمليات ما قبل التثبيت مسموح للمستخدم (هو نفسه مقفول افتراضيًا على الموبايل). */
    val oldTxAllowed: Boolean = true,
    /** استخراج أسماء التجار/الأشخاص من قواعد القراءة. مقفول افتراضيًا للخصوصية. */
    val partyNames: Boolean = false
)

private fun activeBrief(o: JSONObject?): ActiveSet? {
    if (o == null || o == JSONObject.NULL) return null
    return ActiveSet(o.optInt("version"), o.optString("at"), o.optString("by"), o.optInt("count"))
}

private fun parseReview(o: JSONObject): ReviewState {
    val a = o.optJSONArray("rules") ?: org.json.JSONArray()
    val rules = (0 until a.length()).map { i ->
        val x = a.getJSONObject(i)
        ReviewRule(
            name = x.optString("name"), rx = x.optString("rx"), type = x.optString("type"),
            amount = x.optInt("amount"), party = x.optInt("party"),
            samples = x.optInt("samples"), conflicts = x.optInt("conflicts"),
            safe = x.optBoolean("safe", true), safetyMsg = x.optString("safety_msg")
        )
    }
    return ReviewState(
        rules = rules, hash = o.optString("hash"), totalSamples = o.optInt("total_samples"),
        active = activeBrief(o.optJSONObject("active")), hasPrevious = o.optBoolean("has_previous"),
        rejected = o.optBoolean("rejected"), loading = false
    )
}

@Composable
fun RulesReviewTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf(ReviewState()) }
    var reviewed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/rules-review") } }
            busy = false
            r.onSuccess { st = parseReview(it) }.onFailure { st = st.copy(loading = false, error = it.message ?: "فشل التحميل") }
        }
    }
    LaunchedEffect(Unit) { load() }

    fun post(path: String, body: JSONObject, okText: String) {
        busy = true; note = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, path, "POST", body) } }
            busy = false
            r.onSuccess { note = okText; reviewed = false; load() }
                .onFailure { note = it.message ?: "فشل" }
        }
    }

    RulesReviewContent(
        s = st, reviewed = reviewed, busy = busy, note = note,
        onReviewed = { reviewed = it },
        onReload = { load() },
        onActivate = { post("/admin/rules-review/activate", JSONObject().put("reviewed", true).put("hash", st.hash), "اتفعّلت النسخة المراجَعة") },
        onReject = { post("/admin/rules-review/reject", JSONObject().put("hash", st.hash), "اترفضت المجموعة") },
        onRollback = { post("/admin/rules-review/rollback", JSONObject(), "رجعت للنسخة السابقة") }
    )
}

@Composable
fun RulesReviewContent(
    s: ReviewState,
    reviewed: Boolean,
    busy: Boolean,
    note: String,
    onReviewed: (Boolean) -> Unit,
    onReload: () -> Unit = {},
    onActivate: () -> Unit,
    onReject: () -> Unit,
    onRollback: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(TBg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("قواعد القراءة: مراجعة وتفعيل", Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TInk)
            TextButton(enabled = !busy, onClick = onReload) { Text("تحديث", fontSize = 12.sp, color = TMint) }
        }
        Text(
            "دي القواعد اللي وصلت من السيرفر. مش شغالة على أي تليفون، ومفيش قاعدة بتتطبق غير بعد مراجعتك وتفعيلك.",
            fontSize = 12.sp, color = TMuted
        )
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TAmber).padding(10.dp)) {
            Text(
                "النسخة المفعّلة حاليًا: " + (s.active?.let { "نسخة ${it.version} · ${it.count} قاعدة" } ?: "مفيش"),
                fontSize = 12.sp, color = TAmberInk, fontWeight = FontWeight.SemiBold
            )
        }
        if (s.loading) Text("جاري التحميل...", fontSize = 12.sp, color = TMuted)
        if (s.error.isNotBlank()) Text(s.error, fontSize = 12.sp, color = TWarn)
        if (!s.loading && s.error.isBlank() && s.rules.isEmpty()) {
            Text("مفيش قواعد مرفوعة للمراجعة.", fontSize = 12.sp, color = TMuted)
        }
        s.rules.forEach { r ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TCard).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TInk)
                    Text(if (r.type == "IN") "دخل" else "صرف", fontSize = 11.sp, color = TMint, fontWeight = FontWeight.SemiBold)
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text("\u2066" + r.rx + "\u2069", fontSize = 11.sp, color = TMuted, textAlign = TextAlign.Left)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مبلغ: مجموعة ${r.amount}", fontSize = 11.sp, color = TMuted)
                    Text(if (r.party > 0) "الطرف: مجموعة ${r.party}" else "الطرف: —", fontSize = 11.sp, color = TMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("بيطابق ${r.samples} رسالة مصنفة", fontSize = 11.sp, color = TMint)
                    if (r.conflicts > 0) Text("يتعارض مع ${r.conflicts}", fontSize = 11.sp, color = TWarn)
                    if (r.safe) Text("فحص الأمان: سليم", fontSize = 11.sp, color = TMint)
                    else Text("فحص الأمان: " + r.safetyMsg.ifBlank { "مش سليم" }, fontSize = 11.sp, color = TWarn)
                }
            }
        }
        if (s.rejected) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TAmber).padding(10.dp)) {
                Text("المجموعة دي مرفوضة. عدّل القواعد من شاشة القواعد الأول قبل التفعيل.", fontSize = 12.sp, color = TAmberInk)
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TCard).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = reviewed, onCheckedChange = { onReviewed(it) },
                colors = CheckboxDefaults.colors(checkedColor = TMint, uncheckedColor = TLine)
            )
            Text("راجعت كل قاعدة ووافقت على مطابقتها", fontSize = 12.sp, color = TInk)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onActivate,
                enabled = reviewed && !busy && !s.rejected && s.rules.isNotEmpty() && s.rules.all { it.safe },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TMint, contentColor = Color.White,
                    disabledContainerColor = Color(0xFFDCE6E1), disabledContentColor = TMuted
                )
            ) { Text("تفعيل النسخة المراجَعة", fontSize = 13.sp) }
            OutlinedButton(
                onClick = onReject, enabled = !busy && s.rules.isNotEmpty(),
                border = BorderStroke(1.dp, TLine),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TInk)
            ) { Text("رفض المجموعة", fontSize = 13.sp) }
        }
        if (s.hasPrevious) {
            OutlinedButton(
                onClick = onRollback, enabled = !busy,
                border = BorderStroke(1.dp, TLine),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TInk)
            ) { Text("رجوع للنسخة السابقة", fontSize = 13.sp) }
        }
        if (note.isNotBlank()) Text(note, fontSize = 12.sp, color = if (note.contains("فشل") || note.contains("لازم") || note.contains("اتغيرت") || note.contains("مفيش")) TWarn else TMint)
        Text("التفعيل بيتسجل باسمك ووقت التفعيل في سجل العمليات، وتقدر ترجع للنسخة السابقة بضغطة.", fontSize = 11.sp, color = TMuted)
    }
}

@Composable
fun TypedFlagsTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var f by remember { mutableStateOf(TypedFlags()) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/app-flags") } }
            r.onSuccess { o ->
                f = TypedFlags(
                    o.optBoolean("parser_rules_enabled", false), o.optInt("feed_interval_sec", 15), o.optInt("min", 15), o.optInt("max", 300),
                    o.optBoolean("old_tx_allowed", true), o.optBoolean("parser_party_names", false)
                )
            }.onFailure { msg = it.message ?: "فشل التحميل" }
        }
    }
    LaunchedEffect(Unit) { load() }

    TypedFlagsContent(
        f = f, busy = busy, msg = msg,
        onChange = { f = it; msg = "" },
        onSave = {
            busy = true; msg = ""
            scope.launch {
                val body = JSONObject().put("parser_rules_enabled", f.parserRulesEnabled).put("feed_interval_sec", f.feedIntervalSec)
                    .put("old_tx_allowed", f.oldTxAllowed).put("parser_party_names", f.partyNames)
                val r = withContext(Dispatchers.IO) { runCatching { Api.raw(ctx, "/admin/app-flags", "PUT", body) } }
                busy = false
                r.onSuccess { o ->
                    f = TypedFlags(
                        o.optBoolean("parser_rules_enabled", false), o.optInt("feed_interval_sec", 15), o.optInt("min", 15), o.optInt("max", 300),
                        o.optBoolean("old_tx_allowed", true), o.optBoolean("parser_party_names", false)
                    )
                    msg = "اتحفظ"
                }.onFailure { msg = it.message ?: "فشل الحفظ" }
            }
        }
    )
}

@Composable
fun TypedFlagsContent(f: TypedFlags, busy: Boolean, msg: String, onChange: (TypedFlags) -> Unit, onSave: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(TBg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("الأعلام المدعومة", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TInk)
        Text("التطبيق بيفهم أربع مفاتيح بس. أي مفتاح تاني في الجدول بيتجاهله التطبيق.", fontSize = 12.sp, color = TMuted)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("parser_rules_enabled", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TInk)
            Text(
                "نوع: تشغيل/إيقاف · الافتراضي: مقفول · الحالي: " + (if (f.parserRulesEnabled) "مفتوح" else "مقفول"),
                fontSize = 11.sp, color = TMuted
            )
            Text("بيسمح بتطبيق قواعد القراءة المراجَعة. مقفول معناها مفيش قاعدة بعيدة بتشتغل.", fontSize = 11.sp, color = TMuted)
            Switch(
                checked = f.parserRulesEnabled, onCheckedChange = { onChange(f.copy(parserRulesEnabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = TMint,
                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFD8E2DC),
                    uncheckedBorderColor = TLine
                )
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("feed_interval_sec", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TInk)
            Text(
                "نوع: رقم · المدى: ${f.min} إلى ${f.max} ثانية · الافتراضي: 15 · الحالي: ${f.feedIntervalSec}",
                fontSize = 11.sp, color = TMuted
            )
            Text("كل ما الرقم كبر، الإشعارات بتوصل أبطأ والبطارية بتوفر أكتر. مفيش قيمة أسرع من 15.", fontSize = 11.sp, color = TMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { onChange(f.copy(feedIntervalSec = (f.feedIntervalSec - 15).coerceAtLeast(f.min))) },
                    enabled = f.feedIntervalSec > f.min,
                    border = BorderStroke(1.dp, TLine),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TInk, disabledContentColor = TDim)
                ) { Text("-", fontSize = 16.sp) }
                Text("${f.feedIntervalSec}", Modifier.padding(horizontal = 14.dp), fontWeight = FontWeight.Bold, color = TInk)
                OutlinedButton(
                    onClick = { onChange(f.copy(feedIntervalSec = (f.feedIntervalSec + 15).coerceAtMost(f.max))) },
                    enabled = f.feedIntervalSec < f.max,
                    border = BorderStroke(1.dp, TLine),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TInk, disabledContentColor = TDim)
                ) { Text("+") }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("old_tx_allowed", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TInk)
            Text(
                "نوع: تشغيل/إيقاف · الافتراضي: مفتوح · الحالي: " + (if (f.oldTxAllowed) "مفتوح" else "مقفول"),
                fontSize = 11.sp, color = TMuted
            )
            Text("بيسمح للمستخدم يختار إظهار عمليات ما قبل تثبيت التطبيق. الإظهار نفسه مقفول افتراضيًا على الموبايل، ولو ده مقفول بيختفي الخيار خالص.", fontSize = 11.sp, color = TMuted)
            Switch(
                checked = f.oldTxAllowed, onCheckedChange = { onChange(f.copy(oldTxAllowed = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = TMint,
                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFD8E2DC),
                    uncheckedBorderColor = TLine
                )
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TCard).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("parser_party_names", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TInk)
            Text(
                "نوع: تشغيل/إيقاف · الافتراضي: مقفول · الحالي: " + (if (f.partyNames) "مفتوح" else "مقفول"),
                fontSize = 11.sp, color = TMuted
            )
            Text("لو مقفول، السيرفر بيشيل استخراج أسماء التجار والأشخاص من القواعد اللي بتنزل للموبايلات، والتطبيق كمان بيتجاهلها. خصوصية.", fontSize = 11.sp, color = TMuted)
            Switch(
                checked = f.partyNames, onCheckedChange = { onChange(f.copy(partyNames = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = TMint,
                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFD8E2DC),
                    uncheckedBorderColor = TLine
                )
            )
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TNote).padding(12.dp)) {
            Text(
                "مفيش مفتاح بيقدر يفعّل مشاركة رسائل، أو يغيّر الوصول للحساب، أو يمسح بيانات، أو يبعت إشعارات لناس معينة.",
                fontSize = 11.sp, color = TInk
            )
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 12.sp, color = if (msg == "اتحفظ") TMint else TWarn)
        Button(
            onClick = onSave, enabled = !busy,
            colors = ButtonDefaults.buttonColors(
                containerColor = TMint, contentColor = Color.White,
                disabledContainerColor = Color(0xFFDCE6E1), disabledContentColor = TMuted
            )
        ) { Text("حفظ", fontSize = 13.sp) }
    }
}

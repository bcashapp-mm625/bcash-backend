package com.example.expenses

import android.content.Context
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

/**
 * Reversible possible-duplicate review. Nothing is deleted: the user's explicit choice only
 * stores a local flag. Excluded rows stay in the database and can be restored.
 */
object DupReview {
    val tick = mutableStateOf(0)
    private const val VER = 2
    private fun sp(c: Context) = c.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE)

    /**
     * تنظيف مرة واحدة عند الترقية: الاستبعادات القديمة كانت مخزنة بأرقام صفوف، والأرقام دي بتتغير
     * لما الرسائل تتعاد قراءتها أو الجدول يتمسح ويترجع. مش بنحاول نترجمها، بنمسحها، لأن استبعاد
     * صف غلط أخطر من إن صف كان مستبعد يرجع يبان (الرجوع بتكة واحدة).
     */
    private fun migrate(c: Context) {
        val p = sp(c)
        if (runCatching { p.getInt("v", 1) }.getOrDefault(1) >= VER) return
        runCatching { p.edit().remove("x").remove("k").putInt("v", VER).commit() }
    }

    /** مفتاح المحتوى: نفس المرسل والنص والوقت والمبلغ = نفس الرسالة، مهما كان رقم الصف. */
    fun keyOf(t: Tx): String = t.sender + "\u0001" + t.body + "\u0001" + t.date + "\u0001" + t.amount
    fun pairKey(a: Tx, b: Tx): String { val x = keyOf(a); val y = keyOf(b); return if (x <= y) x + "\u0002" + y else y + "\u0002" + x }

    fun excluded(c: Context): Set<String> { migrate(c); return runCatching { sp(c).getStringSet("x", emptySet())!!.toSet() }.getOrDefault(emptySet()) }
    private fun keptKeys(c: Context): Set<String> { migrate(c); return runCatching { sp(c).getStringSet("k", emptySet())!!.toSet() }.getOrDefault(emptySet()) }

    /** Visible status when a write failed or stored state is corrupt, so hidden rows never silently return to totals. */
    val notice = mutableStateOf<String?>(null)
    /** Test hook to force a failed preferences write. */
    @Volatile var commitOverride: ((android.content.SharedPreferences.Editor) -> Boolean)? = null
    private fun write(c: Context, keys: Set<String>): Boolean {
        val ok = runCatching { val ed = sp(c).edit().putStringSet("x", HashSet(keys)); commitOverride?.invoke(ed) ?: ed.commit() }.getOrDefault(false)
        notice.value = if (ok) null else "مقدرناش نحفظ قرارك. العملية لسه محسوبة زي ما كانت، جرّب تاني."
        if (ok) tick.value++
        return ok
    }
    @Synchronized fun exclude(c: Context, t: Tx): Boolean = write(c, excluded(c) + keyOf(t))
    @Synchronized fun restore(c: Context, t: Tx): Boolean = write(c, excluded(c) - keyOf(t))
    /** عدد الأجزاء المخزنة اللي مش شكلها مفتاح محتوى (بقايا قديمة أو تالفة) — بتتجاهل ومش بتتمسح. */
    fun corruptCount(c: Context): Int = runCatching { sp(c).getStringSet("x", emptySet()).orEmpty().count { !it.contains("\u0001") } }.getOrDefault(1)
    @Synchronized fun keepBoth(c: Context, a: Tx, b: Tx) { migrate(c); sp(c).edit().putStringSet("k", HashSet(keptKeys(c)) + pairKey(a, b)).apply() }

    /** Rows that count in totals: everything except rows the user explicitly excluded. */
    fun visible(c: Context, list: List<Tx>): List<Tx> { val x = excluded(c); return visibleOf(list, x) }
    fun visibleOf(list: List<Tx>, x: Set<String>): List<Tx> = if (x.isEmpty()) list else list.filter { keyOf(it) !in x }

    /** Pairs still waiting for the user: not decided, and neither side already excluded. */
    fun pending(c: Context, list: List<Tx>): List<Pair<Tx, Tx>> = pendingOf(list, excluded(c), keptKeys(c))
    fun pendingOf(list: List<Tx>, x: Set<String>, kept: Set<String>): List<Pair<Tx, Tx>> =
        Dedup.possiblePairs(list).filter { (a, b) -> keyOf(a) !in x && keyOf(b) !in x && pairKey(a, b) !in kept }
    fun excludedRows(c: Context, list: List<Tx>): List<Tx> { val x = excluded(c); return list.filter { keyOf(it) in x } }
}

/** Last successful sync and how many local rows were added after it. Honest: rows are pushed whole, so this is a local counter. */
object SyncStatus {
    private fun sp(c: Context) = c.getSharedPreferences("bcash_sync", Context.MODE_PRIVATE)
    fun markSuccess(c: Context, maxId: Long) { sp(c).edit().putLong("t", System.currentTimeMillis()).putLong("max", maxId).apply() }
    fun lastAt(c: Context): Long = sp(c).getLong("t", 0L)
    fun unsynced(c: Context, list: List<Tx>): Int { val m = sp(c).getLong("max", -1L); return if (lastAt(c) == 0L) list.size else list.count { it.id > m } }
    fun line(c: Context, list: List<Tx>): String {
        val t = lastAt(c)
        if (t == 0L) return "لسه مفيش رفع خلص من غير خطأ على الموبايل ده. العمليات (${list.size}) محفوظة عليه."
        val n = unsynced(c, list)
        return "آخر مرة الرفع خلص من غير خطأ: " + SimpleDateFormat("d/M HH:mm", Locale("ar", "EG")).format(Date(t)) + (if (n > 0) " • $n عملية اتسجلت بعدها (ده عدّ محلي، مش تأكيد من السيرفر)" else " • مفيش عمليات اتسجلت بعدها (مش تأكيد من السيرفر)")
    }
}

@Composable
fun DupReviewCard() {
    val ctx = LocalContext.current
    val raw by remember { AppDb.get(ctx).dao().all() }.collectAsState(initial = emptyList())
    DupReviewCardContent(raw)
}

@Composable
fun DupReviewCardContent(raw: List<Tx>) {
    val ctx = LocalContext.current
    val onChanged = { }
    var tick by remember { mutableStateOf(0) }
    val pairs = remember(raw, tick) { DupReview.pending(ctx, raw) }
    val done = remember(raw, tick) { DupReview.excludedRows(ctx, raw) }
    val bad = remember(raw, tick) { DupReview.corruptCount(ctx) }
    if (pairs.isEmpty() && done.isEmpty() && bad == 0 && DupReview.notice.value == null) return
    val fmt = remember { SimpleDateFormat("d/M HH:mm", Locale("ar", "EG")) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp)) {
        DupReview.notice.value?.let { Text(it, fontSize = 11.sp, color = Color(0xFFB42318), fontWeight = FontWeight.Bold) }
        if (bad > 0) Text("فيه $bad قرار استبعاد متخزن بشكل تالف واتجاهل. ممكن عمليات كنت استبعدتها تظهر تاني في الحساب. الأصل محفوظ.", fontSize = 11.sp, color = Color(0xFFB42318))
        if (pairs.isNotEmpty()) {
            val (a, b) = pairs.first()
            Text("مراجعة المكرر المحتمل (${pairs.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("لقينا عمليات شبه بعض. إنت اللي تقرر، ومفيش حاجة بتتمسح.", fontSize = 11.sp, color = Color(0xFF667085))
            Text("زوج ١ من ${pairs.size} • نفس المبلغ والمرسل والنص", fontSize = 11.sp, color = Color(0xFF667085), modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("النسخة الأولى" to a, "النسخة التانية" to b).forEach { (n, t) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFF1F3FB)).padding(8.dp)) {
                        Text(n, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(fmt.format(Date(t.date)), fontSize = 11.sp)
                        Text((if (t.type == "IN") "دخل " else "صرف ") + "%,.2f ج".format(Locale.US, t.amount), fontSize = 11.sp)
                        Text(t.body.take(90), fontSize = 10.sp, color = Color(0xFF667085))
                    }
                }
            }
            Text("لو نفس العملية، هنستبعد النسخة التانية من الحساب (${if (b.type == "IN") "الدخل" else "الصرف"} هيقل %,.2f ج). الأصل يفضل محفوظ وتقدر تتراجع.".format(Locale.US, b.amount), fontSize = 11.sp, color = Color(0xFF667085), modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { val later = if (a.date <= b.date) b else a; DupReview.exclude(ctx, later); tick++ }, modifier = Modifier.weight(1f)) { Text("نفس العملية، استبعد الزيادة", fontSize = 11.sp) }
                OutlinedButton(onClick = { DupReview.keepBoth(ctx, a, b); tick++; onChanged() }, modifier = Modifier.weight(1f)) { Text("عمليتين مختلفتين، سيبهم", fontSize = 11.sp) }
            }
            Text("مش متأكد؟ سيبها من غير قرار، هتفضل ظاهرة هنا.", fontSize = 10.sp, color = Color(0xFF889), modifier = Modifier.padding(top = 4.dp))
        }
        if (done.isNotEmpty()) {
            var shown by remember(done.size) { mutableStateOf(10) }
            Text("اللي استبعدته قبل كده (${done.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            done.take(shown).forEach { t ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text((if (t.type == "IN") "دخل " else "صرف ") + "%,.2f ج • ".format(Locale.US, t.amount) + fmt.format(Date(t.date)), fontSize = 11.sp)
                    TextButton(onClick = { DupReview.restore(ctx, t); tick++; onChanged() }) { Text("تراجع", fontSize = 11.sp) }
                }
            }
            if (done.size > shown) TextButton(onClick = { shown += 20 }) { Text("اعرض ${minOf(20, done.size - shown)} كمان من ${done.size}", fontSize = 11.sp) }
        }
    }
}

@Composable
fun TxWhy(t: Tx) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lines = androidx.compose.runtime.remember(t.id, t.sender, t.body, t.amount, t.type) {
        if (t.body.startsWith("[يدوي]")) listOf("العملية دي مضافة يدوي، اتحسبت زي ما كتبتها.")
        else Explain.why(t, Wallets.detect(t.sender, t.body) in Wallets.added(ctx))
    }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF1F3FB)).padding(12.dp)) {
        lines.forEach { l -> Text("• $l", fontSize = 12.sp, color = Color(0xFF667085), modifier = Modifier.padding(vertical = 1.dp)) }
    }
}

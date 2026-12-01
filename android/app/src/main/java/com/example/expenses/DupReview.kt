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
    private fun sp(c: Context) = c.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE)
    /** Corrupt or wrong-typed stored state is ignored (fail open: nothing hidden), never crashes and never touches tx rows. */
    fun parseIds(raw: Set<String>?): Set<Long> = raw.orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    fun excluded(c: Context): Set<Long> = runCatching { parseIds(sp(c).getStringSet("x", emptySet())) }.getOrDefault(emptySet())
    private fun keptKeys(c: Context): Set<String> = runCatching { sp(c).getStringSet("k", emptySet())!!.toSet() }.getOrDefault(emptySet())
    fun key(a: Tx, b: Tx) = minOf(a.id, b.id).toString() + "-" + maxOf(a.id, b.id)

    @Synchronized fun exclude(c: Context, id: Long) { sp(c).edit().putStringSet("x", HashSet(excluded(c).map { it.toString() }) + id.toString()).apply(); tick.value++ }
    @Synchronized fun restore(c: Context, id: Long) { sp(c).edit().putStringSet("x", HashSet(excluded(c).map { it.toString() }) - id.toString()).apply(); tick.value++ }
    @Synchronized fun keepBoth(c: Context, a: Tx, b: Tx) { sp(c).edit().putStringSet("k", HashSet(keptKeys(c)) + key(a, b)).apply() }

    /** Rows that count in totals: everything except rows the user explicitly excluded. */
    fun visible(c: Context, list: List<Tx>): List<Tx> { val x = excluded(c); return if (x.isEmpty()) list else list.filter { it.id !in x } }
    fun visibleOf(list: List<Tx>, x: Set<Long>): List<Tx> = if (x.isEmpty()) list else list.filter { it.id !in x }

    /** Pairs still waiting for the user: not decided, and neither side already excluded. */
    fun pending(c: Context, list: List<Tx>): List<Pair<Tx, Tx>> = pendingOf(list, excluded(c), keptKeys(c))
    fun pendingOf(list: List<Tx>, x: Set<Long>, kept: Set<String>): List<Pair<Tx, Tx>> =
        Dedup.possiblePairs(list).filter { (a, b) -> a.id !in x && b.id !in x && key(a, b) !in kept }
    fun excludedRows(c: Context, list: List<Tx>): List<Tx> { val x = excluded(c); return list.filter { it.id in x } }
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
    val onChanged = { }
    var tick by remember { mutableStateOf(0) }
    val pairs = remember(raw, tick) { DupReview.pending(ctx, raw) }
    val done = remember(raw, tick) { DupReview.excludedRows(ctx, raw) }
    if (pairs.isEmpty() && done.isEmpty()) return
    val fmt = remember { SimpleDateFormat("d/M HH:mm", Locale("ar", "EG")) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp)) {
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
                Button(onClick = { val later = if (a.date <= b.date) b else a; DupReview.exclude(ctx, later.id); tick++; onChanged() }, modifier = Modifier.weight(1f)) { Text("نفس العملية، استبعد الزيادة", fontSize = 11.sp) }
                OutlinedButton(onClick = { DupReview.keepBoth(ctx, a, b); tick++; onChanged() }, modifier = Modifier.weight(1f)) { Text("عمليتين مختلفتين، سيبهم", fontSize = 11.sp) }
            }
            Text("مش متأكد؟ سيبها من غير قرار، هتفضل ظاهرة هنا.", fontSize = 10.sp, color = Color(0xFF889), modifier = Modifier.padding(top = 4.dp))
        }
        if (done.isNotEmpty()) {
            Text("اللي استبعدته قبل كده (${done.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            done.take(10).forEach { t ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text((if (t.type == "IN") "دخل " else "صرف ") + "%,.2f ج • ".format(Locale.US, t.amount) + fmt.format(Date(t.date)), fontSize = 11.sp)
                    TextButton(onClick = { DupReview.restore(ctx, t.id); tick++; onChanged() }) { Text("تراجع", fontSize = 11.sp) }
                }
            }
        }
    }
}

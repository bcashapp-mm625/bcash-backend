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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

data class ReviewItem(val sender: String, val body: String, val date: Long)

/** رسائل مالية مش واضحة: بنحفظها هنا ونسأل المستخدم بدل ما نخمن. */
object ReviewStore {
    private const val RS = '\u001e'; private const val US = '\u001f'
    fun encode(l: List<ReviewItem>) = l.joinToString(RS.toString()) { it.sender.replace(RS, ' ').replace(US, ' ') + US + it.date + US + it.body.replace(RS, ' ').replace(US, ' ') }
    fun decode(s: String): List<ReviewItem> = s.split(RS).mapNotNull { r -> val p = r.split(US, limit = 3); val d = p.getOrNull(1)?.toLongOrNull(); if (p.size == 3 && d != null) ReviewItem(p[0], p[2], d) else null }
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun load(c: Context) = decode(sp(c).getString("review", "") ?: "")
    @Synchronized fun add(c: Context, sender: String, body: String, date: Long) {
        val cur = load(c)
        if (cur.any { it.body == body && it.sender == sender }) return
        if (cur.size >= 200) sp(c).edit().putInt("review_dropped", sp(c).getInt("review_dropped", 0) + 1).apply()
        sp(c).edit().putString("review", encode((listOf(ReviewItem(sender, body, date)) + cur).take(200))).apply()
    }
    fun dropped(c: Context) = sp(c).getInt("review_dropped", 0)
    @Synchronized fun remove(c: Context, item: ReviewItem) { sp(c).edit().putString("review", encode(load(c).filterNot { it == item })).apply() }
}

@Composable
fun ReviewCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val added = Wallets.added(ctx)
    val items = remember(tick, added) { ReviewStore.load(ctx).filter { Wallets.detect(it.sender, it.body) in added } }
    if (items.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.c(0xFFFFF6E0)).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("⚠ رسائل محتاجة مراجعتك (${items.size})", fontWeight = FontWeight.Bold, color = Color(0xFF8A5A00)); Spacer(Modifier.width(8.dp)); InfoDot("⚠ رسائل محتاجة مراجعتك", "رسائل مش واضحة فمتأكدش منها بدل ما يخمّن. راجعها وصنفها بنفسك.") }
        Text("مش متأكدين إنها دخل ولا صرف، فمحسبناهاش. اختار بنفسك." + (ReviewStore.dropped(ctx).takeIf { it > 0 }?.let { " (فيه $it رسالة قديمة اتشالت من القايمة لأنها زادت عن ٢٠٠)" } ?: ""), fontSize = 11.sp, color = Color(0xFF8A5A00))
        items.take(3).forEach { it0 ->
            val amt = Parser.firstAmount(it0.body)
            Column(Modifier.padding(top = 8.dp)) {
                Text(it0.body.take(160), fontSize = 12.sp, color = Th.c(0xFF3D5A54))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun put(type: String) { if (amt == null) return; Learn.record(ctx, it0.sender, it0.body, type); scope.launch { withContext(Dispatchers.IO) { ReviewDecision.decide(ctx, it0, type, amt) }; tick++ } }
                    if (amt != null) { TextButton(onClick = { put("IN") }) { Text("دخل %,.2f".format(Locale.US, amt), fontSize = 11.sp) }; TextButton(onClick = { put("OUT") }) { Text("صرف %,.2f".format(Locale.US, amt), fontSize = 11.sp) } }
                    TextButton(onClick = { Learn.record(ctx, it0.sender, it0.body, "IGN"); ReviewStore.remove(ctx, it0); tick++ }) { Text("تجاهل", fontSize = 11.sp, color = Th.c(0xFFE5484D)) }
                }
            }
        }
    }
}

object ReviewDecision {
    /** Saves the user's explicit In/Out choice. The message balance is applied only if the row was really saved; the review item is removed only after a successful save. */
    /** Test hook to force a failed save. */
    @Volatile var insertOverride: (suspend (Tx) -> Long)? = null
    suspend fun decide(c: Context, item: ReviewItem, type: String, amt: Double): Boolean {
        val id = try {
            val t = Tx(amount = amt, type = type, party = "", sender = item.sender, body = item.body, date = item.date, phone = Prefs.phone(c))
            insertOverride?.invoke(t) ?: AppDb.get(c).dao().insert(t)
        } catch (e: Exception) { return false }
        if (id > 0) runCatching { Importer.balance(c, item.sender, item.body, item.date) }
        ReviewStore.remove(c, item)
        return true
    }
}

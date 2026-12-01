package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** حالة استيراد الرسائل من تنبيه فرق الرصيد: بتبان للمستخدم دايمًا (بيقرا / خلص / فشل). */
sealed class ImportState {
    object Idle : ImportState()
    data class Running(val done: Int, val total: Int) : ImportState()
    data class Done(val newCount: Int, val scanned: Int, val skips: Map<String, Int> = emptyMap()) : ImportState()
    data class Failed(val reason: String) : ImportState()
}

object ImportRun {
    val state = mutableStateOf<ImportState>(ImportState.Idle)
    /** المحافظ اللي كان فيها فرق وقت الضغط، عشان نقول أنهي فرق اتقفل. */
    var gapWalletsBefore: Set<String> = emptySet()

    fun closedWallets(before: Set<String>, now: Set<String>): List<String> = (before - now).sorted()

    fun skipLine(m: Map<String, Int>): String {
        val parts = ArrayList<String>()
        m["ad"]?.takeIf { it > 0 }?.let { parts.add("$it إعلان أو رمز تحقق") }
        m["failed"]?.takeIf { it > 0 }?.let { parts.add("$it عملية فاشلة") }
        m["balance"]?.takeIf { it > 0 }?.let { parts.add("$it رسالة رصيد بس") }
        m["other"]?.takeIf { it > 0 }?.let { parts.add("$it رسالة مش مالية") }
        m["dupOrReview"]?.takeIf { it > 0 }?.let { parts.add("$it اتسجلت قبل كده أو في المراجعة") }
        return if (parts.isEmpty()) "" else "اللي اتخطيناه: " + parts.joinToString("، ")
    }

    fun label(s: ImportState): String = when (s) {
        is ImportState.Idle -> ""
        is ImportState.Running -> if (s.total > 0) "جاري القراءة... ${s.done} من ${s.total}" else "جاري القراءة..."
        is ImportState.Done -> if (s.newCount == 0) "خلصنا: قرينا ${s.scanned} رسالة ومفيش عمليات جديدة" else "لقينا ${s.newCount} رسالة جديدة من ${s.scanned} اتقرت"
        is ImportState.Failed -> "الاستيراد فشل: ${s.reason}"
    }

    fun fraction(s: ImportState.Running): Float = if (s.total <= 0) 0f else (s.done.toFloat() / s.total).coerceIn(0f, 1f)

    /** بيشغّل الاستيراد (مرة واحدة في نفس الوقت) ويحدّث الحالة. [import] بيرجّع عدد الجديد. */
    suspend fun run(skips: () -> Map<String, Int> = { emptyMap() }, import: suspend ((Int, Int) -> Unit) -> Int) {
        if (state.value is ImportState.Running) return
        state.value = ImportState.Running(0, 0)
        var scanned = 0
        try {
            val n = withContext(Dispatchers.IO) {
                import { d, t -> scanned = d; state.value = ImportState.Running(d, t) }
            }
            state.value = ImportState.Done(n, scanned, skips())
        } catch (e: Throwable) {
            state.value = ImportState.Failed(e.message ?: "خطأ غير معروف")
        }
    }
}

/** الجزء اللي بيتحط تحت تنبيه فرق الرصيد: زرار + تقدم + نتيجة. */
@Composable
fun ImportGapAction(state: ImportState, onImport: () -> Unit) {
    val running = state is ImportState.Running
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (running) Color(0xFF8FBFAE) else Color(0xFF0B9E6F)).clickable(enabled = !running, onClick = onImport).padding(vertical = 11.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(if (running) "جاري القراءة..." else "📥 استورد الرسائل الناقصة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        ImportStatus(state)
    }
}

/** شريط التقدم + سطر النتيجة. */
@Composable
fun ImportStatus(state: ImportState) {
    Column(Modifier.fillMaxWidth()) {
        if (state is ImportState.Running) {
            Spacer(Modifier.height(6.dp))
            if (state.total > 0) LinearProgressIndicator(progress = { ImportRun.fraction(state) }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF0B9E6F))
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF0B9E6F))
        }
        if (state !is ImportState.Idle) {
            Spacer(Modifier.height(4.dp))
            Text(ImportRun.label(state), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = if (state is ImportState.Failed) Color(0xFFC62828) else Color(0xFF9A4A00))
            if (state is ImportState.Done) ImportRun.skipLine(state.skips).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 11.sp, color = Color(0xFF667085)) }
        }
    }
}

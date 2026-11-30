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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

data class Goal(val name: String, val target: Double, val saved: Double)

object Goals {
    fun encode(l: List<Goal>): String = l.joinToString("\n") { it.name.replace('\t', ' ').replace('\n', ' ') + "\t" + it.target + "\t" + it.saved }
    fun decode(s: String): List<Goal> = s.lines().mapNotNull { ln ->
        val p = ln.split('\t'); val t = p.getOrNull(1)?.toDoubleOrNull(); val v = p.getOrNull(2)?.toDoubleOrNull()
        if (p.size == 3 && t != null && v != null) Goal(p[0], t, v) else null
    }
    fun load(c: Context) = decode(c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getString("goals", "") ?: "")
    fun save(c: Context, l: List<Goal>) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putString("goals", encode(l)).apply()
    fun percent(g: Goal): Int = if (g.target <= 0) 0 else Math.min(100, (100 * g.saved / g.target).toInt())
}

@Composable
fun GoalsCard() {
    val ctx = LocalContext.current
    var goals by remember { mutableStateOf(Goals.load(ctx)) }
    var dlg by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf(-1) }
    var n by remember { mutableStateOf("") }
    var t by remember { mutableStateOf("") }
    fun upd(l: List<Goal>) { goals = l; Goals.save(ctx, l) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎯 أهداف التوفير", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); InfoDot("🎯 أهداف التوفير", "مبالغ بتحددها وبتزودها بنفسك. الأرقام هنا مش بتتخصم من رصيد أي محفظة.")
            TextButton(onClick = { n = ""; t = ""; dlg = true }) { Text("هدف جديد") }
        }
        if (goals.isEmpty()) Text("حدد هدف (موبايل، سفر...) وتابع تقدمك.", fontSize = 11.sp, color = Color.Gray)
        goals.forEachIndexed { i, g ->
            val p = Goals.percent(g)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(g.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("%,.0f / %,.0f ج (%d%%)".format(Locale.US, g.saved, g.target, p), fontSize = 11.sp, color = if (p >= 100) Color(0xFF0B9E6F) else Color.Gray)
                TextButton(onClick = { n = ""; t = ""; addTo = i }) { Text("＋", fontSize = 14.sp) }
                TextButton(onClick = { upd(goals.filterIndexed { j, _ -> j != i }) }) { Text("حذف", fontSize = 11.sp, color = Th.c(0xFFE5484D)) }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Th.c(0xFFE8EFEC))) { Box(Modifier.fillMaxWidth((p / 100f).coerceAtLeast(0.02f)).fillMaxHeight().background(Color(0xFF0B9E6F))) }
            if (p >= 100) Text("🎉 حققت الهدف", fontSize = 11.sp, color = Color(0xFF0B9E6F))
        }
    }
    if (dlg) AlertDialog(onDismissRequest = { dlg = false }, title = { Text("هدف جديد") },
        text = { Column { OutlinedTextField(n, { n = it }, singleLine = true, label = { Text("اسم الهدف") }); OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("المبلغ المطلوب (ج.م)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) } },
        confirmButton = { TextButton(onClick = { val v = t.toDoubleOrNull() ?: 0.0; if (n.isNotBlank() && v > 0) upd(goals + Goal(n.trim(), v, 0.0)); dlg = false }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { dlg = false }) { Text("إلغاء") } })
    if (addTo >= 0) AlertDialog(onDismissRequest = { addTo = -1 }, title = { Text("أضف مبلغ لـ ${goals.getOrNull(addTo)?.name ?: ""}") },
        text = { OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("المبلغ (ج.م)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
        confirmButton = { TextButton(onClick = { val v = t.toDoubleOrNull() ?: 0.0; val i = addTo; if (v > 0 && i in goals.indices) upd(goals.mapIndexed { j, g -> if (j == i) g.copy(saved = g.saved + v) else g }); addTo = -1 }) { Text("إضافة") } },
        dismissButton = { TextButton(onClick = { addTo = -1 }) { Text("إلغاء") } })
}

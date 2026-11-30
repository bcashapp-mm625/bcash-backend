package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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

/** قواعد تصنيف المستخدم (36): الكلمة → التصنيف. محلية على الموبايل. */
object CatRules {
    private const val RS = '\u001e'; private const val US = '\u001f'
    fun encode(l: List<Pair<String, String>>) = l.joinToString(RS.toString()) { it.first.replace(RS, ' ').replace(US, ' ') + US + it.second }
    fun decode(s: String): List<Pair<String, String>> = s.split(RS).mapNotNull { r -> val p = r.split(US); if (p.size == 2 && p[0].isNotBlank()) p[0] to p[1] else null }
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun load(c: Context) { Category.custom = decode(sp(c).getString("cat_rules", "") ?: "") }
    fun save(c: Context, l: List<Pair<String, String>>) { sp(c).edit().putString("cat_rules", encode(l.take(100))).apply(); Category.custom = l.take(100) }
}

@Composable
fun CatRulesCard() {
    val ctx = LocalContext.current
    var rules by remember { mutableStateOf(Category.custom) }
    var key by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(Category.names[0]) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text("🏷 قواعد التصنيف", fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); InfoDot("🏷 قواعد التصنيف", "قواعد بتحددها: لو الجهة فيها كلمة معينة تتصنف تلقائيا. القواعد بتتطبق على جهازك.") }
        Text("لو اسم الطرف أو المرسل فيه الكلمة دي، التصنيف يبقى اللي تختاره (أقوى من التصنيف التلقائي).", fontSize = 10.sp, color = Color.Gray)
        rules.forEach { r -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.first + "  ←  " + r.second, Modifier.weight(1f), fontSize = 12.sp)
            TextButton(onClick = { val n = rules - r; CatRules.save(ctx, n); rules = n }) { Text("حذف", fontSize = 11.sp, color = Color(0xFFC62828)) }
        } }
        OutlinedTextField(key, { key = it }, label = { Text("الكلمة (اسم تاجر أو شخص)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Category.names.forEach { n -> FilterChip(cat == n, { cat = n }, { Text(n, fontSize = 11.sp) }) } }
        Button(enabled = key.trim().length >= 2, onClick = { val n = rules.filterNot { it.first.equals(key.trim(), true) } + (key.trim() to cat); CatRules.save(ctx, n); rules = n; key = "" }) { Text("إضافة قاعدة") }
    }
}

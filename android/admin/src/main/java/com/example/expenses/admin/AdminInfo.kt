package com.example.expenses.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import androidx.compose.material3.Checkbox
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AInfo(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.size(20.dp).clip(CircleShape).background(Color(0xFF254A3B)).clickable(onClickLabel = "افتح الشرح") { open = true }.semantics { contentDescription = "شرح: $title" }, contentAlignment = Alignment.Center) {
        Text("i", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3DDC97))
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, confirmButton = { TextButton(onClick = { open = false }) { Text("تمام") } },
        title = { Text(title, fontWeight = FontWeight.Bold) }, text = { Text(text, fontSize = 14.sp) })
}

@Composable
fun ASection(title: String, info: String, startOpen: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    ALayout.load(LocalContext.current)
    if (ALayout.isHidden(title)) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp)); AInfo(title, info)
            Spacer(Modifier.weight(1f)); Text(if (open) "▾" else "◂", color = Color(0xFFB7C3D9))
        }
        if (open) content()
    }
}

object Layout2 {
    private val order = mutableStateListOf<String>()
    private var loaded = false
    private fun sp(c: Context) = c.getSharedPreferences("alayout", Context.MODE_PRIVATE)
    fun load(c: Context) { if (!loaded) { loaded = true; sp(c).getString("order", null)?.let { order.addAll(it.split("|")) } } }
    fun ordered(def: List<String>): List<String> = order.filter { it in def } + def.filter { it !in order }
    fun move(c: Context, def: List<String>, t: String, d: Int) {
        val cur = ordered(def).toMutableList(); val i = cur.indexOf(t); val k = i + d
        if (i < 0 || k < 0 || k >= cur.size) return
        cur.removeAt(i); cur.add(k, t); order.clear(); order.addAll(cur)
        sp(c).edit().putString("order", cur.joinToString("|")).apply()
    }
    fun reset(c: Context) { order.clear(); sp(c).edit().remove("order").apply() }
}

fun ahs(f: @Composable () -> Unit): @Composable () -> Unit = f

object ALayout {
    private val hidden = mutableStateListOf<String>()
    private var loaded = false
    private fun sp(c: Context) = c.getSharedPreferences("alayout", Context.MODE_PRIVATE)
    fun load(c: Context) { if (!loaded) { loaded = true; hidden.addAll(sp(c).getStringSet("hidden", emptySet())!!) } }
    fun resetHidden(c: Context) { hidden.clear(); sp(c).edit().putStringSet("hidden", emptySet()).apply() }
    fun isHidden(t: String) = t in hidden
    fun toggle(c: Context, t: String) { if (t in hidden) hidden.remove(t) else hidden.add(t); sp(c).edit().putStringSet("hidden", hidden.toSet()).apply() }
}

@Composable
fun ACustomize(titles: List<String>) {
    val ctx = LocalContext.current
    ALayout.load(ctx); Layout2.load(ctx)
    var open by remember { mutableStateOf(false) }
    Text("⚙ تخصيص الشاشة", Modifier.clickable { open = true }.padding(vertical = 6.dp), color = Color(0xFF3DDC97), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    if (open) AlertDialog(onDismissRequest = { open = false }, confirmButton = { TextButton(onClick = { open = false }) { Text("تم") } },
        dismissButton = { TextButton(onClick = { ALayout.resetHidden(ctx); Layout2.reset(ctx) }) { Text("رجّع الافتراضي") } },
        title = { Text("إظهار وترتيب الأقسام", fontWeight = FontWeight.Bold) },
        text = { Column {
            Text("علّم على الأقسام اللي عايز تشوفها. الإخفاء مش بيمسح بيانات.", fontSize = 12.sp)
            Layout2.ordered(titles).forEach { t -> Row(Modifier.fillMaxWidth().clickable { ALayout.toggle(ctx, t) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = !ALayout.isHidden(t), onCheckedChange = { ALayout.toggle(ctx, t) }); Text(t, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("▲", Modifier.clickable { Layout2.move(ctx, titles, t, -1) }.padding(8.dp)); Text("▼", Modifier.clickable { Layout2.move(ctx, titles, t, 1) }.padding(8.dp)) } }
        } })
}

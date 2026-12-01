package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Checkbox
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** أيقونة ⓘ: بالضغط تفتح شرح بسيط بالعربي. */
@Composable
fun InfoDot(title: String, text: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.size(20.dp).clip(CircleShape).background(Th.c(0xFFE3F6EF)).clickable(onClickLabel = "افتح الشرح") { open = true }.semantics { contentDescription = "شرح: $title" }, contentAlignment = Alignment.Center) {
        Text("i", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color(0xFF0F9D6B))
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text("تمام") } },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text, fontSize = 14.sp) }
    )
}

/** إخفاء الأقسام (محفوظ على الجهاز). */
object Layout {
    private val hidden = mutableStateListOf<String>()
    private var loaded = false
    private fun sp(c: Context) = c.getSharedPreferences("layout", Context.MODE_PRIVATE)
    fun load(c: Context) { if (!loaded) { loaded = true; hidden.addAll(sp(c).getStringSet("hidden", emptySet())!!); sp(c).all.forEach { (k, v) -> if (k.startsWith("order_") && v is String) orders[k.removePrefix("order_")] = v.split("|") } } }
    fun ordered(key: String, def: List<String>): List<String> {
        val saved = orders[key] ?: return def
        return saved.filter { it in def } + def.filter { it !in saved }
    }
    val orders = mutableStateMapOf<String, List<String>>()
    fun move(c: Context, key: String, def: List<String>, t: String, d: Int) {
        val cur = ordered(key, def).toMutableList(); val i = cur.indexOf(t); val k = i + d
        if (i < 0 || k < 0 || k >= cur.size) return
        cur.removeAt(i); cur.add(k, t); orders[key] = cur
        sp(c).edit().putString("order_$key", cur.joinToString("|")).apply()
    }
    fun reset(c: Context, key: String, titles: List<String>) {
        hidden.removeAll(titles.toSet()); if (key.isNotEmpty()) { orders.remove(key); sp(c).edit().remove("order_$key").apply() }
        sp(c).edit().putStringSet("hidden", hidden.toSet()).apply()
    }
    fun isHidden(t: String) = t in hidden
    fun toggle(c: Context, t: String) { if (t in hidden) hidden.remove(t) else hidden.add(t); sp(c).edit().putStringSet("hidden", hidden.toSet()).apply() }
}

@Composable
fun CustomizeButton(titles: List<String>, orderKey: String = "", allowHide: Boolean = true) {
    val ctx = LocalContext.current
    Layout.load(ctx)
    var open by remember { mutableStateOf(false) }
    Text("⚙ تخصيص الشاشة", Modifier.padding(horizontal = 18.dp, vertical = 6.dp).clickable { open = true }, color = androidx.compose.ui.graphics.Color(0xFF0F9D6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text("تم") } },
        dismissButton = { TextButton(onClick = { Layout.reset(ctx, orderKey, titles) }) { Text("رجّع الافتراضي") } },
        title = { Text("إظهار وترتيب الأقسام", fontWeight = FontWeight.Bold) },
        text = { Column {
            Text("علّم على الأقسام اللي عايز تشوفها. الإخفاء مش بيمسح أي بيانات.", fontSize = 12.sp, color = Th.muted)
            (if (orderKey.isNotEmpty()) Layout.ordered(orderKey, titles) else titles).forEach { t -> Row(Modifier.fillMaxWidth().clickable { Layout.toggle(ctx, t) }, verticalAlignment = Alignment.CenterVertically) {
                if (allowHide) Checkbox(checked = !Layout.isHidden(t), onCheckedChange = { Layout.toggle(ctx, t) }); Text(t, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = if (allowHide) 0.dp else 8.dp))
                if (orderKey.isNotEmpty()) { Text("▲", Modifier.clickable { Layout.move(ctx, orderKey, titles, t, -1) }.padding(8.dp)); Text("▼", Modifier.clickable { Layout.move(ctx, orderKey, titles, t, 1) }.padding(8.dp)) } } }
        } }
    )
}

/** حالة فتح/قفل الأقسام المحفوظة (محفوظة على الجهاز زي الإخفاء). */
object SectionPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("layout", Context.MODE_PRIVATE)
    fun isOpen(c: Context, key: String, def: Boolean): Boolean = runCatching { sp(c).getBoolean("open_$key", def) }.getOrDefault(def)
    fun setOpen(c: Context, key: String, v: Boolean) { runCatching { sp(c).edit().putBoolean("open_$key", v).apply() } }
}

/** قسم بعنوان وأيقونة شرح، ممكن يتقفل. لو stateKey موجود، حالة الفتح بتتحفظ على الجهاز. */
@Composable
fun Section(title: String, info: String, startOpen: Boolean = true, stateKey: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val ctx = LocalContext.current
    var open by remember(stateKey) { mutableStateOf(if (stateKey == null) startOpen else SectionPrefs.isOpen(ctx, stateKey, startOpen)) }
    Layout.load(ctx)
    if (Layout.isHidden(title)) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { val nv = !open; open = nv; if (stateKey != null) SectionPrefs.setOpen(ctx, stateKey, nv) }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, color = Th.ink, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            InfoDot(title, info)
            Spacer(Modifier.weight(1f))
            Text(if (open) "▾" else "◂", color = Th.muted)
        }
        if (open) content()
    }
}

fun hs(f: @Composable () -> Unit): @Composable () -> Unit = f

package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** الوضع الداكن: 0 تلقائي (حسب النظام) 1 فاتح 2 داكن */
object Th {
    val mode = mutableStateOf(0)
    val sysDark = mutableStateOf(false)
    val arabicDigits = mutableStateOf(false)
    /** يحول الأرقام لعربية (٠١٢) لو المستخدم اختار كده. الفاصلة العشرية تبقى ٫ والآلاف ٬ */
    fun digits(s: String): String = if (!arabicDigits.value) s else s.map { if (it in '0'..'9') '٠' + (it - '0') else if (it == '.') '٫' else if (it == ',') '٬' else it }.joinToString("")
    fun setDigits(c: Context, v: Boolean) { arabicDigits.value = v; c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putBoolean("ardigits", v).apply() }
    fun load(c: Context) { arabicDigits.value = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getBoolean("ardigits", false); mode.value = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getInt("theme", 0) }
    fun save(c: Context, m: Int) { mode.value = m; c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putInt("theme", m).apply() }
    val dark: Boolean get() = mode.value == 2 || (mode.value == 0 && sysDark.value)
    val card: Color get() = if (dark) Color(0xFF1F2B28) else Color.White
    val bg: Color get() = if (dark) Color(0xFF111816) else Color(0xFFF4F7F6)
    val ink: Color get() = if (dark) Color(0xFFE6F0EC) else Color(0xFF16302B)
    val muted: Color get() = if (dark) Color(0xFF9DB5AE) else Color(0xFF6B8580)
    /** لون فاتح (خلفية/إطار) بيتحول لنسخة غامقة في الوضع الداكن. الألوان المشبعة والغامقة زي ما هي. */
    fun c(v: Long): Color {
        val col = Color(v)
        if (!dark) return col
        return if (col.luminance() > 0.6f) {
            val base = Color(0xFF17201D)
            Color(base.red * .78f + col.red * .22f, base.green * .78f + col.green * .22f, base.blue * .78f + col.blue * .22f)
        } else if (col.luminance() < 0.12f && col.green > col.red) Color(0xFFD6E6E0) else col
    }
}

@Composable
fun ThemeCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val m = Th.mode.value
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Text("🌓 المظهر", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 13.sp, color = Th.ink)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "تلقائي", 1 to "فاتح", 2 to "داكن").forEach { (v, t) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (m == v) Color(0xFF0B9E6F) else Th.c(0xFFE8EFEC)).clickable { Th.save(ctx, v) }.padding(vertical = 10.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(t, fontSize = 12.sp, color = if (m == v) Color.White else Th.ink)
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "أرقام 123", true to "أرقام ١٢٣").forEach { (v, t) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (Th.arabicDigits.value == v) Color(0xFF0B9E6F) else Th.c(0xFFE8EFEC)).clickable { Th.setDigits(ctx, v) }.padding(vertical = 10.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(t, fontSize = 12.sp, color = if (Th.arabicDigits.value == v) Color.White else Th.ink)
                }
            }
        }
    }
}

/** ألوان وترتيب المحافظ (تخصيص المستخدم، محلي) */
object WPref {
    val ver = mutableStateOf(0)
    val palette = listOf(0xFFE60000, 0xFFFF7900, 0xFFF59F00, 0xFF0B9E6F, 0xFF00A651, 0xFF339AF0, 0xFF4C5FD5, 0xFF7C5CFC, 0xFFD6336C, 0xFF495057)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun color(c: Context, name: String): Color? { ver.value; val v = sp(c).getLong("wcol_$name", 0L); return if (v == 0L) null else Color(v) }
    fun setColor(c: Context, name: String, v: Long?) { sp(c).edit().apply { if (v == null) remove("wcol_$name") else putLong("wcol_$name", v) }.apply(); ver.value++ }
    fun order(c: Context): List<String> { ver.value; return (sp(c).getString("worder", "") ?: "").split("|").filter { it.isNotBlank() } }
    fun sorted(c: Context, ws: List<String>): List<String> { val o = order(c); return ws.sortedWith(compareBy({ val i = o.indexOf(it); if (i < 0) Int.MAX_VALUE else i }, { it })) }
    fun move(c: Context, all: List<String>, name: String, dir: Int) {
        val l = sorted(c, all).toMutableList(); val i = l.indexOf(name); val j = i + dir
        if (i < 0 || j < 0 || j >= l.size) return
        l.removeAt(i); l.add(j, name)
        sp(c).edit().putString("worder", l.joinToString("|")).apply(); ver.value++
    }
}

package com.example.expenses

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject

/** دمج/إعادة تسمية الأطراف: كل عملية باسم الطرف ده بتتعرض بالاسم الجديد (اختيار المستخدم). */
object Alias {
    val ver = mutableStateOf(0)
    @Volatile private var map: Map<String, String> = emptyMap()
    fun key(s: String) = s.trim().lowercase()
    fun load(c: Context) {
        val o = runCatching { JSONObject(c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getString("aliases", "{}") ?: "{}") }.getOrDefault(JSONObject())
        map = o.keys().asSequence().associateWith { o.getString(it) }
    }
    fun apply(party: String): String { ver.value; return map[key(party)] ?: party }
    fun set(c: Context, party: String, name: String) {
        val m = map.toMutableMap()
        if (name.isBlank() || key(name) == key(party)) m.remove(key(party)) else m[key(party)] = name.trim()
        map = m
        c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putString("aliases", JSONObject(m as Map<*, *>).toString()).apply(); ver.value++
    }
    fun all(): Map<String, String> = map
}

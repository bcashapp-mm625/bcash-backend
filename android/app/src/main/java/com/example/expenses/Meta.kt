package com.example.expenses

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/** ملاحظات ووسوم لكل عملية + فلاتر محفوظة (محلي بس). المفتاح ثابت حتى بعد إعادة الاستيراد. */
object TxMeta {
    val ver = mutableStateOf(0)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun key(t: Tx) = "${t.date}|${t.amount}|${t.sender}"
    private fun all(c: Context): JSONObject = runCatching { JSONObject(sp(c).getString("txmeta", "{}") ?: "{}") }.getOrDefault(JSONObject())
    fun note(c: Context, t: Tx): String { ver.value; return all(c).optJSONObject(key(t))?.optString("n", "") ?: "" }
    fun tags(c: Context, t: Tx): List<String> {
        ver.value
        val a = all(c).optJSONObject(key(t))?.optJSONArray("t") ?: return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }
    fun set(c: Context, t: Tx, note: String, tags: List<String>) {
        val o = all(c)
        if (note.isBlank() && tags.isEmpty()) o.remove(key(t))
        else o.put(key(t), JSONObject().put("n", note.trim()).put("t", JSONArray(tags.map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct())))
        sp(c).edit().putString("txmeta", o.toString()).apply(); ver.value++
    }
    fun allTags(c: Context): List<String> {
        ver.value
        val o = all(c); val s = linkedSetOf<String>()
        o.keys().forEach { k -> o.optJSONObject(k)?.optJSONArray("t")?.let { a -> for (i in 0 until a.length()) s.add(a.getString(i)) } }
        return s.toList()
    }
    val presets = listOf("شغل", "عيلة", "سفر", "هدية", "مهم", "ديون")

    // فلاتر محفوظة: اسم، بحث، محفظة، وسم
    data class Filter(val name: String, val q: String, val wallet: String, val tag: String)
    fun filters(c: Context): List<Filter> {
        ver.value
        val a = runCatching { JSONArray(sp(c).getString("sfilters", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Filter(o.optString("name"), o.optString("q"), o.optString("w"), o.optString("t")) }
    }
    fun saveFilter(c: Context, f: Filter) {
        val l = filters(c).filter { it.name != f.name } + f
        sp(c).edit().putString("sfilters", JSONArray(l.map { JSONObject().put("name", it.name).put("q", it.q).put("w", it.wallet).put("t", it.tag) }).toString()).apply(); ver.value++
    }
    fun deleteFilter(c: Context, name: String) {
        val l = filters(c).filter { it.name != name }
        sp(c).edit().putString("sfilters", JSONArray(l.map { JSONObject().put("name", it.name).put("q", it.q).put("w", it.wallet).put("t", it.tag) }).toString()).apply(); ver.value++
    }
}

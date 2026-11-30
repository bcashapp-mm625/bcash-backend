package com.example.expenses

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

data class WalletInfo(val name: String, val ussd: String?, val hint: String)

object Wallets {
    /** بيزيد لما المستخدم يضيف رقم/محفظة عشان الشاشات تتحدث */
    val version = androidx.compose.runtime.mutableStateOf(0)
    /** المحافظ اللي المستخدم ضافها بنفسه (ليها رقم واحد على الأقل). غير كده مفيش محفظة بتظهر. */
    fun added(c: Context): Set<String> {
        version.value
        val o = runCatching { JSONObject(c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getString("wnums", "{}") ?: "{}") }.getOrDefault(JSONObject())
        return o.keys().asSequence().filter { (o.optJSONArray(it)?.length() ?: 0) > 0 }.toSet()
    }

    val all = listOf(
        WalletInfo("فودافون كاش", "*9*13#", "هيطلب الرقم السري للمحفظة"),
        WalletInfo("اتصالات كاش (e&)", "*777*4#", "رصيد المحفظة"),
        WalletInfo("أورنج كاش", "#7115#", "اختار 4 (حسابي) ثم الاستعلام عن الرصيد"),
        WalletInfo("WE Pay", "*7#", "قائمة المحفظة ثم الاستعلام عن الرصيد"),
        WalletInfo("إنستاباي", null, "مفيش كود USSD، افتح تطبيق إنستاباي أو اكتب الرصيد يدوي"),
        WalletInfo("أخرى", null, "اكتب الرصيد يدوي أو لو وصلتك رسالة رصيد هتتسجل لوحدها")
    )

    /** يحدد المحفظة من اسم المرسل/نص الرسالة */
    fun detect(sender: String, body: String): String {
        Banks.detect(sender)?.let { return it }
        val s = (sender + " " + body).lowercase()
        return when {
            Regex("vodafone|فودافون|vf[- ]?cash|\\bvf\\b").containsMatchIn(s) -> all[0].name
            Regex("etisalat|اتصالات|e&").containsMatchIn(s) -> all[1].name
            Regex("orange|اورنج|أورنج|اورانج").containsMatchIn(s) -> all[2].name
            Regex("we ?pay|wepay|المصرية للاتصالات|\\bwe\\b|\\bte ?data\\b|تي ?اي ?داتا").containsMatchIn(s) -> all[3].name
            Regex("insta ?pay|انستا ?باي|إنستاباي").containsMatchIn(s) -> all[4].name
            else -> sender.ifBlank { all[5].name }
        }
    }

    fun dial(c: Context, code: String) {
        val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(i) }
    }

    // ---- stored balances (wallet -> amount, ts) ----
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun load(c: Context): Map<String, Pair<Double, Long>> {
        val o = runCatching { JSONObject(sp(c).getString("balances", "{}") ?: "{}") }.getOrDefault(JSONObject())
        return o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { it.getDouble("a") to it.getLong("t") } }
    }

    /** آخر رصيد بس: لو التاريخ أقدم من المسجل يتجاهل (مفيش جمع ولا تكرار) */
    @Synchronized
    fun set(c: Context, wallet: String, amount: Double, ts: Long): Boolean {
        val o = runCatching { JSONObject(sp(c).getString("balances", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val old = o.optJSONObject(wallet)
        if (old != null && old.getLong("t") > ts) return false
        o.put(wallet, JSONObject().put("a", amount).put("t", ts))
        sp(c).edit().putString("balances", o.toString()).apply()
        return true
    }

    // ---- أرقام يدوية لكل مزود ----
    fun numbers(c: Context, wallet: String): List<String> {
        val o = runCatching { JSONObject(sp(c).getString("wnums", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val a = o.optJSONArray(wallet) ?: return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }
    fun totalNumbers(c: Context): Int { val o = runCatching { JSONObject(sp(c).getString("wnums", "{}") ?: "{}") }.getOrDefault(JSONObject()); return o.keys().asSequence().sumOf { o.optJSONArray(it)?.length() ?: 0 } }
    @Synchronized
    fun addNumber(c: Context, wallet: String, num: String) {
        val n = num.filter { it.isDigit() || it == '+' }
        if (n.length < 8) return
        val o = runCatching { JSONObject(sp(c).getString("wnums", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val cur = numbers(c, wallet).toMutableList(); if (n !in cur) cur.add(n)
        o.put(wallet, org.json.JSONArray(cur)); sp(c).edit().putString("wnums", o.toString()).apply(); version.value++
    }

    @Synchronized
    private fun saveNums(c: Context, o: JSONObject) { sp(c).edit().putString("wnums", o.toString()).apply(); version.value++ }
    private fun nums(c: Context) = runCatching { JSONObject(sp(c).getString("wnums", "{}") ?: "{}") }.getOrDefault(JSONObject())
    @Synchronized
    fun removeNumber(c: Context, wallet: String, num: String) {
        val o = nums(c); val cur = numbers(c, wallet).filter { it != num }
        if (cur.isEmpty()) o.remove(wallet) else o.put(wallet, org.json.JSONArray(cur))
        saveNums(c, o)
    }
    @Synchronized
    fun editNumber(c: Context, wallet: String, old: String, new: String) {
        val n = new.filter { it.isDigit() || it == '+' }; if (n.length < 8) return
        val o = nums(c); val cur = numbers(c, wallet).map { if (it == old) n else it }.distinct()
        o.put(wallet, org.json.JSONArray(cur)); saveNums(c, o)
    }
    @Synchronized
    fun removeWallet(c: Context, wallet: String) { val o = nums(c); o.remove(wallet); saveNums(c, o) }

    /** إضافة بنك/مرسل كمصدر: بنخزن معرف المرسل بدل رقم */
    @Synchronized
    fun addSource(c: Context, name: String, senderId: String) {
        val o = nums(c); val cur = numbers(c, name).toMutableList(); if (senderId !in cur) cur.add(senderId)
        o.put(name, org.json.JSONArray(cur)); saveNums(c, o)
    }

    // ---- أرشفة (بدل الحذف) ورصيد افتتاحي ----
    private fun arch(c: Context) = runCatching { JSONObject(sp(c).getString("wnums_arch", "{}") ?: "{}") }.getOrDefault(JSONObject())
    fun archived(c: Context): List<String> = arch(c).keys().asSequence().toList().sorted()
    @Synchronized
    fun archive(c: Context, wallet: String) {
        val o = nums(c); val a = arch(c); val cur = o.optJSONArray(wallet) ?: return
        a.put(wallet, cur); sp(c).edit().putString("wnums_arch", a.toString()).apply(); o.remove(wallet); saveNums(c, o)
    }
    @Synchronized
    fun restore(c: Context, wallet: String) {
        val a = arch(c); val cur = a.optJSONArray(wallet) ?: return
        val o = nums(c); o.put(wallet, cur); a.remove(wallet); sp(c).edit().putString("wnums_arch", a.toString()).apply(); saveNums(c, o)
    }
    /** رصيد افتتاحي: بيتسجل بتاريخ قديم، فأي رسالة رصيد حقيقية بعده بتكسب عليه. مبيغيرش رصيد موجود. */
    fun setOpening(c: Context, wallet: String, amount: Double): Boolean = if (load(c).containsKey(wallet)) false else set(c, wallet, amount, 1L)
}

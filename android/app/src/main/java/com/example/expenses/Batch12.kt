package com.example.expenses

import android.content.Context

/** قواعد قراءة رسائل بيحدثها الأدمن من السيرفر. بتتجرب بس لو القارئ الأساسي معرفش الرسالة. */
object RemoteRules {
    data class Rule(val name: String, val rx: Regex, val type: String, val amountGroup: Int, val partyGroup: Int)
    @Volatile private var rules: List<Rule> = emptyList()

    /** CharSequence بيعد كل قراءة حرف: لو الـ regex دخل في backtracking طويل بيتقطع. */
    private class Limited(private val s: String, private var budget: Int) : CharSequence {
        override val length: Int get() = s.length
        override fun get(index: Int): Char { if (--budget < 0) throw IllegalStateException("step limit"); return s[index] }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = s.substring(startIndex, endIndex)
        override fun toString(): String = s
    }
    const val STEP_LIMIT = 20_000

    private val nested = Regex("\\([^)]*[+*][^)]*\\)[+*{]|\\.\\*.*\\.\\*.*\\.\\*|\\(\\?[=!<]")
    private val literalRun = Regex("[\\u0600-\\u06FFa-zA-Z]{3,}")
    private val hardReject = Regex("otp|رمز|كود|code|password|كلمه السر|كلمة السر|verification|التحقق|pin|cvv|عرض|عروض|offer|promo|خصم حتي|كاش باك|cashback|اربح|اكسب|جايزه|جائزة|مسابقه|مبروك|congrat|prize|كوبون|coupon|http|www\\.|bit\\.ly|اضغط|للاشتراك|لم تتم|فشل|مرفوض|رفض|declined|failed|unsuccessful", RegexOption.IGNORE_CASE)
    private val currency = Regex("جنيه|ج\\.م|جم|egp|\\ble\\b|le ", RegexOption.IGNORE_CASE)

    /** لو true القاعدة ماتتجربش أبدًا على الرسالة دي (بتتغلب على أي قاعدة). */
    fun blocked(raw: String): Boolean {
        if (raw.length > 800) return true
        val k = Classifier.classify(raw)
        if (k != Kind.TRANSACTION && k != Kind.OTHER) return true
        if (hardReject.containsMatchIn(raw)) return true
        return !currency.containsMatchIn(raw)
    }

    /** قاعدة مقبولة: regex قصير، فيه كلمة ثابتة (٣ حروف+)، من غير تكرار متداخل أو lookaround. */
    fun safeRx(rx: String): Boolean = rx.length in 6..200 && literalRun.containsMatchIn(rx) && !nested.containsMatchIn(rx)

    fun parseRules(json: String, allowParty: Boolean = false): List<Rule> {
        val arr = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Rule>()
        for (i in 0 until minOf(arr.length(), 50)) {
            val o = arr.optJSONObject(i) ?: continue
            val rxs = o.optString("rx"); if (!safeRx(rxs)) continue
            val rx = runCatching { Regex(rxs) }.getOrNull() ?: continue
            val type = o.optString("type"); if (type != "IN" && type != "OUT") continue
            val a = o.optInt("amount", 0); if (a < 1) continue
            // أسماء التجار/الأشخاص مش بتتقرأ إلا لو الأدمن سمح بيها صراحة
            out.add(Rule(o.optString("name"), rx, type, a, if (allowParty) o.optInt("party", 0) else 0))
        }
        return out
    }

    private fun digits(s: String) = s.map { ch -> if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch }.joinToString("")

    fun applyWith(list: List<Rule>, raw: String): Parsed? {
        if (list.isEmpty() || blocked(raw)) return null
        val t = digits(raw)
        for (r in list) {
            val m = runCatching { r.rx.find(Limited(t, STEP_LIMIT)) }.getOrNull() ?: continue
            val amt = m.groupValues.getOrNull(r.amountGroup)?.replace(",", "")?.trim()?.toDoubleOrNull() ?: continue
            if (amt <= 0 || amt > 50_000_000) continue
            val party = if (r.partyGroup > 0) m.groupValues.getOrNull(r.partyGroup)?.trim()?.take(40) ?: "" else ""
            return Parsed(amt, r.type, party)
        }
        return null
    }

    fun apply(raw: String): Parsed? = applyWith(rules, raw)

    /**
     * القواعد الفعّالة. مفيش قاعدة بتتطبق غير لو [liveEnabled] اتفتح صراحة بعد مراجعة،
     * والقواعد اللي بتيجي من السيرفر بتتحفظ في مكان منفصل ([KEY_STAGED]) ومش بتتفعّل لوحدها.
     */
    fun load(c: Context) {
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        rules = if (!liveEnabled(c)) emptyList() else parseRules(sp.getString(KEY_ACTIVE, "[]") ?: "[]", RemoteFlags.cached(c).partyNames)
    }

    /** مفتاح التفعيل المحلي. الافتراضي مقفول، ومفيش حاجة بتفتحه من السيرفر. */
    fun liveEnabled(c: Context): Boolean =
        c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getBoolean("rules_live", false)

    /** مسار الـ API للقواعد. لازم يطابق راوت السيرفر /api/v1/parser-rules في routes6.js. */
    const val RULES_PATH = "/api/v1/parser-rules"

    /** القواعد المراجَعة اللي اتفتحت. */
    private const val KEY_ACTIVE = "remote_rules"

    /** اللي نزل من السيرفر ومستني مراجعة. مفيش حاجة بتتكتب فوق [KEY_ACTIVE] هنا. */
    const val KEY_STAGED = "remote_rules_staged"

    /** بينزّل القواعد ويحفظها كمرشحة للمراجعة بس (لازم يتنده من thread خلفي). */
    fun refresh(c: Context) {
        runCatching {
            val r = Api.raw(c, RULES_PATH, "GET", null)
            val arr = r.optJSONArray("rules") ?: return
            c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putString(KEY_STAGED, arr.toString()).apply()
            load(c)
        }
    }
}

package com.example.expenses

/** تحويل داخلي: صرف من محفظة ودخل بنفس المبلغ في محفظة تانية (من محافظك المضافة) خلال 10 دقايق. بيتشال من إجمالي الدخل والصرف عشان ميتعدش مرتين. */
object Transfers {
    /** آخر مجموعة اتكشفت (للعرض في القوايم) */
    @Volatile var current: Set<Long> = emptySet()
    /** لو true: التحويلات الداخلية بتتحسب في الدخل والصرف (الافتراضي: مستبعدة) */
    val count = androidx.compose.runtime.mutableStateOf(false)
    fun load(c: android.content.Context) { count.value = c.getSharedPreferences("bcash", android.content.Context.MODE_PRIVATE).getBoolean("count_internal", false) }
    fun setCount(c: android.content.Context, v: Boolean) { count.value = v; c.getSharedPreferences("bcash", android.content.Context.MODE_PRIVATE).edit().putBoolean("count_internal", v).apply() }
    @Volatile var reversed: Set<Long> = emptySet()
    private val refundRx = Regex("استرداد|استرجاع|ارتجاع|رد مبلغ|عكس العمليه|عكس العملية|الغاء|إلغاء|refund|reversal|reversed|cancel", RegexOption.IGNORE_CASE)
    /** استرجاع: دخل فيه كلمة استرداد/إلغاء بنفس مبلغ صرف سابق في نفس المحفظة خلال 14 يوم. الاتنين بيتشالوا من الإجمالي (العملية اتلغت). */
    fun reversalIds(list: List<Tx>, windowMs: Long = 14L * 86_400_000L): Set<Long> {
        val outs = list.filter { it.type == "OUT" && !it.body.startsWith("[يدوي]") }.sortedBy { it.date }
        val used = HashSet<Long>(); val res = HashSet<Long>()
        for (i in list.filter { it.type == "IN" && refundRx.containsMatchIn(it.body) }.sortedBy { it.date }) {
            val w = Wallets.detect(i.sender, i.body)
            val o = outs.lastOrNull { o -> o.id !in used && Math.abs(o.amount - i.amount) < 0.01 && o.date <= i.date && i.date - o.date <= windowMs && Wallets.detect(o.sender, o.body) == w }
            if (o != null) { used.add(o.id); res.add(o.id); res.add(i.id) }
        }
        return res
    }
    fun internalIds(list: List<Tx>, windowMs: Long = 10 * 60_000L): Set<Long> {
        val outs = list.filter { it.type == "OUT" && !it.body.startsWith("[يدوي]") }.sortedBy { it.date }
        val ins = list.filter { it.type == "IN" && !it.body.startsWith("[يدوي]") }.sortedBy { it.date }
        val used = HashSet<Long>(); val res = HashSet<Long>()
        for (o in outs) {
            val wo = Wallets.detect(o.sender, o.body)
            val m = ins.firstOrNull { i -> i.id !in used && Math.abs(i.amount - o.amount) < 0.01 && Math.abs(i.date - o.date) <= windowMs && Wallets.detect(i.sender, i.body) != wo }
            if (m != null) { used.add(m.id); res.add(o.id); res.add(m.id) }
        }
        return res
    }
}

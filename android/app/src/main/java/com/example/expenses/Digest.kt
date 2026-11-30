package com.example.expenses

import android.content.Context
import java.util.Calendar

object Digest {
    data class Day(val inSum: Double, val outSum: Double, val inCount: Int, val outCount: Int, val topParty: String, val topAmount: Double, val weekAvgOut: Double)

    fun summarize(list: List<Tx>, dayStart: Long): Day {
        val dayEnd = dayStart + 86_400_000L
        val today = list.filter { it.date in dayStart until dayEnd }
        val ins = today.filter { it.type == "IN" }
        val outs = today.filter { it.type == "OUT" }
        val top = outs.groupBy { it.party }.mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }
        val weekOut = list.filter { it.type == "OUT" && it.date >= dayStart - 7 * 86_400_000L && it.date < dayStart }.sumOf { it.amount }
        return Day(ins.sumOf { it.amount }, outs.sumOf { it.amount }, ins.size, outs.size, top?.key ?: "", top?.value ?: 0.0, weekOut / 7)
    }

    fun text(d: Day): String {
        if (d.inCount == 0 && d.outCount == 0) return "مفيش عمليات النهارده."
        val sb = StringBuilder()
        sb.append("صرفت %,.0f ج (%d عملية)".format(d.outSum, d.outCount))
        sb.append(" ودخلك %,.0f ج (%d)".format(d.inSum, d.inCount))
        if (d.topParty.isNotBlank()) sb.append("\nأكتر صرف: ${d.topParty} %,.0f ج".format(d.topAmount))
        if (d.weekAvgOut > 0) {
            val diff = (d.outSum - d.weekAvgOut) / d.weekAvgOut * 100
            sb.append(if (diff >= 0) "\nأعلى من متوسط الأسبوع اللي فات بـ %,.0f٪".format(diff) else "\nأقل من متوسط الأسبوع اللي فات بـ %,.0f٪".format(-diff))
        }
        return sb.toString()
    }

    fun enabled(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getBoolean("digest_on", true)
    fun setEnabled(c: Context, v: Boolean) { c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putBoolean("digest_on", v).apply() }

    /** ملخص اليوم: مرة في اليوم بعد الساعة 9 بالليل، لما التطبيق يفتح أو توصل عملية. */
    suspend fun maybe(c: Context) {
        if (!enabled(c)) return
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.HOUR_OF_DAY) < 21) return
        val key = "dg_" + (cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR))
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        if (sp.getBoolean(key, false)) return
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val d = summarize(DupReview.visible(c, AppDb.get(c).dao().snapshot()), cal.timeInMillis)
        sp.edit().putBoolean(key, true).apply()
        if (d.inCount == 0 && d.outCount == 0) return
        Notify.push(c, "📊 ملخص يومك", text(d))
    }
}

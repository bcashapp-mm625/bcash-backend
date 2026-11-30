package com.example.expenses

import android.content.Context
import java.util.Calendar

object BudgetAlert {
    /** إشعار لما الصرف يوصل 80% ثم 100% من ميزانية الشهر (مرة لكل مستوى في الشهر) */
    suspend fun check(c: Context) {
        val b = BudgetStore.get(c)
        if (b <= 0) return
        val start = BudgetStore.monthStart()
        val spent = DupReview.visible(c, AppDb.get(c).dao().snapshot()).filter { it.type == "OUT" && it.date >= start }.sumOf { it.amount }
        val level = when { spent >= b -> 2; spent >= b * 0.8 -> 1; else -> 0 }
        if (level == 0) return
        val key = "ba_" + Calendar.getInstance().let { it.get(Calendar.YEAR) * 100 + it.get(Calendar.MONTH) }
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        if (sp.getInt(key, 0) >= level) return
        sp.edit().putInt(key, level).apply()
        if (level == 2) Notify.push(c, "⚠ عديت ميزانية الشهر", "صرفت %,.0f من %,.0f ج.م".format(spent, b))
        else Notify.push(c, "قربت تخلص ميزانية الشهر", "صرفت %,.0f من %,.0f ج.م (80%%+)".format(spent, b))
    }
}

package com.example.expenses

import java.text.SimpleDateFormat
import java.util.Locale

/** نص مشاركة عملية واحدة: المبلغ والنوع والطرف والتاريخ بس. نص الرسالة الأصلي ورقم التليفون مش بيتشاركوا. */
object ShareTx {
    fun text(t: Tx, who: String): String {
        val d = SimpleDateFormat("d/M/yyyy HH:mm", Locale.US).format(java.util.Date(t.date))
        val kind = if (t.type == "IN") "استلمت" else "صرفت"
        val amt = if (t.amount % 1.0 == 0.0) t.amount.toLong().toString() else String.format(Locale.US, "%.2f", t.amount)
        return "$kind $amt ج.م" + (if (who.isNotBlank()) (if (t.type == "IN") " من " else " إلى ") + who else "") + "\n$d\nمن B Cash"
    }
}

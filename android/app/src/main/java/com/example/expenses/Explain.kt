package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * "ليه الحركة دي اتسجلت كده؟" — شرح من الصف نفسه، من غير ما المستخدم ينسخ نص الرسالة.
 * الشرح بيتحسب بالقواعد اللي في التطبيق دلوقتي، وبنقول ده صريح.
 */
object Explain {
    const val NO_BODY = "الرسالة الأصلية مش متخزنة للحركة دي، فمقدرش أقول بالظبط إيه اللي اتقرا. الأرقام اللي شايفها دي اللي التطبيق سجّلها وقت ما قرا الرسالة."
    const val TODAY_RULES = "الشرح ده بالقواعد اللي في التطبيق دلوقتي، مش بالقواعد اللي كانت وقت التسجيل. تحديث القواعد ممكن يغيّر الشرح من غير ما تتغيّر الحركة."
    const val NOT_ADDED = "المحفظة دي مش مضافة عندك، فالحركة دي في \"رسائل غير مضافة\" ومش داخلة في أرصدة المحافظ."
    const val ADDED = "المحفظة دي مضافة عندك، فالحركة داخلة في حساباتها."
    const val EDITED = "الحركة محفوظة بمبلغ أو نوع مختلف عن قراءة الرسالة النهارده، يعني اتعدلت يدوي أو القواعد اتغيرت بعد كده."

    fun why(t: Tx, walletAdded: Boolean): List<String> {
        val out = ArrayList<String>()
        if (t.body.isBlank()) {
            out.add(NO_BODY)
            out.add(TODAY_RULES)
            return out
        }
        out.addAll(Diag.explain(t.sender, t.body))
        out.add(if (walletAdded) ADDED else NOT_ADDED)
        val p = Parser.parse(t.body)
        if (p != null && (abs(p.amount - t.amount) > 0.005 || p.type != t.type)) out.add(EDITED)
        out.add(TODAY_RULES)
        return out
    }
}

package com.example.expenses

import androidx.compose.runtime.mutableStateOf

/** وضع تجريبي: بيانات وهمية للعرض بس. مبتتحفظش ومبتتبعتش للسيرفر، وبياناتك الحقيقية متتلمسش. */
object Demo {
    val on = mutableStateOf(false)
    fun sample(now: Long = System.currentTimeMillis()): List<Tx> {
        val d = 86_400_000L
        data class R(val amt: Double, val t: String, val p: String, val days: Int)
        val rows = listOf(
            R(12000.0, "IN", "الشركة (راتب)", 2), R(450.0, "OUT", "سوبر ماركت", 1), R(120.0, "OUT", "مواصلات", 1),
            R(899.0, "OUT", "فاتورة موبايل", 4), R(300.0, "IN", "أحمد", 5), R(1500.0, "OUT", "إيجار", 6),
            R(85.0, "OUT", "مطعم", 7), R(60.0, "OUT", "قهوة", 8), R(2000.0, "IN", "تحويل من صاحبي", 10),
            R(250.0, "OUT", "صيدلية", 12)
        )
        return rows.mapIndexed { i, r ->
            Tx(-1000L - i, r.amt, r.t, r.p, "DEMO", "بيانات وهمية للعرض", now - r.days * d, "")
        }
    }
}

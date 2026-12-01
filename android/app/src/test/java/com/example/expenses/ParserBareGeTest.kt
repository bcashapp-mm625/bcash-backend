package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** تجربة مبالغ مكتوبة "50 ج" من غير "م". بيانات مصنوعة. */
class ParserBareGeTest {
    @Test fun controlWithGm() { val p = Parser.parse("تم تحويل 50 ج.م الى محمد"); assertNotNull(p); assertEquals(50.0, p!!.amount, 0.001) }
    @Test fun bareGeAfterNumber() { val p = Parser.parse("تم تحويل 50 ج الى محمد"); assertNotNull(p); assertEquals(50.0, p!!.amount, 0.001); assertEquals("OUT", p.type) }
    @Test fun bareGeNoSpace() { val p = Parser.parse("تم تحويل 75ج الى محمد"); assertNotNull(p); assertEquals(75.0, p!!.amount, 0.001) }
    @Test fun gedeedIsNotCurrency() { assertNull(Parser.firstAmount("تم تحويل 50 جديد الى محمد")) }
}

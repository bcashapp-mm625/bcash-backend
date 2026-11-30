package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch2Test {
    @Test fun scamHigh() {
        val r = B2.scam("مبروك فزت بجائزة! ادخل الرابط http://bit.ly/abc وارسل الرقم السري خلال 24 ساعة")
        assertEquals("خطر عالي", r.level); assertTrue(r.reasons.size >= 4)
    }
    @Test fun scamNormalTx() { assertEquals("عادية", B2.scam("تم استلام مبلغ 500 جنيه من محمد. رصيدك الحالي 1200 جنيه").level) }
    @Test fun scamFeeForPrize() { assertTrue(B2.scam("ادفع رسوم لاستلام التحويل الان").score >= 30) }
    @Test fun cycleBounds() {
        val c = java.util.Calendar.getInstance(); c.set(2026, 10, 30, 12, 0, 0)
        val (a, b) = B2.cycle(c.timeInMillis, 25)
        val ca = java.util.Calendar.getInstance().also { it.timeInMillis = a }; val cb = java.util.Calendar.getInstance().also { it.timeInMillis = b }
        assertEquals(25, ca.get(java.util.Calendar.DAY_OF_MONTH)); assertEquals(10, ca.get(java.util.Calendar.MONTH)); assertEquals(11, cb.get(java.util.Calendar.MONTH))
    }
    @Test fun cycleBeforeStartDay() {
        val c = java.util.Calendar.getInstance(); c.set(2026, 10, 3, 12, 0, 0)
        val (a, _) = B2.cycle(c.timeInMillis, 25)
        assertEquals(9, java.util.Calendar.getInstance().also { it.timeInMillis = a }.get(java.util.Calendar.MONTH))
    }
    @Test fun apr() { val a = B2.installmentApr(10000.0, 1000.0, 12)!!; assertTrue(a > 30 && a < 120) ; assertNull(B2.installmentApr(10000.0, 800.0, 12)) }
    @Test fun ledger() { val s = B2.ledger(listOf(listOf("علي", "100", "ليا"), listOf("علي", "30", "عليا"), listOf("سارة", "50", "عليا"))); assertTrue(s.contains("70")); assertTrue(s.contains("50")) }
    @Test fun calcsRun() { B2.calcs.forEach { c -> assertTrue(c.id, c.run(c.labels.map { 10.0 }).isNotBlank()) }; assertTrue(B2.calcs.size >= 20) }
    @Test fun deeperEmpty() { assertEquals(1, B2.deeper(emptyList(), 1_795_000_000_000L, { emptyList() }, emptyList()).size) }
}

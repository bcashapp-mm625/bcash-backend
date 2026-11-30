package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch7Test {
    private val now = 1_700_000_000_000L
    private fun tx(a: Double, t: String, d: Int, p: String = "p") = Tx(amount = a, type = t, party = p, sender = "w", body = "", date = now - d * 86_400_000L)
    @Test fun slope() { assertEquals(2.0, B7.slope(listOf(1.0, 3.0, 5.0)), 0.001); assertEquals(0.0, B7.slope(listOf(4.0)), 0.001) }
    @Test fun anomaly() {
        val l = (1..9).map { tx(100.0, "OUT", it, "shop") } + tx(5000.0, "OUT", 0, "shop")
        assertEquals(5000.0, B7.anomalies(l).first().amount, 0.001)
        assertTrue(B7.anomalies(listOf(tx(1.0, "OUT", 1), tx(1000.0, "OUT", 2))).isEmpty())
    }
    @Test fun weeks() { assertEquals(8, B7.weekTotals(listOf(tx(10.0, "OUT", 1)), now, 8).size) }
    @Test fun insights() {
        assertEquals(1, B7.insights(emptyList(), now).size)
        val l = (1..40).map { tx(50.0 + it, "OUT", it * 2, "p${it % 5}") } + (1..3).map { tx(9000.0, "IN", it * 25, "job") }
        val r = B7.insights(l, now); assertTrue(r.size >= 10); assertTrue(r.all { it.text.isNotBlank() })
    }
    @Test fun dates() { assertEquals(3L, B7.daysBetween(0L, 3 * 86_400_000L)); assertTrue(B7.paidInstallments(now - 70L * 86_400_000L, now, 12) in 2..4) }
}

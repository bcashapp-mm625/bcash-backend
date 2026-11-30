package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch6Test {
    private val now = 1_700_000_000_000L
    private fun tx(a: Double, t: String, d: Int) = Tx(amount = a, type = t, party = "p", sender = "w", body = "", date = now - d * 86_400_000L)
    @Test fun pv() { assertEquals(100.0, B6.presentValue(110.0, 10.0, 1.0), 0.001) }
    @Test fun irr() { assertEquals(10.0, B6.irr(listOf(-100.0, 110.0))!!, 0.01); assertNull(B6.irr(listOf(100.0, 100.0))) }
    @Test fun eff() { assertTrue(B6.effectiveRate(12.0, 12) > 12.0) }
    @Test fun wavg() { assertEquals(2.5, B6.weightedAvg(listOf(2.0, 3.0), listOf(1.0, 1.0)), 0.001) }
    @Test fun avgc() { assertEquals(15.0, B6.averageCost(listOf(10.0 to 1.0, 20.0 to 1.0)), 0.001) }
    @Test fun over() { val p = B6.overpaySaving(1000.0, 0.0, 100.0, 100.0)!!; assertEquals(10, p.first); assertEquals(5, p.second) }
    @Test fun health() {
        assertEquals(1, B6.health(emptyList(), now).size)
        val l = (1..40).map { tx(100.0, "OUT", it * 2) } + (1..3).map { tx(10000.0, "IN", it * 20) }
        val r = B6.health(l, now); assertEquals(2, r.size); assertTrue(r[0].title.contains("مؤشر"))
    }
}

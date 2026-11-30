package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class DigestTest {
    private fun tx(a: Double, t: String, p: String, d: Long) = Tx(amount = a, type = t, party = p, sender = "s", body = "b$d$a", date = d)
    @Test fun summary() {
        val day = 10L * 86_400_000L
        val l = listOf(tx(100.0, "OUT", "A", day + 1), tx(50.0, "OUT", "B", day + 2), tx(300.0, "IN", "C", day + 3), tx(700.0, "OUT", "A", day - 1000))
        val d = Digest.summarize(l, day)
        assertEquals(150.0, d.outSum, 0.001); assertEquals(300.0, d.inSum, 0.001)
        assertEquals("A", d.topParty); assertEquals(100.0, d.weekAvgOut, 0.001)
        assertTrue(Digest.text(d).contains("أكتر صرف"))
    }
    @Test fun empty() { assertEquals("مفيش عمليات النهارده.", Digest.text(Digest.summarize(emptyList(), 0L))) }
}

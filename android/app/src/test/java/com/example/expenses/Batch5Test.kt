package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch5Test {
    private val now = 1_700_000_000_000L
    private fun tx(a: Double, t: String, daysAgo: Int, p: String = "x") = Tx(amount = a, type = t, party = p, sender = "w", body = "", date = now - daysAgo * 86_400_000L)
    @Test fun few() { assertEquals(1, B5.insights(listOf(tx(10.0, "OUT", 1)), now).size) }
    @Test fun many() {
        val l = (1..30).map { tx(10.0 * it, "OUT", it % 20, "p${it % 4}") } + (1..3).map { tx(5000.0, "IN", it * 5, "job") }
        val r = B5.insights(l, now); assertTrue(r.size >= 20); assertTrue(r.all { it.text.isNotBlank() })
    }
    @Test fun streak() { assertEquals(2, B5.noSpendStreak(listOf(tx(1.0, "OUT", 0), tx(1.0, "OUT", 3)), now, 4)) }
}

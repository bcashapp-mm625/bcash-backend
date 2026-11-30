package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch1Test {
    private val now = 1_795_000_000_000L
    private fun tx(a: Double, t: String, p: String, d: Long, sender: String = "VF-Cash", body: String = "x") = Tx(amount = a, type = t, party = p, sender = sender, body = body, date = d)

    @Test fun loan() { assertEquals(8884.88, B1.loanPayment(100000.0, 12.0, 12), 0.01) }
    @Test fun loanZeroRate() { assertEquals(1000.0, B1.loanPayment(12000.0, 0.0, 12), 0.001) }
    @Test fun gold() { assertEquals(4687.5, B1.goldValue(5.0, 21.0, 1071.43), 0.5) }
    @Test fun zakatBelow() { assertFalse(B1.zakat(1000.0, 3000.0).first) }
    @Test fun zakatDue() { val z = B1.zakat(400000.0, 3000.0); assertTrue(z.first); assertEquals(10000.0, z.second, 0.001) }
    @Test fun vat() { assertEquals(114.0, B1.vatAdd(100.0), 0.001); assertEquals(100.0, B1.vatRemove(114.0), 0.001) }
    @Test fun goalMonths() { assertEquals(5, B1.monthsToGoal(1000.0, 0.0, 200.0)); assertNull(B1.monthsToGoal(1.0, 0.0, 0.0)) }
    @Test fun payoff() { assertNull(B1.payoffMonths(10000.0, 24.0, 100.0)); assertEquals(10, B1.payoffMonths(1000.0, 0.0, 100.0)) }
    @Test fun normDigits() { assertEquals("اكتر من 500", B1.norm("أكتر من ٥٠٠")) }
    @Test fun parseQuery() {
        val q = B1.parseQuery("صرفت اكتر من ٥٠٠ على علي", now)
        assertEquals("OUT", q.type); assertEquals(500.0, q.min!!, 0.0); assertTrue(q.words.contains("علي") || q.words.isEmpty() || q.words.contains("علي"))
    }
    @Test fun searchByAmountAndType() {
        val l = listOf(tx(600.0, "OUT", "علي", now - 1000), tx(100.0, "OUT", "علي", now - 2000), tx(900.0, "IN", "سارة", now - 3000))
        val r = B1.search(l, "صرفت اكتر من 500", now)
        assertEquals(1, r.size); assertEquals(600.0, r[0].amount, 0.0)
    }
    @Test fun insightsEmpty() { assertEquals(1, B1.insights(emptyList(), now).size) }
    @Test fun calcsAllRun() {
        B1.calcs.forEach { c -> val r = c.run(c.labels.map { 10.0 }); assertTrue(c.id + " empty", r.isNotBlank()) }
        assertTrue(B1.calcs.size >= 25)
    }
}

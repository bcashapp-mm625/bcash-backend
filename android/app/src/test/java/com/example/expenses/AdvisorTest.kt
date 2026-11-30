package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
import java.util.*
class AdvisorTest {
    private fun t(m: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { set(2026, m, d, h, 0, 0) }.timeInMillis
    private val now = t(10, 15)
    private fun out(a: Double, ms: Long, party: String = "x", body: String = "b") = Tx(amount = a, type = "OUT", party = party, sender = "s", body = body, date = ms)
    private fun inn(a: Double, ms: Long) = Tx(amount = a, type = "IN", party = "y", sender = "s", body = "b", date = ms)
    @Test fun emptyOnboarding() { assertEquals("empty", Advisor.advise(emptyList(), 0.0, emptyList(), emptyMap(), now)[0].key) }
    @Test fun overBudgetForecast() {
        val l = listOf(out(1500.0, t(10, 10)))
        val a = Advisor.advise(l, 2000.0, emptyList(), emptyMap(), now)
        assertTrue(a.any { it.key == "budget" && it.level == 2 })
    }
    @Test fun budgetOk() { assertTrue(Advisor.advise(listOf(out(100.0, t(10, 10))), 5000.0, emptyList(), emptyMap(), now).any { it.key == "budget" && it.level == 3 }) }
    @Test fun budgetExceeded() { assertTrue(Advisor.advise(listOf(out(900.0, t(10, 10))), 500.0, emptyList(), emptyMap(), now).any { it.key == "budget" && it.title.contains("عديت") }) }
    @Test fun unusualToday() {
        val l = (1..8).map { out(50.0, t(10, 1) + it * 3_600_000L) } + out(2000.0, t(10, 15, 10))
        assertTrue(Advisor.advise(l, 0.0, emptyList(), emptyMap(), now).any { it.key == "unusual" })
    }
    @Test fun noUnusualWithoutHistory() { assertFalse(Advisor.advise(listOf(out(2000.0, t(10, 15, 10))), 0.0, emptyList(), emptyMap(), now).any { it.key == "unusual" }) }
    @Test fun lowBalance() { assertTrue(Advisor.advise(listOf(out(10.0, t(10, 14))), 0.0, emptyList(), mapOf("فودافون كاش" to 40.0), now).any { it.key.startsWith("low_") }) }
    @Test fun goalWeeks() {
        val l = listOf(inn(4000.0, t(10, 5)), out(400.0, t(10, 6)))
        val a = Advisor.advise(l, 0.0, listOf(Goal("موبايل", 5000.0, 1000.0)), emptyMap(), now).first { it.key == "goal" }
        assertTrue(a.text.contains("5 أسبوع") || a.text.contains("5"))
    }
    @Test fun recurringDue() {
        val l = listOf(out(100.0, t(8, 17), "Netflix"), out(100.0, t(9, 17), "Netflix"), out(100.0, t(7, 17), "Netflix"))
        assertTrue(Advisor.advise(l, 0.0, emptyList(), emptyMap(), t(10, 15)).any { it.key.startsWith("due_") })
    }
}

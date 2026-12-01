package com.example.expenses

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

/** Synthetic edge cases for Digest day boundaries, Reports helpers, CSV export, Category and category-budget status. */
class ReportsDigestBudgetEdgeTest {
    private val DAY = 86_400_000L
    private fun tx(id: Long, type: String, amt: Double, party: String, date: Long, body: String = "synthetic") =
        Tx(id = id, amount = amt, type = type, party = party, sender = "S", body = body, date = date)

    // Digest
    @Test fun digestDayIncludesStartAndExcludesEnd() {
        val s = 10 * DAY
        val l = listOf(tx(1, "OUT", 10.0, "a", s), tx(2, "OUT", 20.0, "a", s + DAY - 1), tx(3, "OUT", 40.0, "a", s + DAY), tx(4, "OUT", 80.0, "a", s - 1))
        val d = Digest.summarize(l, s)
        assertEquals(30.0, d.outSum, 0.001)
        assertEquals(2, d.outCount)
    }
    @Test fun digestSplitsIncomeFromSpendingAndPicksTopParty() {
        val s = 10 * DAY
        val l = listOf(tx(1, "IN", 500.0, "x", s + 1), tx(2, "OUT", 30.0, "a", s + 2), tx(3, "OUT", 50.0, "b", s + 3), tx(4, "OUT", 25.0, "a", s + 4))
        val d = Digest.summarize(l, s)
        assertEquals(500.0, d.inSum, 0.001)
        assertEquals(1, d.inCount)
        assertEquals("a", d.topParty)
        assertEquals(55.0, d.topAmount, 0.001)
    }
    @Test fun digestTopPartyGroupsAmountsPerParty() {
        val s = 10 * DAY
        val l = listOf(tx(1, "OUT", 30.0, "a", s + 1), tx(2, "OUT", 30.0, "a", s + 2), tx(3, "OUT", 50.0, "b", s + 3))
        val d = Digest.summarize(l, s)
        assertEquals("a", d.topParty)
        assertEquals(60.0, d.topAmount, 0.001)
    }
    @Test fun digestWeekAverageUsesOnlyTheSevenDaysBefore() {
        val s = 20 * DAY
        val l = listOf(tx(1, "OUT", 70.0, "a", s - 3 * DAY), tx(2, "OUT", 999.0, "a", s - 8 * DAY), tx(3, "OUT", 5.0, "a", s + 1))
        assertEquals(10.0, Digest.summarize(l, s).weekAvgOut, 0.001)
    }
    @Test fun digestEmptyDayText() {
        assertEquals("مفيش عمليات النهارده.", Digest.text(Digest.summarize(emptyList(), 0)))
    }

    // Reports helpers
    @Test fun pctHandlesZeroAndSigns() {
        assertEquals("+10%", Reports.pct(110.0, 100.0))
        assertEquals("-10%", Reports.pct(90.0, 100.0))
        assertEquals("جديد", Reports.pct(5.0, 0.0))
        assertEquals("-", Reports.pct(0.0, 0.0))
    }
    @Test fun monthCompareWithNoDataIsAllZero() {
        val c = Reports.monthCompare(emptyList(), 1_800_000_000_000L)
        assertEquals(0.0, c.curIn + c.curOut + c.prevIn + c.prevOut, 0.0)
    }
    @Test fun monthCompareSeparatesCurrentFromPreviousMonth() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 20, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val cur = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 5, 12, 0, 0) }.timeInMillis
        val prev = Calendar.getInstance().apply { set(2026, Calendar.FEBRUARY, 5, 12, 0, 0) }.timeInMillis
        val c = Reports.monthCompare(listOf(tx(1, "OUT", 100.0, "a", cur), tx(2, "OUT", 40.0, "a", prev), tx(3, "IN", 7.0, "a", cur)), now)
        assertEquals(100.0, c.curOut, 0.001); assertEquals(40.0, c.prevOut, 0.001); assertEquals(7.0, c.curIn, 0.001)
    }
    @Test fun topIgnoresIncome() {
        val l = listOf(tx(1, "IN", 9999.0, "a", 1), tx(2, "OUT", 5.0, "b", 2))
        assertEquals(listOf(2L), Reports.top(l, 5).map { it.id })
    }

    // CSV export
    @Test fun csvEscapesCommaQuoteAndNewline() {
        assertEquals("\"a,b\"", Export.esc("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Export.esc("say \"hi\""))
        assertEquals("a b", Export.esc("a\nb"))
    }
    @Test fun csvHasHeaderOneLinePerRowAndTwoDecimalAmounts() {
        val out = Export.csv(listOf(tx(1, "OUT", 12.5, "p", 2000), tx(2, "IN", 3.0, "q", 1000)))
        val lines = out.trimEnd('\n').split("\n")
        assertEquals(3, lines.size)
        assertTrue(lines[1].contains(",دخل,3.00,"))
        assertTrue(lines[2].contains(",صرف,12.50,"))
    }
    @Test fun csvOfNothingIsHeaderOnly() {
        assertEquals(1, Export.csv(emptyList()).trimEnd('\n').split("\n").size)
    }

    // Category and category budget
    @Test fun categoryDefaultsByDirection() {
        assertEquals("💰 دخل", Category.of(tx(1, "IN", 5.0, "zzz", 1)))
        assertEquals("🔁 تحويلات ومدفوعات أخرى", Category.of(tx(2, "OUT", 5.0, "zzz", 1)))
    }
    @Test fun categoryMatchesBuiltInRule() {
        assertEquals("🚗 مواصلات", Category.of(tx(1, "OUT", 5.0, "Uber trip", 1)))
    }
    @Test fun customRuleWinsOverBuiltInAndIsCaseInsensitive() {
        val old = Category.custom
        try {
            Category.custom = listOf("uber" to "🎮 ترفيه")
            assertEquals("🎮 ترفيه", Category.of(tx(1, "OUT", 5.0, "UBER trip", 1)))
        } finally { Category.custom = old }
    }
    @Test fun categoryBudgetStatusThresholds() {
        assertEquals(0, CatBudget.status(500.0, 0.0))
        assertEquals(0, CatBudget.status(79.0, 100.0))
        assertEquals(1, CatBudget.status(80.0, 100.0))
        assertEquals(2, CatBudget.status(100.0, 100.0))
        assertEquals(2, CatBudget.status(150.0, 100.0))
    }
}

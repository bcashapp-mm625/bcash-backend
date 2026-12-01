package com.example.expenses

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

/** Synthetic edge cases for the unusual-spend hint and the Insights math. Fixed dates only. */
class UnusualInsightsEdgeTest {
    private val DAY = 86_400_000L
    private var n = 0L
    private fun o(a: Double, date: Long, party: String = "p", type: String = "OUT") =
        Tx(id = ++n, amount = a, type = type, party = party, sender = "S", body = "b$n", date = date)
    private fun d(y: Int, m: Int, day: Int, h: Int = 12) = Calendar.getInstance().apply { clear(); set(y, m, day, h, 0, 0) }.timeInMillis
    private fun hist(count: Int, amt: Double = 50.0, startDay: Long = 1) = (0 until count).map { o(amt, (startDay + it) * DAY) }

    // Unusual
    @Test fun exactlyFiveTimesMedianAndFiveHundredIsFlagged() {
        val big = o(500.0, 20 * DAY)
        assertEquals(setOf(big.id), Unusual.ids(hist(8, 100.0) + big))
    }
    @Test fun justBelowFiveHundredIsNotFlagged() = assertTrue(Unusual.ids(hist(8, 10.0) + o(499.0, 20 * DAY)).isEmpty())
    @Test fun bigButNotFiveTimesMedianIsNotFlagged() = assertTrue(Unusual.ids(hist(8, 120.0) + o(599.0, 20 * DAY)).isEmpty())
    @Test fun sevenPriorRowsIsNotEnoughHistory() = assertTrue(Unusual.ids(hist(7) + o(900.0, 20 * DAY)).isEmpty())
    @Test fun historyOlderThanNinetyDaysDoesNotCount() = assertTrue(Unusual.ids(hist(8) + o(900.0, 200 * DAY)).isEmpty())
    @Test fun oneHugeOutlierInHistoryDoesNotMoveTheMedian() {
        val big = o(600.0, 30 * DAY)
        assertEquals(setOf(big.id), Unusual.ids(hist(7, 50.0) + o(100000.0, 9 * DAY) + big))
    }
    @Test fun incomeIsNeverFlaggedAndNeverCountsAsHistory() {
        assertTrue(Unusual.ids(hist(8).map { it.copy(type = "IN") } + o(900.0, 20 * DAY)).isEmpty())
        assertTrue(Unusual.ids(hist(8) + o(9000.0, 20 * DAY, type = "IN")).isEmpty())
    }
    @Test fun rowsOnTheSameTimestampAreNotEachOthersHistory() {
        val l = (1..9).map { o(900.0, 5 * DAY) }
        assertTrue(Unusual.ids(l).isEmpty())
    }

    // Insights.compute
    @Test fun thisMonthAndLastMonthAreSeparated() {
        val now = d(2026, Calendar.MARCH, 15)
        val r = Insights.compute(listOf(o(100.0, d(2026, 2, 3)), o(40.0, d(2026, 1, 20)), o(7.0, d(2026, 2, 4), type = "IN"), o(5.0, d(2025, 11, 1))), now)
        assertEquals(100.0, r.thisMonth, 0.001); assertEquals(40.0, r.lastMonth, 0.001)
    }
    @Test fun recurringNeedsSamePartyAndAmountInThreeDistinctMonths() {
        val now = d(2026, Calendar.MARCH, 15)
        val same = listOf(o(99.0, d(2026, 0, 5), "Svc"), o(99.0, d(2026, 1, 5), "svc"), o(99.0, d(2026, 2, 5), " SVC "))
        assertEquals(1, Insights.compute(same, now).recurring.size)
        assertEquals(3, Insights.compute(same, now).recurring[0].times)
        val twoMonths = same.take(2)
        assertTrue(Insights.compute(twoMonths, now).recurring.isEmpty())
        val differentAmount = listOf(o(99.0, d(2026, 0, 5), "Svc"), o(99.0, d(2026, 1, 5), "Svc"), o(100.0, d(2026, 2, 5), "Svc"))
        assertTrue(Insights.compute(differentAmount, now).recurring.isEmpty())
    }
    @Test fun recurringIgnoresBlankPartyAndSameMonthRepeats() {
        val now = d(2026, Calendar.MARCH, 15)
        val blank = listOf(o(9.0, d(2026, 0, 5), ""), o(9.0, d(2026, 1, 5), ""), o(9.0, d(2026, 2, 5), ""))
        val sameMonth = listOf(o(9.0, d(2026, 2, 1), "S"), o(9.0, d(2026, 2, 2), "S"), o(9.0, d(2026, 2, 3), "S"))
        assertTrue(Insights.compute(blank + sameMonth, now).recurring.isEmpty())
    }
    @Test fun topCategoriesAreAtMostThreeAndSortedByAmount() {
        val now = d(2026, Calendar.MARCH, 15)
        val l = listOf(o(10.0, d(2026, 2, 2), "zzz"), o(500.0, d(2026, 2, 2), "Uber"), o(70.0, d(2026, 2, 2), "مطعم"), o(30.0, d(2026, 2, 2), "كهرباء"))
        val top = Insights.compute(l, now).top
        assertEquals(3, top.size)
        assertEquals(500.0, top[0].second, 0.001)
        assertTrue(top.zipWithNext().all { (a, b) -> a.second >= b.second })
    }
    @Test fun nextDueIsOneCalendarMonthLaterAndClampsShortMonths() {
        val c = Calendar.getInstance().apply { timeInMillis = Insights.nextDue(d(2026, Calendar.JANUARY, 31)) }
        assertEquals(Calendar.FEBRUARY, c.get(Calendar.MONTH)); assertEquals(28, c.get(Calendar.DAY_OF_MONTH))
    }
    @Test fun daysUntilFloorsTowardThePast() {
        val now = 10 * DAY
        assertEquals(0, Insights.daysUntil(now, now))
        assertEquals(-1, Insights.daysUntil(now - 1, now))
        assertEquals(0, Insights.daysUntil(now + DAY - 1, now))
        assertEquals(1, Insights.daysUntil(now + DAY, now))
    }

    // forecast, allowance, suggested budget
    @Test fun forecastScalesByDayOfMonth() = assertEquals(840.0, Insights.forecast(300.0, d(2026, Calendar.FEBRUARY, 10)), 0.001)
    @Test fun dailyAllowanceSpreadsRemainderOverRemainingDaysIncludingToday() =
        assertEquals(700.0 / 19, Insights.dailyAllowance(1000.0, 300.0, d(2026, Calendar.FEBRUARY, 10)), 0.001)
    @Test fun dailyAllowanceIsNeverNegative() = assertEquals(0.0, Insights.dailyAllowance(100.0, 900.0, d(2026, Calendar.FEBRUARY, 10)), 0.0)
    @Test fun suggestBudgetIsZeroWithoutHistoryAndIgnoresCurrentMonth() {
        val now = d(2026, Calendar.MARCH, 15)
        assertEquals(0.0, Insights.suggestBudget(emptyList(), now), 0.0)
        assertEquals(0.0, Insights.suggestBudget(listOf(o(99999.0, d(2026, 2, 2))), now), 0.0)
    }
    @Test fun suggestBudgetIsNinetyPercentOfAverageRoundedToHundred() {
        val now = d(2026, Calendar.MARCH, 15)
        assertEquals(900.0, Insights.suggestBudget(listOf(o(1000.0, d(2026, 1, 2))), now), 0.0)
        assertEquals(1000.0, Insights.suggestBudget(listOf(o(1056.0, d(2026, 1, 2))), now), 0.0)
        val three = listOf(o(1000.0, d(2026, 1, 2)), o(2000.0, d(2026, 0, 2)), o(3000.0, d(2025, 11, 2)), o(9999.0, d(2025, 10, 2)))
        assertEquals(1800.0, Insights.suggestBudget(three, now), 0.0)
    }
}

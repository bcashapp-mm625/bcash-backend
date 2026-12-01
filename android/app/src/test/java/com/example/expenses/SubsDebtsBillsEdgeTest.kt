package com.example.expenses

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

/** Synthetic edge cases for recurring-spend detection, debt totals and bill due-day math. Dates are fixed, not relative to today. */
class SubsDebtsBillsEdgeTest {
    private fun d(y: Int, m: Int, day: Int) = Calendar.getInstance().apply { clear(); set(y, m, day, 12, 0, 0) }.timeInMillis
    private val now = d(2026, Calendar.MARCH, 20)
    private fun out(party: String, amt: Double, date: Long, type: String = "OUT") =
        Tx(amount = amt, type = type, party = party, sender = "S", body = "b$party$amt$date", date = date)
    private fun three(party: String, a: Double = 100.0) = listOf(
        out(party, a, d(2026, Calendar.JANUARY, 10)), out(party, a, d(2026, Calendar.FEBRUARY, 10)), out(party, a, d(2026, Calendar.MARCH, 10)))

    // Subs
    @Test fun threeConsecutiveMonthsAtSameAmountIsDetected() {
        val r = Subs.detect(three("Svc"), now)
        assertEquals(1, r.size); assertEquals(3, r[0].months); assertEquals(100.0, r[0].avg, 0.001)
    }
    @Test fun twoMonthsIsNotEnough() = assertTrue(Subs.detect(three("Svc").take(2), now).isEmpty())
    @Test fun amountOffByMoreThanTenPercentIsNotDetected() {
        val l = listOf(out("Svc", 100.0, d(2026, 0, 10)), out("Svc", 100.0, d(2026, 1, 10)), out("Svc", 125.0, d(2026, 2, 10)))
        assertTrue(Subs.detect(l, now).isEmpty())
    }
    @Test fun smallAmountDriftIsStillDetected() {
        val l = listOf(out("Svc", 100.0, d(2026, 0, 10)), out("Svc", 104.0, d(2026, 1, 10)), out("Svc", 98.0, d(2026, 2, 10)))
        assertEquals(1, Subs.detect(l, now).size)
    }
    @Test fun gapMonthBreaksTheStreak() {
        val l = listOf(out("Svc", 100.0, d(2025, 11, 10)), out("Svc", 100.0, d(2026, 1, 10)), out("Svc", 100.0, d(2026, 3, 10)))
        assertTrue(Subs.detect(l, d(2026, 3, 20)).isEmpty())
    }
    @Test fun staleSeriesOlderThan45DaysIsDropped() {
        assertTrue(Subs.detect(three("Svc"), d(2026, 4, 30)).isEmpty())
    }
    @Test fun incomeAndBlankPartyAreIgnored() {
        val inc = three("Svc").map { it.copy(type = "IN") }
        val blank = three("  ")
        assertTrue(Subs.detect(inc + blank, now).isEmpty())
    }
    @Test fun partyNamesAreTrimmedBeforeGrouping() {
        val l = listOf(out(" Svc", 100.0, d(2026, 0, 10)), out("Svc", 100.0, d(2026, 1, 10)), out("Svc ", 100.0, d(2026, 2, 10)))
        assertEquals(1, Subs.detect(l, now).size)
    }
    @Test fun twoChargesInOneMonthCountAsOneMonth() {
        val l = three("Svc") + out("Svc", 100.0, d(2026, 2, 11))
        assertEquals(3, Subs.detect(l, now).single().months)
    }
    @Test fun resultsAreSortedByAverageDescending() {
        val r = Subs.detect(three("Small", 50.0) + three("Big", 500.0), now)
        assertEquals(listOf("Big", "Small"), r.map { it.party })
    }

    // Debts
    private fun debt(id: Long, amt: Double, mine: Boolean, due: Long = 0, paid: Boolean = false) = Debt(id, "p", amt, mine, due, paid, "")
    @Test fun debtTotalsSplitDirectionAndSkipPaid() {
        val t = Debts.totals(listOf(debt(1, 100.0, true), debt(2, 40.0, false), debt(3, 999.0, true, paid = true)), now)
        assertEquals(100.0, t.first, 0.001); assertEquals(40.0, t.second, 0.001); assertEquals(0, t.third)
    }
    @Test fun overdueCountsOnlyOpenDebtsWithAPastDueDate() {
        val l = listOf(debt(1, 1.0, true, due = now - 1), debt(2, 1.0, true, due = now), debt(3, 1.0, true, due = 0), debt(4, 1.0, true, due = now - 1, paid = true))
        assertEquals(1, Debts.totals(l, now).third)
    }
    @Test fun noDebtsIsAllZero() = assertEquals(Triple(0.0, 0.0, 0), Debts.totals(emptyList(), now))

    // Bills
    private fun cal(y: Int, m: Int, day: Int) = Calendar.getInstance().apply { clear(); set(y, m, day, 10, 0, 0) }
    @Test fun billDueTodayIsZeroDays() = assertEquals(0, Bills.daysUntil(10, cal(2026, Calendar.FEBRUARY, 10)))
    @Test fun billLaterThisMonth() = assertEquals(2, Bills.daysUntil(12, cal(2026, Calendar.FEBRUARY, 10)))
    @Test fun billEarlierWrapsToNextMonthUsingThisMonthsLength() =
        assertEquals(23, Bills.daysUntil(5, cal(2026, Calendar.FEBRUARY, 10)))
    @Test fun billDayIsClampedToTwentyEight() {
        assertEquals(18, Bills.daysUntil(31, cal(2026, Calendar.FEBRUARY, 10)))
        assertEquals(Bills.daysUntil(1, cal(2026, Calendar.FEBRUARY, 10)), Bills.daysUntil(0, cal(2026, Calendar.FEBRUARY, 10)))
    }
}

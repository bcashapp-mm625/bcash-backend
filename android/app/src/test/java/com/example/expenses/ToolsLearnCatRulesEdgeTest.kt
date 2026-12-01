package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** Synthetic edge cases for savings-circle math, bill split, learned-template keys and rule storage encoding. */
class ToolsLearnCatRulesEdgeTest {
    private val start = 2026 * 12
    private fun jam(members: Int = 10, turn: Int = 4, monthly: Double = 1000.0) = Jam3eya(1, "x", monthly, members, start, turn)

    // Tools.status (savings circle)
    @Test fun beforeStartNothingIsPaid() {
        val s = Tools.status(jam(), start - 1)
        assertEquals(0, s.month); assertEquals(0.0, s.paid, 0.0); assertEquals(10_000.0, s.remainingToPay, 0.0); assertFalse(s.finished)
    }
    @Test fun firstMonthPaysOneInstalment() {
        val s = Tools.status(jam(), start)
        assertEquals(1, s.month); assertEquals(1000.0, s.paid, 0.0); assertEquals(3, s.monthsToTurn); assertEquals(9000.0, s.remainingToPay, 0.0)
    }
    @Test fun turnMonthHasZeroMonthsToTurn() = assertEquals(0, Tools.status(jam(), start + 3).monthsToTurn)
    @Test fun lastMonthIsPaidInFullButNotYetFinished() {
        val s = Tools.status(jam(), start + 9)
        assertEquals(10_000.0, s.paid, 0.0); assertEquals(0.0, s.remainingToPay, 0.0); assertFalse(s.finished)
    }
    @Test fun afterTheLastMonthItIsFinishedAndPaidStopsGrowing() {
        val s = Tools.status(jam(), start + 30)
        assertTrue(s.finished); assertEquals(10_000.0, s.paid, 0.0); assertEquals(0.0, s.remainingToPay, 0.0)
    }
    @Test fun payoutIsMonthlyTimesMembers() = assertEquals(5000.0, Tools.status(jam(members = 5), start).payout, 0.0)

    // Tools.split
    @Test fun splitWithTip() {
        val r = Tools.split(300.0, 3, 10.0)
        assertEquals(110.0, r.first, 0.001); assertEquals(30.0, r.second, 0.001)
    }
    @Test fun splitRoundsToTwoDecimals() = assertEquals(33.33, Tools.split(100.0, 3, 0.0).first, 0.0001)
    @Test fun zeroOrNegativePeopleCountsAsOne() {
        assertEquals(100.0, Tools.split(100.0, 0, 0.0).first, 0.001)
        assertEquals(100.0, Tools.split(100.0, -4, 0.0).first, 0.001)
    }
    @Test fun zeroTotalIsZero() = assertEquals(0.0, Tools.split(0.0, 3, 15.0).first, 0.0)

    // Learn
    @Test fun templateDropsAllNumbersIncludingArabicIndicAndSeparators() {
        assertEquals(Learn.template("BankX", "Paid 1,234.50 EGP ref 99"), Learn.template("BankX", "Paid ٢٫٥ EGP ref ٧"))
    }
    @Test fun templateKeepsOnlyFirstSixWordsAndDropsOneLetterWords() {
        assertEquals(Learn.template("S", "aa bb cc dd ee ff"), Learn.template("S", "aa bb cc dd ee ff gg hh"))
        assertEquals(Learn.template("S", "aa bb"), Learn.template("S", "a aa b bb"))
    }
    @Test fun templateSenderKeepsLettersOnlyAndIgnoresCase() =
        assertEquals(Learn.template("Bank-X 1", "pay"), Learn.template("bankx", "PAY"))
    @Test fun templateOfEmptyBodyIsStable() = assertEquals("s|", Learn.template("S", ""))
    @Test fun learnEncodeDecodeRoundTrips() {
        val m = mapOf("k1" to "v1", "k2" to "v2")
        assertEquals(m, Learn.decode(Learn.encode(m)))
        assertTrue(Learn.decode("").isEmpty())
        assertTrue(Learn.decode(Learn.encode(emptyMap())).isEmpty())
    }
    @Test fun learnKeyWithSeparatorCharsCannotBreakTheEncoding() {
        val m = mapOf("a\u001eb\u001fc" to "v")
        val d = Learn.decode(Learn.encode(m))
        assertEquals(1, d.size); assertEquals("v", d["a b c"])
    }

    // CatRules
    @Test fun ruleEncodeDecodeRoundTripsInOrder() {
        val l = listOf("uber" to "🚗 مواصلات", "كافيه" to "🍔 أكل وشراب")
        assertEquals(l, CatRules.decode(CatRules.encode(l)))
    }
    @Test fun blankKeywordsAndGarbageAreDroppedOnDecode() {
        assertTrue(CatRules.decode("").isEmpty())
        assertTrue(CatRules.decode("garbage-without-separator").isEmpty())
        assertTrue(CatRules.decode(CatRules.encode(listOf("   " to "x"))).isEmpty())
    }
    @Test fun ruleKeywordWithSeparatorCharsIsSanitizedNotSplit() {
        val d = CatRules.decode(CatRules.encode(listOf("a\u001eb" to "cat")))
        assertEquals(listOf("a b" to "cat"), d)
    }
}

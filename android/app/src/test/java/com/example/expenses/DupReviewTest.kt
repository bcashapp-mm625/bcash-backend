package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class DupReviewTest {
    private fun tx(id: Long, date: Long, amt: Double = 250.0, body: String = "synthetic debit 250") =
        Tx(id = id, amount = amt, type = "OUT", party = "p", sender = "S", body = body, date = date)

    @Test fun pairWithinWindowIsPendingAndNeverAutoExcluded() {
        val l = listOf(tx(1, 0), tx(2, 6 * 60_000L))
        val p = DupReview.pendingOf(l, emptySet(), emptySet())
        assertEquals(1, p.size)
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
    }
    @Test fun excludeHidesOnlyThatRowAndRestoreBringsItBack() {
        val l = listOf(tx(1, 0), tx(2, 60_000L))
        assertEquals(listOf(1L), DupReview.visibleOf(l, setOf(2L)).map { it.id })
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
        assertTrue(DupReview.pendingOf(l, setOf(2L), emptySet()).isEmpty())
    }
    @Test fun keepBothRemovesFromPendingOnly() {
        val l = listOf(tx(1, 0), tx(2, 60_000L))
        val k = setOf(DupReview.key(l[0], l[1]))
        assertTrue(DupReview.pendingOf(l, emptySet(), k).isEmpty())
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
    }
    @Test fun farApartOrDifferentAmountIsNotAPair() {
        assertTrue(DupReview.pendingOf(listOf(tx(1, 0), tx(2, 30 * 60_000L)), emptySet(), emptySet()).isEmpty())
        assertTrue(DupReview.pendingOf(listOf(tx(1, 0), tx(2, 60_000L, 251.0)), emptySet(), emptySet()).isEmpty())
    }
}

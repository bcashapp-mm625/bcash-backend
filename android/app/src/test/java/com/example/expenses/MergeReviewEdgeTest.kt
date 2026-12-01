package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** Synthetic mixed local/remote cases for SourceMerge and the duplicate-review pending/visible logic. */
class MergeReviewEdgeTest {
    private val M = 60_000L
    private fun tx(id: Long, date: Long, amt: Double = 250.0, body: String = "synthetic debit") =
        Tx(id = id, amount = amt, type = "OUT", party = "p", sender = "S", body = body, date = date)
    private fun remote(t: Tx, seq: Long, phone: String = "01000000000") =
        Api.RTx(seq, phone, t.amount, t.type, t.party, t.sender, t.date, Api.cid(t))

    @Test fun remoteEchoOfALocalRowIsDroppedAndSavedRowsAreKept() {
        val a = tx(1, 0)
        val m = SourceMerge.merge(listOf(a), listOf(remote(a, 5)))
        assertEquals(listOf(1L), m.map { it.id })
    }
    @Test fun remoteRowFromAnotherPhoneIsAddedWithNegativeId() {
        val a = tx(1, 0)
        val other = tx(2, 100_000, 77.0, "other phone message")
        val m = SourceMerge.merge(listOf(a), listOf(remote(other, 7, "01111111111")))
        assertEquals(2, m.size)
        assertTrue(m.any { it.id == -8L && it.amount == 77.0 })
    }
    @Test fun mergedListIsNewestFirst() {
        val a = tx(1, 0); val b = tx(2, 5000, 5.0, "newer")
        val m = SourceMerge.merge(listOf(a, b), emptyList())
        assertEquals(listOf(2L, 1L), m.map { it.id })
    }
    @Test fun excludedLocalRowStillBlocksItsRemoteEcho() {
        val a = tx(1, 0)
        val visibleLocal = emptyList<Tx>()
        val m = SourceMerge.merge(visibleLocal, listOf(remote(a, 5)), allLocal = listOf(a))
        assertTrue(m.isEmpty())
    }
    @Test fun blankCidRemoteRowIsNeverDroppedByGuessing() {
        val a = tx(1, 0)
        val m = SourceMerge.merge(listOf(a), listOf(remote(a, 5).copy(cid = "")))
        assertEquals(2, m.size)
    }
    @Test fun emptyInputsAreSafe() {
        assertTrue(SourceMerge.merge(emptyList(), emptyList()).isEmpty())
    }

    @Test fun pairKeyIsOrderIndependent() {
        val a = tx(3, 0); val b = tx(9, M)
        assertEquals(DupReview.pairKey(a, b), DupReview.pairKey(b, a))
        assertTrue(DupReview.pairKey(a, b).contains(DupReview.keyOf(a)))
    }
    @Test fun excludedSideRemovesThePairFromPendingAndFromTotals() {
        val l = listOf(tx(1, 0), tx(2, M))
        assertTrue(DupReview.pendingOf(l, setOf(DupReview.keyOf(l[1])), emptySet()).isEmpty())
        assertEquals(listOf(1L), DupReview.visibleOf(l, setOf(DupReview.keyOf(l[1]))).map { it.id })
    }
    @Test fun keptPairLeavesPendingButBothRowsStayVisible() {
        val l = listOf(tx(1, 0), tx(2, M))
        assertTrue(DupReview.pendingOf(l, emptySet(), setOf(DupReview.pairKey(l[0], l[1]))).isEmpty())
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
    }
    @Test fun keepingOnePairDoesNotHideADifferentPair() {
        val l = listOf(tx(1, 0), tx(2, M), tx(3, 2 * M))
        val kept = DupReview.pairKey(l[0], l[1])
        val p = DupReview.pendingOf(l, emptySet(), setOf(kept))
        assertTrue(p.isNotEmpty())
        assertTrue(p.none { DupReview.pairKey(it.first, it.second) == kept })
    }
    @Test fun excludingAnUnknownIdChangesNothing() {
        val l = listOf(tx(1, 0), tx(2, M))
        assertEquals(2, DupReview.visibleOf(l, setOf("999")).size)
        assertEquals(1, DupReview.pendingOf(l, setOf("999"), emptySet()).size)
    }
    @Test fun contentKeysAreNotRowNumbers() {
        val a = tx(1, 0)
        assertTrue(DupReview.keyOf(a).contains("\u0001"))
        assertNotEquals("1", DupReview.keyOf(a))
    }
    @Test fun identicalTransfersFarApartAreBothCountedAndNeverPending() {
        val l = listOf(tx(1, 0), tx(2, 60 * M))
        assertTrue(DupReview.pendingOf(l, emptySet(), emptySet()).isEmpty())
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
    }
}

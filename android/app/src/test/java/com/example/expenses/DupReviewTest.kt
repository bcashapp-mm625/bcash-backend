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
        assertEquals(listOf(1L), DupReview.visibleOf(l, setOf(DupReview.keyOf(l[1]))).map { it.id })
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
        assertTrue(DupReview.pendingOf(l, setOf(DupReview.keyOf(l[1])), emptySet()).isEmpty())
    }
    @Test fun keepBothRemovesFromPendingOnly() {
        val l = listOf(tx(1, 0), tx(2, 60_000L))
        val k = setOf(DupReview.pairKey(l[0], l[1]))
        assertTrue(DupReview.pendingOf(l, emptySet(), k).isEmpty())
        assertEquals(2, DupReview.visibleOf(l, emptySet()).size)
    }
    @Test fun farApartOrDifferentAmountIsNotAPair() {
        assertTrue(DupReview.pendingOf(listOf(tx(1, 0), tx(2, 30 * 60_000L)), emptySet(), emptySet()).isEmpty())
        assertTrue(DupReview.pendingOf(listOf(tx(1, 0), tx(2, 60_000L, 251.0)), emptySet(), emptySet()).isEmpty())
    }
}

class DupReviewSafetyTest {
    @Test fun keyIsTheMessageContentNotTheRowNumber() {
        val a = Tx(id = 1, amount = 250.0, type = "OUT", party = "p", sender = "S", body = "b", date = 1000L)
        val sameContentNewRow = a.copy(id = 99)
        val movedInTime = a.copy(date = 2000L)
        assertEquals(DupReview.keyOf(a), DupReview.keyOf(sameContentNewRow))
        assertNotEquals(DupReview.keyOf(a), DupReview.keyOf(movedInTime))
    }
    @Test fun excludedRowEchoCannotReenterMerge() {
        val a = Tx(id = 1, amount = 250.0, type = "OUT", party = "p", sender = "S", body = "b", date = 0)
        val b = a.copy(id = 2, date = 60_000L)
        val visible = listOf(a)
        val echo = Api.RTx(seq = 9, amount = 250.0, type = "OUT", party = "p", sender = "S", ts = 60_000L, phone = "", cid = Api.cid(b))
        assertEquals(1, SourceMerge.merge(visible, listOf(echo), listOf(a, b)).size)
        // after undo the row is visible again and still not duplicated by its echo
        assertEquals(2, SourceMerge.merge(listOf(a, b), listOf(echo), listOf(a, b)).size)
    }
    @Test fun uncertainMessageDoesNotRecordBalance() {
        assertFalse(Importer.mayRecordBalance("تم خصم مبلغ من حسابك رصيدك 1000 جنيه"))
        assertTrue(Importer.mayRecordBalance("رصيدك الحالي 1000 جنيه"))
    }
}

class FeedBoundaryTest {
    @Test fun feedJsonKeepsCidAndNeverBecomesMergedSource() {
        val j = org.json.JSONObject().put("transactions", org.json.JSONArray().put(org.json.JSONObject()
            .put("seq", 3).put("phone", "+20100").put("amount", 50.0).put("kind", "IN").put("party", "p").put("cid", "abc123")))
        val f = Api.parseFeedTxs(j)
        assertEquals(1, f.size); assertEquals("abc123", f[0].cid); assertEquals("IN", f[0].type)
        // Call-path boundary: merged list is built only from Api.remoteTx (cid-carrying, other phones). Documented in FeedService/Home.
        val local = listOf(Tx(id = 1, amount = 50.0, type = "IN", party = "p", sender = "S", body = "b", date = 0))
        assertEquals(2, SourceMerge.merge(local, f, local).size) // a cid-less/unknown remote row is never guessed-matched or deleted
    }
}

package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class DedupTest {
    private fun tx(id: Long, d: Long, body: String = "تم خصم 100 جنيه", s: String = "CIB") = Tx(id = id, amount = 100.0, type = "OUT", party = "", sender = s, body = body, date = d)
    @Test fun liveAndInboxCopiesMerge() {
        val l = listOf(tx(1, 1_000_000), tx(2, 1_000_000))
        assertEquals(listOf(2L), Dedup.duplicateIds(l, Importer.DUP_WINDOW_MS))
    }
    @Test fun genuineIdenticalTransfersSecondsApartKept() { assertTrue(Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 1000)), Importer.DUP_WINDOW_MS).isEmpty()) }
    @Test fun farApartKept() { assertTrue(Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 3_600_000)), Importer.DUP_WINDOW_MS).isEmpty()) }
    @Test fun differentBodyOrSenderKept() {
        assertTrue(Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 1000, body = "تم خصم 200 جنيه"), tx(3, 1000, s = "NBE")), Importer.DUP_WINDOW_MS).isEmpty())
    }
    @Test fun manualNeverDeleted() {
        assertTrue(Dedup.duplicateIds(listOf(tx(1, 0, body = "[يدوي] قهوة"), tx(2, 10, body = "[يدوي] قهوة")), Importer.DUP_WINDOW_MS).isEmpty())
    }
    @Test fun threeCopiesKeepOldest() {
        assertEquals(listOf(2L, 3L), Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 0), tx(3, 0)), Importer.DUP_WINDOW_MS))
    }
    @Test fun candidatesAreNotConfirmedDuplicates() {
        val a=tx(1,0); val b=tx(2,4000)
        assertEquals(1,Dedup.possiblePairs(listOf(a,b)).size)
        assertTrue(Dedup.duplicateIds(listOf(a,b),0).isEmpty())
    }
}

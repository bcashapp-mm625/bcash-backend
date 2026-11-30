package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class DedupTest {
    private fun tx(id: Long, d: Long, body: String = "تم خصم 100 جنيه", s: String = "CIB") = Tx(id = id, amount = 100.0, type = "OUT", party = "", sender = s, body = body, date = d)
    @Test fun liveAndInboxCopiesMerge() {
        val l = listOf(tx(1, 1_000_000), tx(2, 1_000_000 - 4000))
        assertEquals(listOf(1L), Dedup.duplicateIds(l, Importer.DUP_WINDOW_MS))
    }
    @Test fun farApartKept() { assertTrue(Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 3_600_000)), Importer.DUP_WINDOW_MS).isEmpty()) }
    @Test fun differentBodyOrSenderKept() {
        assertTrue(Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 1000, body = "تم خصم 200 جنيه"), tx(3, 1000, s = "NBE")), Importer.DUP_WINDOW_MS).isEmpty())
    }
    @Test fun manualNeverDeleted() {
        assertTrue(Dedup.duplicateIds(listOf(tx(1, 0, body = "[يدوي] قهوة"), tx(2, 10, body = "[يدوي] قهوة")), Importer.DUP_WINDOW_MS).isEmpty())
    }
    @Test fun threeCopiesKeepOldest() {
        assertEquals(listOf(2L, 3L), Dedup.duplicateIds(listOf(tx(1, 0), tx(2, 1000), tx(3, 2000)), Importer.DUP_WINDOW_MS))
    }
}

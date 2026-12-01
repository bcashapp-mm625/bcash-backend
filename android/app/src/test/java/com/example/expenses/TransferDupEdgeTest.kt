package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** Synthetic edge cases for internal-transfer, reversal and duplicate-pair detection. */
class TransferDupEdgeTest {
    private val M = 60_000L
    private fun tx(id: Long, type: String, amt: Double, sender: String, date: Long, body: String = "synthetic $type") =
        Tx(id = id, amount = amt, type = type, party = "p", sender = sender, body = body, date = date)

    @Test fun transferBetweenTwoWalletsWithinWindowIsInternal() {
        val l = listOf(tx(1, "OUT", 500.0, "vodafone", 0), tx(2, "IN", 500.0, "orange", 9 * M))
        assertEquals(setOf(1L, 2L), Transfers.internalIds(l))
    }
    @Test fun transferOutsideWindowIsNotInternal() {
        val l = listOf(tx(1, "OUT", 500.0, "vodafone", 0), tx(2, "IN", 500.0, "orange", 11 * M))
        assertTrue(Transfers.internalIds(l).isEmpty())
    }
    @Test fun sameWalletOutAndInIsNotInternal() {
        val l = listOf(tx(1, "OUT", 500.0, "vodafone", 0), tx(2, "IN", 500.0, "vodafone", M))
        assertTrue(Transfers.internalIds(l).isEmpty())
    }
    @Test fun differentAmountIsNotInternal() {
        val l = listOf(tx(1, "OUT", 500.0, "vodafone", 0), tx(2, "IN", 499.0, "orange", M))
        assertTrue(Transfers.internalIds(l).isEmpty())
    }
    @Test fun oneInMatchesOnlyOneOut() {
        val l = listOf(tx(1, "OUT", 100.0, "vodafone", 0), tx(2, "OUT", 100.0, "vodafone", M), tx(3, "IN", 100.0, "orange", 2 * M))
        assertEquals(2, Transfers.internalIds(l).size)
    }
    @Test fun refundMatchesEarlierSpendInSameWallet() {
        val l = listOf(tx(1, "OUT", 80.0, "vodafone", 0), tx(2, "IN", 80.0, "vodafone", 86_400_000L, "refund synthetic"))
        assertEquals(setOf(1L, 2L), Transfers.reversalIds(l))
    }
    @Test fun refundWithoutRefundWordIsNotAReversal() {
        val l = listOf(tx(1, "OUT", 80.0, "vodafone", 0), tx(2, "IN", 80.0, "vodafone", M, "synthetic deposit"))
        assertTrue(Transfers.reversalIds(l).isEmpty())
    }
    @Test fun refundOlderThanWindowIsNotAReversal() {
        val l = listOf(tx(1, "OUT", 80.0, "vodafone", 0), tx(2, "IN", 80.0, "vodafone", 15L * 86_400_000L, "refund synthetic"))
        assertTrue(Transfers.reversalIds(l).isEmpty())
    }
    @Test fun refundBeforeTheSpendIsNotAReversal() {
        val l = listOf(tx(1, "IN", 80.0, "vodafone", 0, "refund synthetic"), tx(2, "OUT", 80.0, "vodafone", M))
        assertTrue(Transfers.reversalIds(l).isEmpty())
    }
    @Test fun manualRowsAreNeverPaired() {
        val l = listOf(tx(1, "OUT", 50.0, "vodafone", 0, "[يدوي] x"), tx(2, "IN", 50.0, "orange", M, "[يدوي] y"))
        assertTrue(Transfers.internalIds(l).isEmpty())
    }
    @Test fun duplicatePairAtExactlyTenMinutesIsPendingAndAtElevenIsNot() {
        val a = tx(1, "OUT", 10.0, "S", 0, "same"); 
        assertEquals(1, Dedup.possiblePairs(listOf(a, a.copy(id = 2, date = 10 * M))).size)
        assertTrue(Dedup.possiblePairs(listOf(a, a.copy(id = 2, date = 11 * M))).isEmpty())
    }
    @Test fun differentTypeOrPartyIsNotADuplicatePair() {
        val a = tx(1, "OUT", 10.0, "S", 0, "same")
        assertTrue(Dedup.possiblePairs(listOf(a, a.copy(id = 2, type = "IN", date = M))).isEmpty())
        assertTrue(Dedup.possiblePairs(listOf(a, a.copy(id = 2, party = "q", date = M))).isEmpty())
    }
    @Test fun manualAndCsvRowsAreNotDuplicatePairs() {
        val a = tx(1, "OUT", 10.0, "S", 0, "csv|same")
        assertTrue(Dedup.possiblePairs(listOf(a, a.copy(id = 2, date = M))).isEmpty())
    }
}

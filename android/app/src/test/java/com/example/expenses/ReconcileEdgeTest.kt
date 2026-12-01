package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

/** Synthetic balance-reconciliation cases: a gap means a message was probably missed. */
class ReconcileEdgeTest {
    private fun t(id: Long, type: String, amt: Double, bal: String, date: Long, extra: String = "", sender: String = "vodafone") =
        Tx(id = id, amount = amt, type = type, party = "p", sender = sender, body = "synthetic $extra balance $bal", date = date)

    @Test fun consistentChainHasNoGap() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), t(2, "OUT", 200.0, "800", 2), t(3, "IN", 50.0, "850", 3))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun missingMessageShowsGapWithRightDifference() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), t(3, "OUT", 100.0, "600", 3))
        val g = Reconcile.gaps(l).single()
        assertEquals(900.0, g.expected, 0.001)
        assertEquals(600.0, g.actual, 0.001)
        assertEquals(-300.0, g.diff, 0.001)
    }
    @Test fun halfPoundRoundingIsTolerated() {
        val l = listOf(t(1, "IN", 100.0, "100", 1), t(2, "OUT", 10.0, "90.5", 2))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun oneAndAHalfPoundOffIsAGap() {
        val l = listOf(t(1, "IN", 100.0, "100", 1), t(2, "OUT", 10.0, "91.6", 2))
        assertEquals(1, Reconcile.gaps(l).size)
    }
    @Test fun feeIsSubtractedFromOutgoing() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), t(2, "OUT", 100.0, "895", 2, "fees 5"))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun arabicDigitFeeIsRead() {
        assertEquals(5.5, Reconcile.fee("رسوم ٥٫٥ جنيه"), 0.001)
        assertEquals(0.0, Reconcile.fee("no fee text here"), 0.001)
    }
    @Test fun inputOrderDoesNotMatter() {
        val l = listOf(t(2, "OUT", 200.0, "800", 2), t(1, "IN", 1000.0, "1000", 1))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun walletsAreChainedSeparately() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), t(2, "IN", 50.0, "50", 2, sender = "orange"), t(3, "OUT", 100.0, "900", 3))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun manualAndNoBalanceRowsAreSkippedNotBroken() {
        val manual = t(2, "OUT", 999.0, "1", 2).copy(body = "[يدوي] x balance 1")
        val noBal = Tx(id = 3, amount = 10.0, type = "OUT", party = "p", sender = "vodafone", body = "synthetic no figure", date = 3)
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), manual, noBal, t(4, "OUT", 100.0, "900", 4))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun firstMessageNeverReportsGap() {
        assertTrue(Reconcile.gaps(listOf(t(1, "OUT", 100.0, "5", 1))).isEmpty())
    }
}

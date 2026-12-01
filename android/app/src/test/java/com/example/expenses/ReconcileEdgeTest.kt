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

    @Test fun twoCardsAtOneBankAreNotChainedTogether() {
        val l = listOf(
            t(1, "IN", 1000.0, "1000", 1, "card **** 1111", "CIB"),
            t(2, "IN", 500.0, "500", 2, "card **** 2222", "CIB"),
            t(3, "OUT", 100.0, "900", 3, "card **** 1111", "CIB"),
            t(4, "OUT", 50.0, "450", 4, "card **** 2222", "CIB"))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun realGapOnOneCardIsStillReportedWithItsAccount() {
        val l = listOf(
            t(1, "IN", 1000.0, "1000", 1, "card **** 1111", "CIB"),
            t(2, "IN", 500.0, "500", 2, "card **** 2222", "CIB"),
            t(3, "OUT", 100.0, "700", 3, "card **** 1111", "CIB"))
        val g = Reconcile.gaps(l).single()
        assertEquals("1111", g.account)
        assertEquals(900.0, g.expected, 0.001)
    }
    @Test fun messagesWithoutDigitsBehaveAsBefore() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1, "", "CIB"), t(3, "OUT", 100.0, "600", 3, "", "CIB"))
        assertEquals("", Reconcile.gaps(l).single().account)
    }
    @Test fun accountParsing() {
        assertEquals("1234", Reconcile.account("تم الخصم من حساب رقم ****1234 بمبلغ 50"))
        assertEquals("5678", Reconcile.account("Card ending xx5678 purchase"))
        assertEquals("1234", Reconcile.account("بطاقة ١٢٣٤"))
        assertEquals("", Reconcile.account("balance 1500 on 2026"))
        assertEquals("", Reconcile.account("حساب 123456 رصيد"))
    }
    @Test fun sameTimestampUsesArrivalOrder() {
        // الرسالة الأقدم (id 1) لازم تتحسب الأول حتى لو جت تانية في القايمة
        val l = listOf(t(2, "OUT", 200.0, "800", 5), t(1, "IN", 1000.0, "1000", 5))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }

    @Test fun hintDirection() {
        assertEquals("غالبا فاتك صرف حوالي 300.00", Reconcile.hint(Gap("w", 1, 900.0, 600.0)))
        assertEquals("غالبا فاتك دخل حوالي 50.00", Reconcile.hint(Gap("w", 1, 100.0, 150.0)))
    }

    @Test fun pendingReviewCountsOnlySameWalletAndSpan() {
        val g = Gap(Wallets.detect("CIB", ""), 100L, 900.0, 600.0, "", 50L)
        val inSpan = ReviewItem("CIB", "synthetic unclear", 80L)
        assertEquals(1, Reconcile.pendingReview(g, listOf(inSpan)))
        assertEquals(0, Reconcile.pendingReview(g, listOf(ReviewItem("CIB", "x", 40L), ReviewItem("CIB", "x", 101L), ReviewItem("CIB", "x", 50L))))
        assertNotEquals(Wallets.detect("CIB", ""), Wallets.detect("BANQUE MISR", ""))
        assertEquals(0, Reconcile.pendingReview(g, listOf(ReviewItem("BANQUE MISR", "x", 80L))))
    }
    @Test fun pendingReviewRespectsAccountDigits() {
        val g = Gap(Wallets.detect("CIB", ""), 100L, 900.0, 600.0, "1111", 50L)
        assertEquals(0, Reconcile.pendingReview(g, listOf(ReviewItem("CIB", "card **** 2222 unclear", 80L))))
        assertEquals(1, Reconcile.pendingReview(g, listOf(ReviewItem("CIB", "card **** 1111 unclear", 80L))))
        assertEquals(1, Reconcile.pendingReview(g, listOf(ReviewItem("CIB", "unclear no digits", 80L))))
    }
    @Test fun gapCarriesPreviousMessageDate() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 10), t(3, "OUT", 100.0, "600", 30))
        assertEquals(10L, Reconcile.gaps(l).single().since)
    }

    @Test fun dismissKeyChangesWhenBalanceChanges() {
        val a = Gap("w", 1, 900.0, 600.0, "1111")
        val b = Gap("w", 2, 900.0, 650.0, "1111")
        assertNotEquals(GapDismiss.key(a), GapDismiss.key(b))
        assertEquals(GapDismiss.key(a), GapDismiss.key(a.copy(date = 99, expected = 1.0)))
        assertEquals(listOf(b), GapDismiss.visible(listOf(a, b), setOf(GapDismiss.key(a))))
        assertEquals(listOf(a, b), GapDismiss.visible(listOf(a, b), emptySet()))
    }

    private fun nb(id: Long, type: String, amt: Double, date: Long) =
        Tx(id = id, amount = amt, type = type, party = "p", sender = "vodafone", body = "synthetic no figure", date = date)

    @Test fun messageWithoutBalanceDoesNotCreateFalseGap() {
        // الرصيد الحقيقي: 1000 - 100 (من غير رصيد في الرسالة) - 100 = 800
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), nb(2, "OUT", 100.0, 2), t(3, "OUT", 100.0, "800", 3))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
    @Test fun realGapAfterABalanceLessMessageIsStillFound() {
        val l = listOf(t(1, "IN", 1000.0, "1000", 1), nb(2, "OUT", 100.0, 2), t(3, "OUT", 100.0, "800", 3), t(5, "OUT", 100.0, "500", 5))
        val g = Reconcile.gaps(l).single()
        assertEquals(700.0, g.expected, 0.001); assertEquals(500.0, g.actual, 0.001)
    }
    @Test fun twoWalletsInterleavedWithBalanceLessMessagesStayClean() {
        val l = listOf(
            t(1, "IN", 1000.0, "1000", 1), t(2, "IN", 300.0, "300", 2, sender = "orange"),
            nb(3, "IN", 50.0, 3), t(4, "OUT", 20.0, "300", 4, sender = "orange").copy(body = "synthetic balance 280"),
            t(5, "OUT", 100.0, "950", 5))
        assertTrue(Reconcile.gaps(l).isEmpty())
    }
}

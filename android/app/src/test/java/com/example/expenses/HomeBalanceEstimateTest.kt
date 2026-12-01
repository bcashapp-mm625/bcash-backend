package com.example.expenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** أرصدة الصفحة الرئيسية: آخر رصيد رسمي + الحركات اللي بعده. بيانات مصنوعة، مفيش رسائل حقيقية. */
class HomeBalanceEstimateTest {
    private val bm = "بنك مصر"
    private val vf = "فودافون كاش"
    private val anchor = 1_000_000L

    private fun tx(amount: Double, type: String, date: Long, sender: String = "BANQUE MISR", body: String = "تم تحويل مبلغ") =
        Tx(amount = amount, type = type, party = "", sender = sender, body = body, date = date)

    private fun balances(vararg p: Pair<String, Pair<Double, Long>>) = p.toMap()

    @Test fun noMovementsMeansNotEstimated() {
        val e = WalletStats.homeEstimates(balances(bm to (140_000.0 to anchor)), emptyList())
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertFalse(e.getValue(bm).third)
        assertEquals(anchor, e.getValue(bm).second)
    }

    @Test fun outgoingAfterAnchorIsSubtracted() {
        val e = WalletStats.homeEstimates(balances(bm to (140_000.0 to anchor)), listOf(tx(50_000.0, "OUT", anchor + 5_000)))
        assertEquals(90_000.0, e.getValue(bm).first, 0.001)
        assertTrue(e.getValue(bm).third)
    }

    @Test fun incomingAfterAnchorIsAdded() {
        val e = WalletStats.homeEstimates(balances(bm to (1_000.0 to anchor)), listOf(tx(1_297.5, "IN", anchor + 5_000)))
        assertEquals(2_297.5, e.getValue(bm).first, 0.001)
        assertTrue(e.getValue(bm).third)
    }

    @Test fun severalMovementsAddUp() {
        val e = WalletStats.homeEstimates(
            balances(bm to (140_000.0 to anchor)),
            listOf(tx(50_000.0, "OUT", anchor + 5_000), tx(70_000.0, "OUT", anchor + 6_000), tx(1_297.5, "IN", anchor + 7_000))
        )
        assertEquals(21_297.5, e.getValue(bm).first, 0.001)
    }

    @Test fun movementsBeforeAnchorAreAlreadyInTheBalance() {
        val e = WalletStats.homeEstimates(balances(bm to (140_000.0 to anchor)), listOf(tx(50_000.0, "OUT", anchor - 60_000)))
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertFalse(e.getValue(bm).third)
    }

    @Test fun movementAtTheAnchorInstantIsNotCountedTwice() {
        // رسالة الرصيد نفسها ممكن تكون عملية مسجلة في نفس اللحظة
        val e = WalletStats.homeEstimates(balances(bm to (140_000.0 to anchor)), listOf(tx(50_000.0, "OUT", anchor + 400)))
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertFalse(e.getValue(bm).third)
    }

    @Test fun movementThatCarriesItsOwnBalanceIsNotCounted() {
        // الرسالة دي بتثبت الرصيد الرسمي بنفسها، فمش بتتحسب مرتين
        val e = WalletStats.homeEstimates(
            balances(bm to (140_000.0 to anchor)),
            listOf(tx(50_000.0, "OUT", anchor + 5_000, body = "تم تحويل 50000 جنيه، رصيدك 90000 جنيه"))
        )
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertFalse(e.getValue(bm).third)
    }

    @Test fun otherWalletsMovementsDoNotTouchThisWallet() {
        val e = WalletStats.homeEstimates(
            balances(bm to (140_000.0 to anchor), vf to (1_305.14 to anchor)),
            listOf(tx(500.0, "OUT", anchor + 5_000, sender = "VF-Cash", body = "تم خصم 500 جنيه"))
        )
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertEquals(805.14, e.getValue(vf).first, 0.001)
    }

    @Test fun manualEntryOnAWalletCounts() {
        val e = WalletStats.homeEstimates(balances(bm to (1_000.0 to anchor)), listOf(tx(250.0, "OUT", anchor + 5_000, sender = bm, body = "[يدوي] ATM")))
        assertEquals(750.0, e.getValue(bm).first, 0.001)
    }

    @Test fun walletWithoutStoredBalanceHasNoEstimate() {
        val e = WalletStats.homeEstimates(emptyMap(), listOf(tx(500.0, "OUT", anchor + 5_000)))
        assertTrue(e.isEmpty())
    }

    @Test fun totalIsTheSumOfEstimates() {
        val e = WalletStats.homeEstimates(
            balances(bm to (140_000.0 to anchor), vf to (1_305.14 to anchor)),
            listOf(tx(120_000.0, "OUT", anchor + 5_000))
        )
        assertEquals(21_305.14, e.values.sumOf { it.first }, 0.001)
    }

    @Test fun estimateNeverGoesBelowZeroGuardIsNotAssumed() {
        // التطبيق بيعرض الرقم زي ما هو (ممكن يبقى سالب لو الحركات أكتر من الرصيد) — بنثبت السلوك الحالي
        val e = WalletStats.homeEstimates(balances(vf to (100.0 to anchor)), listOf(tx(500.0, "OUT", anchor + 5_000, sender = "VF-Cash")))
        assertEquals(-400.0, e.getValue(vf).first, 0.001)
    }

    // ---- الرقم الكبير في الرئيسية: لازم يساوي مجموع أرقام المحافظ المعروضة بالظبط ----

    @Test fun homeTotalUsesTheMovingFigureNotTheLastOfficialOne() {
        // دي كانت المشكلة: الرقم الكبير كان بيجمع آخر رصيد رسمي بس، والكروت كانت بتتحرك
        val total = WalletStats.homeTotal(balances(bm to (140_000.0 to anchor)), listOf(tx(50_000.0, "OUT", anchor + 5_000)))
        assertEquals(90_000.0, total, 0.001)
    }

    @Test fun homeTotalIsTheSumOfTheFiguresShownUnderIt() {
        val bals = balances(bm to (140_000.0 to anchor), vf to (1_305.14 to anchor))
        val txs = listOf(tx(50_000.0, "OUT", anchor + 5_000), tx(1_297.5, "IN", anchor + 6_000, sender = "VF-Cash", body = "تم استلام مبلغ"))
        val shown = WalletStats.homeEstimates(bals, txs, emptySet())
        assertEquals(shown.values.sumOf { it.first }, WalletStats.homeTotal(bals, txs), 0.001)
        assertEquals(140_000.0 - 50_000.0 + 1_305.14 + 1_297.5, WalletStats.homeTotal(bals, txs), 0.001)
    }

    @Test fun excludedMovementDoesNotMoveTheTotal() {
        // زوج مكرر: حركتين 50,000، والمستخدم استبعد التانية
        val first = tx(50_000.0, "OUT", anchor + 5_000).copy(id = 11)
        val dup = tx(50_000.0, "OUT", anchor + 5_100).copy(id = 12)
        val bals = balances(bm to (140_000.0 to anchor))
        assertEquals(90_000.0, WalletStats.homeTotal(bals, listOf(first, dup), setOf(DupReview.keyOf(dup))), 0.001)
        assertEquals(40_000.0, WalletStats.homeTotal(bals, listOf(first, dup), emptySet()), 0.001)
    }

    @Test fun excludedMovementDoesNotMarkTheFigureAsMoving() {
        val dup = tx(50_000.0, "OUT", anchor + 5_000).copy(id = 21)
        val e = WalletStats.homeEstimates(balances(bm to (140_000.0 to anchor)), listOf(dup), setOf(DupReview.keyOf(dup)))
        assertEquals(140_000.0, e.getValue(bm).first, 0.001)
        assertFalse(e.getValue(bm).third)
    }

    @Test fun walletWithoutStoredBalanceAddsNothingToTheTotal() {
        // محفظة مضافة وليها حركات بس مفيش رصيد رسمي مسجل: مش بتظهر تحت، فمش بتزيد في الرقم الكبير
        val bals = balances(bm to (140_000.0 to anchor))
        val txs = listOf(tx(500.0, "OUT", anchor + 5_000, sender = "VF-Cash", body = "تم خصم 500 جنيه"))
        val shown = WalletStats.homeEstimates(bals, txs)
        assertFalse(shown.containsKey(vf))
        assertEquals(140_000.0, WalletStats.homeTotal(bals, txs), 0.001)
    }

    @Test fun emptyBalancesGiveZeroTotalSoTheScreenFallsBackToNetMovement() {
        assertEquals(0.0, WalletStats.homeTotal(emptyMap(), listOf(tx(500.0, "OUT", anchor + 5_000))), 0.001)
    }
}

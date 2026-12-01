package com.example.expenses

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewDecisionTest {
    private lateinit var ctx: Context
    private var pushes = 0
    private val body = "تم تحويل ١٠٠ جنيه إلى أحمد. رصيدك ٣٠٠ جنيه"
    private val newer = "تم تحويل ٥٠ جنيه إلى أحمد. رصيدك ٥٠٠ جنيه"
    private val wallet = "فودافون كاش"

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { AppDb.get(ctx).dao().deleteAll() }
        pushes = 0
        Importer.balancePush = { _, _, _, _ -> pushes++ }   // no network in tests
    }
    @After fun tearDown() { Importer.balancePush = { c, w, b, d -> Api.pushBalance(c, w, b, d, false) } }

    private fun item(b: String, d: Long) = ReviewItem("Vodafone Cash", b, d)

    @Test fun outDecisionSavesRowAndAppliesBalance() {
        val it0 = item(body, 2_000L)
        ReviewStore.add(ctx, it0.sender, it0.body, it0.date)
        assertTrue(runBlocking { ReviewDecision.decide(ctx, it0, "OUT", 100.0) })
        assertEquals(1, runBlocking { AppDb.get(ctx).dao().count() })
        assertEquals(300.0, Wallets.load(ctx)[wallet]?.first ?: -1.0, 0.001)
        assertEquals(1, pushes)
        assertTrue(ReviewStore.load(ctx).isEmpty())
    }
    @Test fun olderMessageCannotReplaceNewerBalance() {
        Wallets.set(ctx, wallet, 500.0, 5_000L)
        assertTrue(runBlocking { ReviewDecision.decide(ctx, item(body, 2_000L), "OUT", 100.0) })
        assertEquals(500.0, Wallets.load(ctx)[wallet]?.first ?: -1.0, 0.001)
        assertEquals(0, pushes)
    }
    @Test fun ignoreLeavesBalanceAndRowsUnchanged() {
        val it0 = item(body, 2_000L)
        ReviewStore.add(ctx, it0.sender, it0.body, it0.date)
        ReviewStore.remove(ctx, it0)   // the Ignore path does not call decide()
        assertTrue(Wallets.load(ctx).isEmpty())
        assertEquals(0, runBlocking { AppDb.get(ctx).dao().count() })
        assertEquals(0, pushes)
    }
    @Test fun duplicateRowDoesNotReapplyBalanceButClearsReview() {
        val it0 = item(body, 2_000L)
        assertTrue(runBlocking { ReviewDecision.decide(ctx, it0, "OUT", 100.0) })
        Wallets.set(ctx, wallet, 777.0, 9_000L)
        ReviewStore.add(ctx, it0.sender, it0.body, it0.date)
        assertTrue(runBlocking { ReviewDecision.decide(ctx, it0, "OUT", 100.0) })   // unique index ignores second insert
        assertEquals(1, runBlocking { AppDb.get(ctx).dao().count() })
        assertEquals(777.0, Wallets.load(ctx)[wallet]?.first ?: -1.0, 0.001)
        assertTrue(ReviewStore.load(ctx).isEmpty())
    }

    @Test fun inDecisionSavesIncomeAndAppliesBalance() {
        val it0 = item(body, 3_000L)
        ReviewStore.add(ctx, it0.sender, it0.body, it0.date)
        assertTrue(runBlocking { ReviewDecision.decide(ctx, it0, "IN", 100.0) })
        val rows = runBlocking { AppDb.get(ctx).dao().snapshot() }
        assertEquals(1, rows.size); assertEquals("IN", rows[0].type)
        assertEquals(300.0, Wallets.load(ctx)[wallet]?.first ?: -1.0, 0.001)
    }
    @Test fun failedSaveKeepsReviewItemAndAppliesNoBalance() {
        val it0 = item(body, 2_000L)
        ReviewStore.add(ctx, it0.sender, it0.body, it0.date)
        ReviewDecision.insertOverride = { throw IllegalStateException("forced db failure") }
        try {
            assertFalse(runBlocking { ReviewDecision.decide(ctx, it0, "OUT", 100.0) })
        } finally { ReviewDecision.insertOverride = null }
        assertEquals(1, ReviewStore.load(ctx).size)
        assertTrue(Wallets.load(ctx).isEmpty())
        assertEquals(0, runBlocking { AppDb.get(ctx).dao().count() })
        assertEquals(0, pushes)
    }
    @Test fun excludedRowsDoNotAffectToolsInsights() {
        val a = Tx(id = 1, amount = 250.0, type = "OUT", party = "p", sender = "S", body = "b", date = System.currentTimeMillis() - 60_000L)
        val b = a.copy(id = 2, date = a.date + 120_000L)
        val withBoth = B1.insights(listOf(a, b)).joinToString("|") { it.title + ":" + it.text }
        val visible = DupReview.visibleOf(listOf(a, b), setOf(DupReview.keyOf(b)))
        val afterExclude = B1.insights(visible).joinToString("|") { it.title + ":" + it.text }
        val single = B1.insights(listOf(a)).joinToString("|") { it.title + ":" + it.text }
        assertNotEquals(withBoth, afterExclude)      // the excluded row really changed the calculation
        assertEquals(single, afterExclude)           // and excluding it equals never having it
    }
}

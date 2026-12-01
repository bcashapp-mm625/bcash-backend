package com.example.expenses

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الاستبعاد بقى مربوط بمحتوى الرسالة مش برقم الصف، عشان إعادة قراءة الرسائل أو حذف الكل
 * ما تخلّيش استبعاد قديم يمسك صف تاني. بيانات مصنوعة بالكامل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExclusionMigrationTest {
    private lateinit var ctx: Context
    private val anchor = 1_700_000_000_000L

    private fun msg(date: Long, amount: Double = 50_000.0, body: String = "تم تحويل مبلغ") =
        Tx(amount = amount, type = "OUT", party = "", sender = "BANQUE MISR", body = body, date = date)

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().clear().commit()
        DupReview.tick.value = 0
        DupReview.notice.value = null
        runBlocking { AppDb.get(ctx).dao().deleteAll() }
    }

    private fun insert(t: Tx): Tx {
        val id = runBlocking { AppDb.get(ctx).dao().insert(t) }
        return t.copy(id = id)
    }

    private fun rows() = runBlocking { AppDb.get(ctx).dao().snapshot() }

    @Test fun legacyRowIdExclusionsAreClearedOnceOnUpgrade() {
        // الحالة القديمة: أرقام صفوف مخزنة من غير علامة الإصدار
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().putStringSet("x", setOf("5", "7")).commit()
        val a = insert(msg(anchor))
        val b = insert(msg(anchor + 60_000L, body = "second"))
        assertEquals(0, DupReview.excluded(ctx).size)
        assertEquals(2, DupReview.visible(ctx, rows()).size)
        assertTrue(DupReview.visible(ctx, listOf(a, b)).isNotEmpty())
    }

    @Test fun exclusionSurvivesARescanThatChangesRowIds() {
        val keep = insert(msg(anchor, body = "first"))
        val dup = insert(msg(anchor + 60_000L, body = "first"))
        DupReview.exclude(ctx, dup)
        assertEquals(listOf(dup.id), DupReview.excludedRows(ctx, rows()).map { it.id })

        // إعادة قراءة الرسائل: الجدول يتمسح والرسايل تترجع بأرقام صفوف جديدة
        runBlocking {
            AppDb.get(ctx).dao().deleteAll()
            AppDb.get(ctx).dao().insert(keep.copy(id = 0))
            AppDb.get(ctx).dao().insert(dup.copy(id = 0))
        }
        val after = rows()
        assertEquals(2, after.size)
        val excludedAfter = DupReview.excludedRows(ctx, after)
        assertEquals(1, excludedAfter.size)
        assertEquals(DupReview.keyOf(dup), DupReview.keyOf(excludedAfter[0]))
        assertFalse(excludedAfter[0].id == dup.id) // رقم الصف اتغير، والمحتوى هو اللي فضل مربوط
        assertEquals(1, DupReview.visible(ctx, after).size)
    }

    @Test fun deleteAllAndReimportDoesNotResurrectStaleExclusions() {
        val old = insert(msg(anchor, body = "old"))
        DupReview.exclude(ctx, old)
        runBlocking { AppDb.get(ctx).dao().deleteAll() }
        val fresh = insert(msg(anchor + 900_000L, body = "new message"))
        val after = rows()
        assertEquals(1, after.size)
        assertTrue(DupReview.excludedRows(ctx, after).isEmpty())
        assertTrue(DupReview.visible(ctx, after).any { it.id == fresh.id })
    }

    @Test fun excludedRowDoesNotMoveAnyBalanceFigure() {
        val first = insert(msg(anchor + 5_000))
        val dup = insert(msg(anchor + 5_100))
        val bals = mapOf("بنك مصر" to (140_000.0 to anchor))
        assertEquals(40_000.0, WalletStats.homeTotal(bals, rows(), DupReview.excluded(ctx)), 0.001)
        DupReview.exclude(ctx, dup)
        assertEquals(90_000.0, WalletStats.homeTotal(bals, rows(), DupReview.excluded(ctx)), 0.001)
        DupReview.restore(ctx, dup)
        assertEquals(40_000.0, WalletStats.homeTotal(bals, rows(), DupReview.excluded(ctx)), 0.001)
        assertTrue(first.id != dup.id)
    }

    @Test fun aFailedWriteLeavesTheRowsCounted() {
        val a = insert(msg(anchor))
        DupReview.commitOverride = { false }
        try {
            assertFalse(DupReview.exclude(ctx, a))
            assertEquals(1, DupReview.visible(ctx, rows()).size)
            assertTrue(DupReview.notice.value != null)
        } finally { DupReview.commitOverride = null }
    }
}

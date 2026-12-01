package com.example.expenses

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** أزرار الإشعار: الاستبعاد، ولو مش متاح بيرجع لفتح التطبيق. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyActionTest {
    private lateinit var ctx: Context
    private val t = Tx(amount = 700.0, type = "OUT", party = "", sender = "BANQUE MISR", body = "تم خصم 700 جنيه", date = 1_700_000_000_000L, id = 7)

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().clear().commit()
        DupReview.tick.value = 0
    }

    private fun openIntent() = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    @Test fun excludeActionFallsBackToOpeningTheAppWhenItCannotBeBuilt() {
        val open = openIntent()
        assertEquals("مفيش نية استبعاد = الزرار بيفتح التطبيق", open, NotifyActions.pick(null, open))
    }

    @Test fun excludeIntentExistsAndIsUsedWhenAvailable() {
        val ex = NotifyActions.excludeIntent(ctx, t)
        assertNotNull(ex)
        assertEquals(ex, NotifyActions.actionIntent(ctx, t, openIntent()))
    }

    @Test fun theActionActuallyExcludesTheRow() {
        assertTrue(ExcludeReceiver.handle(ctx, t.sender, t.body, t.date, t.amount))
        assertTrue(DupReview.keyOf(t) in DupReview.excluded(ctx))
        assertFalse("مفيش استبعاد من غير نص", ExcludeReceiver.handle(ctx, "S", "", 0L, 1.0))
    }
}

package com.example.expenses

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الافتراضيات الخاصة بالخصوصية: عمليات ما قبل التثبيت مخفية، وأسماء التجار/الأشخاص مش بتتقرأ.
 * بيانات مصنوعة بالكامل، مفيش رسائل حقيقية.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyDefaultsTest {
    private lateinit var ctx: Context
    private val install = 1_700_000_000_000L

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun oldTransactionsStayHiddenUntilTheUserAsks() {
        assertFalse(Prefs.showOld(ctx))
        assertTrue(Prefs.oldAllowed(ctx))
        assertFalse(Scope.oldRowVisible(install - 1, install, Prefs.showOld(ctx), Prefs.oldAllowed(ctx)))
        assertTrue(Scope.oldRowVisible(install + 1, install, Prefs.showOld(ctx), Prefs.oldAllowed(ctx)))
    }

    @Test fun userCanRevealOldRowsOnceTheyOptIn() {
        Prefs.setShowOld(ctx, true)
        assertTrue(Prefs.showOld(ctx))
        assertTrue(Scope.oldRowVisible(install - 1, install, Prefs.showOld(ctx), Prefs.oldAllowed(ctx)))
    }

    @Test fun adminSwitchCanWithdrawTheRevealEntirely() {
        RemoteFlags.store(ctx, mapOf("old_tx_allowed" to "false"))
        assertFalse(Prefs.oldAllowed(ctx))
        // حتى لو المستخدم فعّل الإظهار، قفل الأدمن بيمنع
        assertFalse(Scope.oldRowVisible(install - 1, install, showOld = true, oldAllowed = Prefs.oldAllowed(ctx)))
        assertTrue(Scope.oldRowVisible(install + 1, install, showOld = true, oldAllowed = Prefs.oldAllowed(ctx)))
    }

    @Test fun partyNamesAreNotExtractedByDefault() {
        val json = """[{"name":"خصم","rx":"تم خصم ([0-9,.]+) جنيه لصالح (\\S+)","type":"OUT","amount":1,"party":2}]"""
        val off = RemoteRules.parseRules(json)
        assertEquals(1, off.size)
        assertEquals(0, off[0].partyGroup)
        val on = RemoteRules.parseRules(json, allowParty = true)
        assertEquals(2, on[0].partyGroup)
    }

    @Test fun partyNamesOnlyApplyWhenTheFlagIsStoredOn() {
        val json = """[{"name":"خصم","rx":"تم خصم ([0-9,.]+) جنيه لصالح (\\S+)","type":"OUT","amount":1,"party":2}]"""
        RemoteRules.load(ctx) // مفيش قواعد مفعّلة، فمفيش حاجة بتتطبق
        assertFalse(RemoteFlags.cached(ctx).partyNames)
        assertTrue(RemoteRules.parseRules(json, RemoteFlags.cached(ctx).partyNames).all { it.partyGroup == 0 })
        RemoteFlags.store(ctx, mapOf("parser_party_names" to "true"))
        assertTrue(RemoteRules.parseRules(json, RemoteFlags.cached(ctx).partyNames).all { it.partyGroup == 2 })
    }

    @Test fun flagDefaultsAreThePrivacySafeOnes() {
        val c = RemoteFlags.parse(emptyMap())
        assertFalse(c.parserRulesEnabled)
        assertEquals(RemoteFlags.MIN_FEED_SEC, c.feedIntervalSec)
        assertTrue(c.oldTxAllowed)
        assertFalse(c.partyNames)

        val other = RemoteFlags.parse(mapOf("old_tx_allowed" to "no", "parser_party_names" to "yes"))
        assertFalse(other.oldTxAllowed)
        assertTrue(other.partyNames)
    }

    @Test fun cachedFlagsKeepBothNewKeys() {
        RemoteFlags.store(ctx, mapOf("old_tx_allowed" to "false", "parser_party_names" to "true"))
        val c = RemoteFlags.cached(ctx)
        assertFalse(c.oldTxAllowed)
        assertTrue(c.partyNames)
        // مفتاح مش مدعوم بيتجاهل
        assertTrue(RemoteFlags.store(ctx, mapOf("share_sms" to "true")).oldTxAllowed)
    }
}

package com.example.expenses

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** All values here are synthetic. Covers the typed flag allowlist and the default-off rules gate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteFlagsTest {
    private lateinit var ctx: Context
    private fun prefs() = ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE)

    private val ruleJson = "[{\"name\":\"s\",\"rx\":\"تم خصم ([0-9,.]+) جنيه لصالح (\\\\S+)\",\"type\":\"OUT\",\"amount\":1,\"party\":2}]"
    private val sample = "تم خصم 250 جنيه لصالح كارفور"

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        prefs().edit().clear().commit()
    }

    // ---- allowlist ----

    @Test fun unknownKeysAreIgnored() {
        val c = RemoteFlags.parse(mapOf("delete_everything" to "1", "paywall_off" to "true", "sms_share" to "on"))
        assertFalse(c.parserRulesEnabled)
        assertEquals(RemoteFlags.MIN_FEED_SEC, c.feedIntervalSec)
        assertEquals(
            listOf("parser_rules_enabled", "feed_interval_sec", "old_tx_allowed", "parser_party_names"),
            RemoteFlags.SUPPORTED_KEYS
        )
        // الافتراضيات: عمليات قديمة مسموح بيها (والإظهار نفسه مقفول)، وأسماء الأطراف مقفولة
        assertTrue(c.oldTxAllowed)
        assertFalse(c.partyNames)
    }

    @Test fun parserRulesFlagDefaultsOffAndAcceptsOnlyExplicitTruthy() {
        assertFalse(RemoteFlags.parse(emptyMap()).parserRulesEnabled)
        assertFalse(RemoteFlags.parse(mapOf("parser_rules_enabled" to "")).parserRulesEnabled)
        assertFalse(RemoteFlags.parse(mapOf("parser_rules_enabled" to "nah")).parserRulesEnabled)
        assertTrue(RemoteFlags.parse(mapOf("parser_rules_enabled" to "true")).parserRulesEnabled)
        assertTrue(RemoteFlags.parse(mapOf("parser_rules_enabled" to " TRUE ")).parserRulesEnabled)
        assertTrue(RemoteFlags.parse(mapOf("parser_rules_enabled" to "1")).parserRulesEnabled)
    }

    @Test fun feedIntervalIsClampedAndNeverFasterThanFifteenSeconds() {
        assertEquals(15, RemoteFlags.parse(mapOf("feed_interval_sec" to "1")).feedIntervalSec)
        assertEquals(15, RemoteFlags.parse(mapOf("feed_interval_sec" to "0")).feedIntervalSec)
        assertEquals(15, RemoteFlags.parse(mapOf("feed_interval_sec" to "-30")).feedIntervalSec)
        assertEquals(15, RemoteFlags.parse(mapOf("feed_interval_sec" to "abc")).feedIntervalSec)
        assertEquals(60, RemoteFlags.parse(mapOf("feed_interval_sec" to "60")).feedIntervalSec)
        assertEquals(300, RemoteFlags.parse(mapOf("feed_interval_sec" to "99999")).feedIntervalSec)
        assertEquals(15, RemoteFlags.parse(emptyMap()).feedIntervalSec)
    }

    // ---- default-off rules gate ----

    @Test fun fetchedRulesAreStagedAndNeverAppliedOnTheirOwn() {
        prefs().edit().putString(RemoteRules.KEY_STAGED, ruleJson).commit()
        RemoteRules.load(ctx)
        assertNull(RemoteRules.apply(sample))
    }

    @Test fun storedRulesStayInactiveUntilLocallyEnabled() {
        prefs().edit().putString("remote_rules", ruleJson).commit()
        RemoteRules.load(ctx)
        assertFalse(RemoteRules.liveEnabled(ctx))
        assertNull(RemoteRules.apply(sample))

        prefs().edit().putBoolean("rules_live", true).commit()
        RemoteRules.load(ctx)
        val p = RemoteRules.apply(sample)
        assertNotNull(p)
        assertEquals(250.0, p!!.amount, 0.001)
        assertEquals("OUT", p.type)

        prefs().edit().putBoolean("rules_live", false).commit()
        RemoteRules.load(ctx)
        assertNull(RemoteRules.apply(sample))
    }

    // ---- feed interval (the admin flag that actually drives the service) ----

    @Test fun feedIntervalComesFromTheSavedFlags() {
        assertEquals(RemoteFlags.MIN_FEED_SEC * 1000L, RemoteFlags.feedMs(ctx))
        RemoteFlags.store(ctx, mapOf("feed_interval_sec" to "60"))
        assertEquals(60, RemoteFlags.cached(ctx).feedIntervalSec)
        assertEquals(60_000L, RemoteFlags.feedMs(ctx))
    }

    @Test fun savedIntervalIsClampedBeforeItIsStored() {
        assertEquals(RemoteFlags.MIN_FEED_SEC, RemoteFlags.store(ctx, mapOf("feed_interval_sec" to "1")).feedIntervalSec)
        assertEquals(15_000L, RemoteFlags.feedMs(ctx))
        assertEquals(RemoteFlags.MAX_FEED_SEC, RemoteFlags.store(ctx, mapOf("feed_interval_sec" to "99999")).feedIntervalSec)
        assertEquals(300_000L, RemoteFlags.feedMs(ctx))
    }

    @Test fun brokenOrUnknownSavedFlagsFallBackToTheDefault() {
        prefs().edit().putString(RemoteFlags.KEY_CACHE, "not json").commit()
        assertEquals(RemoteFlags.MIN_FEED_SEC, RemoteFlags.cached(ctx).feedIntervalSec)
        prefs().edit().putString(RemoteFlags.KEY_CACHE, "{\"feed_interval_sec\":\"abc\",\"something_else\":\"1\"}").commit()
        assertEquals(15_000L, RemoteFlags.feedMs(ctx))
        assertFalse(RemoteFlags.cached(ctx).parserRulesEnabled)
    }

    @Test fun savingTheFlagDoesNotMakeRemoteRulesRun() {
        RemoteFlags.store(ctx, mapOf("parser_rules_enabled" to "true"))
        assertTrue(RemoteFlags.cached(ctx).parserRulesEnabled)
        prefs().edit().putString(RemoteRules.KEY_STAGED, ruleJson).commit()
        RemoteRules.load(ctx)
        assertNull(RemoteRules.apply(sample))
    }

    @Test fun stagedRulesDoNotBecomeActiveEvenWhenGateIsOpen() {
        prefs().edit().putBoolean("rules_live", true).putString(RemoteRules.KEY_STAGED, ruleJson).commit()
        RemoteRules.load(ctx)
        assertNull(RemoteRules.apply(sample))
    }
}

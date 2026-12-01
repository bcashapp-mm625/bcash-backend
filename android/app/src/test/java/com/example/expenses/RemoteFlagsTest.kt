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
        assertEquals(listOf("parser_rules_enabled", "feed_interval_sec"), RemoteFlags.SUPPORTED_KEYS)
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

    @Test fun stagedRulesDoNotBecomeActiveEvenWhenGateIsOpen() {
        prefs().edit().putBoolean("rules_live", true).putString(RemoteRules.KEY_STAGED, ruleJson).commit()
        RemoteRules.load(ctx)
        assertNull(RemoteRules.apply(sample))
    }
}

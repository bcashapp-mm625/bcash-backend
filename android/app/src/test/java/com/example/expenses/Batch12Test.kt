package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch12Test {
    private val json = "[{\"name\":\"t\",\"rx\":\"تم خصم ([0-9,.]+) جنيه لصالح (\\\\S+)\",\"type\":\"OUT\",\"amount\":1,\"party\":2},{\"rx\":\"(\",\"type\":\"IN\",\"amount\":1},{\"rx\":\"x\",\"type\":\"BAD\",\"amount\":1}]"
    @Test fun parse() { assertEquals(1, RemoteRules.parseRules(json).size); assertEquals(0, RemoteRules.parseRules("zzz").size) }
    @Test fun apply() {
        // الافتراضي: أسماء الأطراف مش بتتقرأ، فالمبلغ والنوع بس
        val plain = RemoteRules.applyWith(RemoteRules.parseRules(json), "تم خصم ١,٢٥٠.٥ جنيه لصالح كارفور")
        assertNotNull(plain); assertEquals(1250.5, plain!!.amount, 0.001); assertEquals("OUT", plain.type); assertTrue(plain.party.isNullOrEmpty())
        // ولما الأدمن يسمح بيها صراحة بترجع
        val r = RemoteRules.parseRules(json, allowParty = true)
        val p = RemoteRules.applyWith(r, "تم خصم ١,٢٥٠.٥ جنيه لصالح كارفور")
        assertNotNull(p); assertEquals(1250.5, p!!.amount, 0.001); assertEquals("OUT", p.type); assertEquals("كارفور", p.party)
        assertNull(RemoteRules.applyWith(r, "رسالة تانية"))
        assertNull(RemoteRules.applyWith(emptyList(), "تم خصم 5 جنيه لصالح x"))
    }

    private val ruleOut = RemoteRules.parseRules("[{\"name\":\"w\",\"rx\":\"([0-9,.]+) جنيه\",\"type\":\"IN\",\"amount\":1}]")
    @Test fun broadRuleCannotOverrideExclusions() {
        assertEquals(1, ruleOut.size)
        assertNull(RemoteRules.applyWith(ruleOut, "رمز التحقق 123456 صالح لمدة 5 دقائق لا تشاركه مع احد مبلغ 500 جنيه"))
        assertNull(RemoteRules.applyWith(ruleOut, "عرض خاص اشحن 100 جنيه واحصل على 20 جنيه هدية"))
        assertNull(RemoteRules.applyWith(ruleOut, "اربح 5000 جنيه الان اضغط http://x.co"))
        assertNull(RemoteRules.applyWith(ruleOut, "العملية فشلت تم رفض خصم 200 جنيه"))
        assertNull(RemoteRules.applyWith(ruleOut, "تذكير: موعد الاجتماع 5000 الساعة 3"))
    }
    @Test fun unsafeRulesRejected() {
        assertFalse(RemoteRules.safeRx("(a+)+b"))
        assertFalse(RemoteRules.safeRx("(.*)* جنيه"))
        assertFalse(RemoteRules.safeRx(".*.*.* جنيه"))
        assertFalse(RemoteRules.safeRx("([0-9]+)"))
        assertFalse(RemoteRules.safeRx("x".repeat(250)))
        assertTrue(RemoteRules.safeRx("خصم ([0-9,.]+) جنيه"))
    }
    @Test fun heavyBacktrackingIsCut() {
        val r = RemoteRules.parseRules("[{\"rx\":\"خصم.*.*zzzz\",\"type\":\"OUT\",\"amount\":1}]")
        val msg = "تم خصم 5 جنيه " + "a".repeat(700)
        val t0 = System.currentTimeMillis()
        assertNull(RemoteRules.applyWith(r, msg))
        assertTrue(System.currentTimeMillis() - t0 < 3000)
    }
    @Test fun legitWalletMessageStillWorks() {
        val p = RemoteRules.applyWith(ruleOut, "استلمت تحويل 350.5 جنيه من محمد")
        assertNotNull(p); assertEquals(350.5, p!!.amount, 0.001)
    }
}

/** Regression: the admin Rules tab publishes to /api/v1/admin/parser-rules, so the app must read the same versioned route. */
class ParserRulesPathTest {
    @Test fun rulesPathIsTheVersionedRoute() {
        assertEquals("/api/v1/parser-rules", RemoteRules.RULES_PATH)
    }
    @Test fun rulesPathIsNotTheBareHostRoute() {
        assertTrue(RemoteRules.RULES_PATH.startsWith("/api/v1/"))
        assertNotEquals("/parser-rules", RemoteRules.RULES_PATH)
    }
    /** The path fix must not relax the hardened exclusions or matching limits. */
    @Test fun hardenedLimitsStillApplyToRemoteRules() {
        val r = RemoteRules.parseRules("[{\"rx\":\"([0-9,.]+) جنيه\",\"type\":\"IN\",\"amount\":1}]")
        assertNull(RemoteRules.applyWith(r, "رمز التحقق 123456 صالح 5 دقائق مبلغ 500 جنيه"))
        assertNull(RemoteRules.applyWith(r, "تم رفض خصم 200 جنيه"))
        assertFalse(RemoteRules.safeRx("(a+)+b"))
        assertEquals(20_000, RemoteRules.STEP_LIMIT)
    }
}

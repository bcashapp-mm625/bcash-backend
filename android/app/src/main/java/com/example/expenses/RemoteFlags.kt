package com.example.expenses

/**
 * Typed allowlist for the admin feature-flag table (/api/v1/app/flags).
 *
 * Only the keys named here are ever read. Anything else in the table is ignored, so the
 * server cannot introduce a new remote switch without an app release that understands it.
 * Parsing is pure and side-effect free; nothing in this file applies a remote value on its
 * own. [RemoteRules] still requires a reviewed set to be enabled locally before any rule runs.
 */
object RemoteFlags {
    /** الكود الحالي بيستقبل الإشعارات كل ١٥ ثانية؛ مفيش قيمة أسرع من كده. */
    const val MIN_FEED_SEC = 15
    const val MAX_FEED_SEC = 300

    data class Cfg(
        /** false = قواعد القراءة البعيدة مش هتتطبق حتى لو متحمّلة. */
        val parserRulesEnabled: Boolean = false,
        /** فترة سحب الإشعارات بالثواني. */
        val feedIntervalSec: Int = MIN_FEED_SEC,
        /** الأدمن سامح بإظهار عمليات ما قبل التثبيت. الافتراضي مسموح، والإظهار نفسه مقفول. */
        val oldTxAllowed: Boolean = true,
        /** استخراج أسماء التجار/الأشخاص من القواعد. الافتراضي مقفول (خصوصية). */
        val partyNames: Boolean = false
    )

    val SUPPORTED_KEYS = listOf("parser_rules_enabled", "feed_interval_sec", "old_tx_allowed", "parser_party_names")

    fun parse(map: Map<String, String>): Cfg {
        val on = when (map["parser_rules_enabled"]?.trim()?.lowercase()) {
            "1", "true", "on", "yes" -> true
            else -> false
        }
        val sec = map["feed_interval_sec"]?.trim()?.toIntOrNull()?.coerceIn(MIN_FEED_SEC, MAX_FEED_SEC)
            ?: MIN_FEED_SEC
        // مسموح إلا لو اتقال "لأ" صريح. مفيش قيمة أو قيمة مش مفهومة = الافتراضي.
        val oldOk = when (map["old_tx_allowed"]?.trim()?.lowercase()) {
            "0", "false", "off", "no" -> false
            else -> true
        }
        val party = when (map["parser_party_names"]?.trim()?.lowercase()) {
            "1", "true", "on", "yes" -> true
            else -> false
        }
        return Cfg(on, sec, oldOk, party)
    }

    /** آخر أعلام معروفة على الجهاز (بتتقرأ من غير نت). */
    const val KEY_CACHE = "remote_flags"

    private fun sp(c: android.content.Context) = c.getSharedPreferences("bcash", android.content.Context.MODE_PRIVATE)

    /** القيم المحفوظة. مفيش حاجة محفوظة أو الحاجة بايظة = الافتراضي (مقفول / ١٥ ثانية). */
    fun cached(c: android.content.Context): Cfg {
        val raw = sp(c).getString(KEY_CACHE, null) ?: return Cfg()
        val m = runCatching {
            val o = org.json.JSONObject(raw)
            o.keys().asSequence().associateWith { o.optString(it) }
        }.getOrDefault(emptyMap())
        return parse(m)
    }

    /** بيقص القيم ويحفظها، وبيرجع المفروض مش الخام. */
    fun store(c: android.content.Context, flags: Map<String, String>): Cfg {
        val cfg = parse(flags)
        val o = org.json.JSONObject()
            .put("parser_rules_enabled", if (cfg.parserRulesEnabled) "true" else "false")
            .put("feed_interval_sec", cfg.feedIntervalSec.toString())
            .put("old_tx_allowed", if (cfg.oldTxAllowed) "true" else "false")
            .put("parser_party_names", if (cfg.partyNames) "true" else "false")
        sp(c).edit().putString(KEY_CACHE, o.toString()).apply()
        return cfg
    }

    /** فترة سحب الإشعارات بالميلي ثانية. مفيش قيمة أسرع من ١٥ ثانية ولا أبطأ من ٣٠٠. */
    fun feedMs(c: android.content.Context): Long =
        cached(c).feedIntervalSec.coerceIn(MIN_FEED_SEC, MAX_FEED_SEC) * 1000L
}

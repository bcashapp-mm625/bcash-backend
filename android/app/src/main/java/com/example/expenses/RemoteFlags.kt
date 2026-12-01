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
        val feedIntervalSec: Int = MIN_FEED_SEC
    )

    val SUPPORTED_KEYS = listOf("parser_rules_enabled", "feed_interval_sec")

    fun parse(map: Map<String, String>): Cfg {
        val on = when (map["parser_rules_enabled"]?.trim()?.lowercase()) {
            "1", "true", "on", "yes" -> true
            else -> false
        }
        val sec = map["feed_interval_sec"]?.trim()?.toIntOrNull()?.coerceIn(MIN_FEED_SEC, MAX_FEED_SEC)
            ?: MIN_FEED_SEC
        return Cfg(on, sec)
    }
}

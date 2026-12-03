package com.example.expenses.admin

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the two real admin screens (not mockups) with synthetic data so their layout and colors
 * can be compared against the approved mockups. No network, no real rule set, no user data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AdminScreensRenderTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<ComponentActivity>()
    private val out = File("build/render-out").also { it.mkdirs() }

    private val rules = listOf(
        ReviewRule("خصم محفظة", "تم خصم ([0-9,.]+) جنيه لصالح (\\S+)", "OUT", 1, 2, 42, 0),
        ReviewRule("إيداع", "تم إيداع ([0-9,.]+) جنيه", "IN", 1, 0, 17, 1),
        ReviewRule("رسوم تحويل", "رسوم تحويل ([0-9,.]+) جنيه", "OUT", 1, 0, 9, 0)
    )

    private fun relayout(height: Int) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 1080, height)
        rule.waitForIdle()
    }

    private fun shot(name: String, height: Int) {
        relayout(height)
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(height: Int, content: @Composable () -> Unit) {
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF3DDC97), surface = Color(0xFF0E1726), background = Color(0xFF0E1726), onSurface = Color.White, surfaceVariant = Color(0xFF1A2740), onSurfaceVariant = Color(0xFFB7C3D9))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1726)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                        Column(Modifier.width(390.dp)) { content() }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun renderRulesReview() {
        show(2600) {
            RulesReviewContent(
                s = ReviewState(rules = rules, hash = "abc", totalSamples = 120, active = null, hasPrevious = false, loading = false),
                reviewed = true, busy = false, note = "",
                onReviewed = {}, onActivate = {}, onReject = {}, onRollback = {}
            )
        }
        shot("s1-rules-review", 2600)
    }

    @Test fun renderRulesReviewActiveWithRollback() {
        show(2860) {
            RulesReviewContent(
                s = ReviewState(rules = rules, hash = "abc", totalSamples = 120, active = ActiveSet(3, "2026-12-01T10:00:00Z", "admin@bcash.app", 3), hasPrevious = true, loading = false),
                reviewed = false, busy = false, note = "",
                onReviewed = {}, onActivate = {}, onReject = {}, onRollback = {}
            )
        }
        shot("s1b-rules-review-active", 2860)
    }

    @Test fun renderTypedFlags() {
        // الافتراضيات: قواعد القراءة مقفولة، كل ١٥ ثانية، القديمة مسموح بيها، أسماء الأطراف مقفولة
        show(2860) {
            TypedFlagsContent(f = TypedFlags(false, 15, 15, 300, oldTxAllowed = true, partyNames = false), busy = false, msg = "", onChange = {}, onSave = {})
        }
        shot("s2-typed-flags", 2860)
    }

    @Test fun renderTypedFlagsBothNewSwitchesFlipped() {
        // الحالة التانية: الأدمن قافل إظهار القديمة وسامح بأسماء الأطراف
        show(2860) {
            TypedFlagsContent(f = TypedFlags(true, 60, 15, 300, oldTxAllowed = false, partyNames = true), busy = false, msg = "اتحفظ", onChange = {}, onSave = {})
        }
        shot("s2b-typed-flags-flipped", 2860)
    }

    @Test fun renderUserNotes() {
        show(1100) { UserNotesCard("VIP, beta", "يفضل الدعم بالتليفون. اشتراكه متجدد يدوي.", "اتحفظ") { _, _ -> } }
        shot("admin-notes", 1100)
    }

    @Test fun tagParsingCleansAndDedupes() {
        org.junit.Assert.assertEquals(listOf("VIP", "beta", "x"), parseTags(" #VIP, beta،VIP\n x ,,"))
        org.junit.Assert.assertEquals(12, parseTags((1..20).joinToString(",") { "t$it" }).size)
        org.junit.Assert.assertEquals(emptyList<String>(), parseTags(" , ،\n"))
    }

    @Test fun renderUserNotesPhoneWindow() {
        val d = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h900dp-xxhdpi")
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF3DDC97), surface = Color(0xFF0E1726), background = Color(0xFF0E1726), onSurface = Color.White)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1726)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(Modifier.padding(16.dp)) { UserNotesCard("VIP, beta", "يفضل الدعم بالتليفون. اشتراكه متجدد يدوي.", "اتحفظ") { _, _ -> } }
                    }
                }
            }
        }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "admin-notes-window.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(out, "measure-admin.txt").writeText("w=${v.width} h=${v.height} density=${rule.activity.resources.displayMetrics.density}\n")
    }

    @Test fun tagFilterLogic() {
        val m = mapOf("1" to listOf("VIP", "beta"), "2" to listOf("vip"), "3" to listOf("beta"))
        org.junit.Assert.assertTrue(matchesUser("a@x.com", m["1"]!!, "", "vip"))
        org.junit.Assert.assertTrue(matchesUser("b@x.com", m["2"]!!, "", "VIP"))
        org.junit.Assert.assertFalse(matchesUser("c@x.com", m["3"]!!, "", "vip"))
        org.junit.Assert.assertTrue("search by #tag", matchesUser("c@x.com", m["3"]!!, "#bet", ""))
        org.junit.Assert.assertTrue("email search still works", matchesUser("zed@x.com", emptyList(), "ZED", ""))
        org.junit.Assert.assertFalse(matchesUser("zed@x.com", emptyList(), "zed", "vip"))
        org.junit.Assert.assertEquals(listOf("VIP", "beta"), allTags(m).let { l -> listOf(l.first { it.equals("vip", true) }, l.first { it == "beta" }) })
        org.junit.Assert.assertEquals(2, allTags(m).size)
        org.junit.Assert.assertEquals("\u2066#VIP\u2069", tagLabel("VIP"))
    }

    @Test fun renderTagFilterRow() {
        org.robolectric.RuntimeEnvironment.setQualifiers("w390dp-h900dp-xxhdpi")
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF3DDC97), surface = Color(0xFF0E1726), background = Color(0xFF0E1726), onSurface = Color.White)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0E1726)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(Modifier.padding(16.dp)) { TagFilterRow(listOf("VIP", "beta", "support"), "beta") {} }
                    }
                }
            }
        }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "admin-tagrow.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

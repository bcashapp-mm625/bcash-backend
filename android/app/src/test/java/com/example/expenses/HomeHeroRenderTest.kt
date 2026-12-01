package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * يرندر الرقم الكبير في الرئيسية فوق كروت الأرصدة بنفس الكود اللي بيشتغل في التطبيق،
 * ويتأكد إن الرقم = مجموع اللي ظاهر تحت. بيانات مصنوعة بالكامل، والرندر على JVM مش موبايل.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeHeroRenderTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var ctx: Context
    private val out = File("build/render-out").also { it.mkdirs() }
    private val anchor = 1_700_000_000_000L
    private val bm = "بنك مصر"
    private val vf = "فودافون كاش"

    private fun fmt(v: Double) = Th.digits("%,.2f".format(Locale.US, v))

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        AppLock.hide.value = false
        Th.arabicDigits.value = false
        ctx.getSharedPreferences("layout", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().clear().commit()
        DupReview.tick.value = 0
        ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit()
            .putString("wnums", "{\"$bm\":[\"01098615461\"],\"$vf\":[\"01098615461\"]}")
            .putString("balances", "{\"$bm\":{\"a\":140000.0,\"t\":$anchor},\"$vf\":{\"a\":1305.14,\"t\":$anchor}}")
            .commit()
        val dao = AppDb.get(ctx).dao()
        runBlocking {
            dao.deleteAll()
            dao.insert(Tx(amount = 50_000.0, type = "OUT", party = "", sender = "BANQUE MISR", body = "تم تحويل مبلغ", date = anchor + 5_000))
            dao.insert(Tx(amount = 1_297.5, type = "IN", party = "", sender = "VF-Cash", body = "تم استلام مبلغ", date = anchor + 6_000))
        }
    }

    private fun relayout() {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(1400, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 1400)
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        relayout()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(1080, 1400, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).padding(horizontal = 20.dp).background(Brush.linearGradient(listOf(Color(0xFF0B7A5A), Color(0xFF12B886), Color(0xFF38D9A9))))) {
                    HomeHero(0.0, 0.0) {}
                    BalanceCard(local = true)
                }
            }
        }
        rule.waitForIdle()
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /** الأرقام بتتحسب في LaunchedEffect، فبنستنى النص يظهر بدل ما نفترض إنه جاهز. */
    private fun awaitText(text: String, n: Int = 1) {
        val end = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < end) {
            rule.waitForIdle()
            if (count(text) >= n) return
            Thread.sleep(50)
        }
    }

    @Test fun headerEqualsTheSumOfTheWalletCards() {
        show()
        awaitText(fmt(92_602.64) + " ج.م", 2)
        // 140,000 - 50,000 + 1,305.14 + 1,297.5 = 92,602.64 (الرقم القديم كان 141,305.14 = مجموع الرصيد الرسمي بس)
        assertEquals("الرقم الكبير + سطر الإجمالي جوه الكارت", 2, count(fmt(92_602.64) + " ج.م"))
        assertEquals("الرقم القديم مالوش وجود", 0, count(fmt(141_305.14) + " ج.م"))
        assertEquals("كارت بنك مصر", 1, count(fmt(90_000.0) + " ج.م"))
        assertEquals("كارت فودافون كاش", 1, count(fmt(2_602.64) + " ج.م"))
        shot("01-home-total-matches")
    }

    @Test fun excludedMovementLeavesTheHeaderAndCardsInAgreement() {
        val dao = AppDb.get(ctx).dao()
        val rows = runBlocking { dao.snapshot() }
        val big = rows.first { it.amount == 50_000.0 }
        DupReview.exclude(ctx, big)
        show()
        awaitText(fmt(142_602.64) + " ج.م", 2)
        val endGone = System.currentTimeMillis() + 20_000
        while (count(fmt(90_000.0) + " ج.م") > 0 && System.currentTimeMillis() < endGone) { rule.waitForIdle(); Thread.sleep(50) }
        File(out, "hero-debug.txt").writeText(rule.onAllNodesWithText(" ج.م", substring = true).fetchSemanticsNodes().joinToString("\n") { n -> n.config.toString() })
        // بعد استبعاد حركة الـ 50,000: 140,000 + 2,602.64 = 142,602.64
        assertEquals("142,602.64 count", 2, count(fmt(142_602.64) + " ج.م"))
        assertEquals("90,000 count", 0, count(fmt(90_000.0) + " ج.م"))
        shot("02-home-total-excluded")
    }
}

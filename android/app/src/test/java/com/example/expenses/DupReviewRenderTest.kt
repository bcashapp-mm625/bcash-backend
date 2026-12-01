package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** All data here is synthetic. Real Compose output rendered by Robolectric (JVM), not a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DupReviewRenderTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var ctx: Context
    private val out = File("build/render-out").also { it.mkdirs() }

    private fun tx(date: Long, body: String) = Tx(amount = 250.0, type = "OUT", party = "", sender = "SYNTH", body = body, date = date)

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().clear().commit()
        val dao = AppDb.get(ctx).dao()
        runBlocking { dao.deleteAll(); dao.insert(tx(1_700_000_000_000L, "SYNTHETIC debit 250 EGP ref 1")); dao.insert(tx(1_700_000_360_000L, "SYNTHETIC debit 250 EGP ref 1")) }
        DupReview.tick.value = 0; DupReview.notice.value = null
    }

    private fun relayout() {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(1800, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 1800)
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        relayout()
        val v = rule.activity.window.decorView
        val w = 1080; val h = 1800
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(fontScale: Float = 1f) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, fontScale)) {
            Column(Modifier.width(390.dp)) { DupReviewCardContent(runBlocking { AppDb.get(ctx).dao().snapshot() }); TxWhy(tx(1_700_000_000_000L, "SYNTHETIC debit 250 EGP ref 1")) }
        }
    }

    @Test fun renderAndFlow() {
        show(); rule.waitForIdle()
        rule.onNodeWithText("نفس العملية، استبعد الزيادة").assertExists()
        shot("01-pending-pair")
        rule.onNodeWithText("نفس العملية، استبعد الزيادة").performClick(); rule.waitForIdle()
        val dao = AppDb.get(ctx).dao()
        val raw = runBlocking { dao.snapshot() }
        assertEquals(2, raw.size)                                   // nothing deleted
        assertEquals(1, DupReview.visible(ctx, raw).size)           // totals exclude one
        rule.onNodeWithText("تراجع").assertExists()
        shot("02-after-exclude")
        // "reload": state comes back from SharedPreferences, new read
        assertEquals(1, DupReview.excluded(ctx).size)
        // server echo of the excluded row, synthetic API fixture through the real model
        val excludedRow = raw.first { DupReview.keyOf(it) in DupReview.excluded(ctx) }
        val echo = Api.RTx(seq = 7, phone = "", amount = 250.0, type = "OUT", party = "", sender = "SYNTH", ts = excludedRow.date, cid = Api.cid(excludedRow))
        assertEquals(1, SourceMerge.merge(DupReview.visible(ctx, raw), listOf(echo), raw).size)
        rule.onNodeWithText("تراجع").performClick(); rule.waitForIdle()
        assertTrue(DupReview.excluded(ctx).isEmpty())
        assertEquals(2, SourceMerge.merge(DupReview.visible(ctx, raw), listOf(echo), raw).size)
        shot("03-after-undo")
    }

    @Test fun renderLargeFont() { show(1.6f); rule.waitForIdle(); shot("04-font-1.6") }

    @Test fun corruptStateIsVisible() {
        // بعد الترقية، الاستبعاد بيتخزن بمفتاح محتوى. أي جزء مش بالشكل ده بيتجاهل ويتعرض كتنبيه.
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().putInt("v", 2).putStringSet("x", setOf("garbage")).commit()
        show(); rule.waitForIdle()
        rule.onNodeWithText("فيه 1 قرار", substring = true).assertExists()
        shot("05-corrupt-notice")
    }

    @Test fun failedWriteIsNotSuccessAndVisible() {
        DupReview.commitOverride = { false }
        try {
            show(); relayout()
            rule.onNodeWithText("نفس العملية، استبعد الزيادة").performClick(); rule.waitForIdle()
            assertTrue(DupReview.excluded(ctx).isEmpty())
            assertEquals(2, DupReview.visible(ctx, runBlocking { AppDb.get(ctx).dao().snapshot() }).size)
            val tree = rule.onRoot().printToString()
            assertTrue("notice=" + DupReview.notice.value + " tree=" + tree, tree.contains("مقدرناش نحفظ قرارك"))
            shot("07-write-failed")
        } finally { DupReview.commitOverride = null }
    }

    @Test fun productionJsonDecodingKeepsCidAndSuppressesEcho() {
        val raw = runBlocking { AppDb.get(ctx).dao().snapshot() }
        val ex = raw[1]
        val json = org.json.JSONObject().put("items", org.json.JSONArray().put(org.json.JSONObject()
            .put("seq", 11).put("phone", "").put("amount", 250.0).put("kind", "OUT").put("party", "").put("sender", "SYNTH")
            .put("ts", "2023-11-14T22:19:20Z").put("cid", Api.cid(ex))))
        val items = Api.parseTxItems(json)
        assertEquals(1, items.size); assertEquals(Api.cid(ex), items[0].cid); assertEquals("OUT", items[0].type)
        DupReview.exclude(ctx, ex)
        assertEquals(1, SourceMerge.merge(DupReview.visible(ctx, raw), items, raw).size)
    }

    @Test fun whyForRecognizedWalletMessage() {
        val body = "تم تحويل ١٠٠ جنيه إلى أحمد. رصيدك ٣٠٠ جنيه"
        rule.setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) { Column(Modifier.width(390.dp)) { TxWhy(Tx(amount = 100.0, type = "OUT", party = "أحمد", sender = "SYNTH-WALLET", body = body, date = 1_700_000_000_000L)) } } }
        rule.waitForIdle()
        assertTrue(Diag.explain("SYNTH-WALLET", body).any { it.contains("صرف") })
        shot("06-why-wallet")
    }
}

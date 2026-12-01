package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** رندر كارت "ليه اتحسبت كده؟" وشاشة الشفافية بالكود الحقيقي وبيانات مصنوعة. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReconcileCardRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var ctx: Context
    private val out = File("build/render-out").also { it.mkdirs() }

    private val unusedA = 0
    private val unusedB = 0

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        AppLock.hide.value = false
        Th.arabicDigits.value = false
        ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit()
            .putString("wnums", "{\"فودافون كاش\":[\"01098615461\"],\"بنك مصر\":[\"01098615461\"]}").remove("gap_dismissed").remove("review").commit()
        ImportRun.state.value = ImportState.Idle
        ImportRun.gapWalletsBefore = emptySet()
    }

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

    @Test fun renderGapCardWithHintAndDismiss() {
        val now = System.currentTimeMillis() - 3_600_000L
        fun t(id: Long, type: String, amt: Double, bal: String, off: Long, sender: String, extra: String = "") =
            Tx(id = id, amount = amt, type = type, party = "p", sender = sender, body = "synthetic $extra balance $bal", date = now + off)
        val list = listOf(
            t(1, "IN", 1000.0, "1000", 0, "vodafone"), t(2, "OUT", 100.0, "600", 10_000, "vodafone"),
            t(3, "IN", 5000.0, "5000", 0, "BANQUE MISR", "card **** 1111"), t(4, "IN", 200.0, "5500", 20_000, "BANQUE MISR", "card **** 1111"))
        ReviewStore.add(ctx, "vodafone", "synthetic unclear message", now + 5_000)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).background(Color.White).padding(8.dp)) { ReconcileCard(list) }
            }
        }
        rule.waitForIdle()
        shot("05-gap-card", 1100)
    }
}

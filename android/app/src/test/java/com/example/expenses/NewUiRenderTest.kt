package com.example.expenses

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NewUiRenderTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = File("build/render-out").also { it.mkdirs() }

    private fun shot(name: String, h: Int, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).background(Color.White).padding(16.dp)) { content() }
            }
        }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, h); rule.waitForIdle()
        val bmp = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun splitBill() = shot("ui-split", 1500) {
        androidx.compose.foundation.layout.Box(Modifier.width(320.dp).height(560.dp)) { SplitBillBody("450", "3", "10", "أحمد، منى") { _, _ -> } }
    }

    @Test fun receiptEmptyAndWithPhoto() {
        val b = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFFEFE6D2.toInt()); android.graphics.Canvas(it).drawRect(100f, 100f, 800f, 160f, android.graphics.Paint().apply { color = 0xFF555555.toInt() }) }
        shot("ui-receipt", 1500) {
            ReceiptSection(null, {}, {})
            androidx.compose.foundation.layout.Spacer(Modifier.padding(20.dp))
            ReceiptSection(b, {}, {})
            androidx.compose.foundation.layout.Spacer(Modifier.padding(20.dp))
            TabItem("🏠", "الرئيسية", true) {}
        }
    }
}

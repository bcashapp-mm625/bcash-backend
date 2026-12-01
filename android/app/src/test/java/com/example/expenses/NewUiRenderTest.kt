package com.example.expenses

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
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

    /** تشخيص: بنقيس عرض حقول الكتابة بالأرقام بدل ما نخمّن من الصورة. */
    @Test fun measureTextFields() {
        val sb = StringBuilder()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).background(Color.White)) {
                    androidx.compose.foundation.layout.Box(Modifier.width(300.dp).height(20.dp).background(Color.Red).testTag("box300"))
                    androidx.compose.material3.OutlinedTextField("a", {}, label = { androidx.compose.material3.Text("x") }, singleLine = true, modifier = Modifier.width(300.dp).testTag("tf_width300"))
                    androidx.compose.material3.OutlinedTextField("a", {}, label = { androidx.compose.material3.Text("x") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tf_fill"))
                    androidx.compose.material3.OutlinedTextField("a", {}, singleLine = true, modifier = Modifier.testTag("tf_plain"))
                    androidx.compose.material3.Text("نص عادي طويل شوية عشان نشوف هل بيتقص", modifier = Modifier.testTag("text"))
                }
            }
        }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        sb.append("decor measured=${v.measuredWidth}x${v.measuredHeight} width=${v.width} density=${rule.activity.resources.displayMetrics.density}\n")
        for (t in listOf("box300", "tf_width300", "tf_fill", "tf_plain", "text")) {
            val n = rule.onNodeWithTag(t).fetchSemanticsNode()
            sb.append("$t bounds=${n.boundsInRoot} size=${n.size}\n")
        }
        File(out, "measure.txt").writeText(sb.toString())
    }
}

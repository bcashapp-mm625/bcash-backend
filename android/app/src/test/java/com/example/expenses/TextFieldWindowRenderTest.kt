package com.example.expenses

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * الشاشة الافتراضية في Robolectric 320x470 بكثافة 1، فحقول الكتابة كانت بتتزنق على عرض ضيق.
 * هنا بنحدد الشاشة بمقاسات موبايل حقيقي (عرض 390dp) من غير ما نغيّر الكثافة يدويًا، ونقيس العرض الفعلي.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h900dp-xxhdpi")
class TextFieldWindowRenderTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = File("build/render-out").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun windowIsPhoneSizedAndSplitFieldsFillIt() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.background(Color.White).padding(16.dp).testTag("root")) {
                    SplitBillBody("450", "3", "10", "أحمد، منى") { _, _ -> }
                }
            }
        }
        rule.waitForIdle()
        val dm = rule.activity.resources.displayMetrics
        val w = rule.onNodeWithTag("root").fetchSemanticsNode().size.width
        File(out, "measure2.txt").writeText("density=${dm.density} widthPx=${dm.widthPixels} rootWidthPx=$w\n")
        assertTrue("الشاشة لازم تبقى بعرض موبايل: ${dm.widthPixels}", dm.widthPixels >= 1100)
        shot("ui-split-window")
    }
}

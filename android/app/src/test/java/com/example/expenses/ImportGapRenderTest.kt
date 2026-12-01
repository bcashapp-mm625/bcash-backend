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
class ImportGapRenderTest {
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
            .putString("wnums", "{\"فودافون كاش\":[\"01098615461\"]}").commit()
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

    @Test fun renderClosedCard() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).background(Color.White).padding(8.dp)) {
                    ImportClosedCard(ImportState.Done(3, 2000), listOf("فودافون كاش")) {}
                    ImportClosedCard(ImportState.Done(0, 2000), emptyList()) {}
                }
            }
        }
        rule.waitForIdle()
        shot("04-import-closed", 700)
    }

    @Test fun renderStates() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                Column(Modifier.width(390.dp).background(Color.White).padding(16.dp)) {
                    listOf<ImportState>(ImportState.Idle, ImportState.Running(0, 0), ImportState.Running(850, 2000), ImportState.Done(7, 2000, mapOf("ad" to 1180, "balance" to 40, "dupOrReview" to 773)), ImportState.Done(0, 2000), ImportState.Failed("إذن الرسائل مش مفعل")).forEach {
                        Text(it.toString().take(40), fontSize = 10.sp, color = Color(0xFF667085))
                        ImportGapAction(it) {}
                    }
                }
            }
        }
        rule.waitForIdle()
        shot("03-import-states", 1700)
    }
}

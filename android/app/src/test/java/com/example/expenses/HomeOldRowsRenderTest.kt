package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * الرئيسية لما يكون فيه حركات أقدم من تثبيت التطبيق: سطر بيقول إنها مخفية وزرار يعرضها.
 * بيانات مصنوعة بالكامل، والرندر على JVM مش موبايل.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeOldRowsRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var ctx: Context
    private val out = File("build/render-out").also { it.mkdirs() }
    private val anchor = 1_700_000_000_000L
    private val oldTs = anchor - 86_400_000L * 40 // قبل التثبيت بـ ٤٠ يوم
    private val bm = "بنك مصر"
    private val revealed = mutableStateOf(false)
    private val hint = "فيه 1 حركة أقدم من تثبيت التطبيق، مخفية"
    private val shotHeight = 4200

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        AppLock.hide.value = false
        Th.arabicDigits.value = false
        ctx.getSharedPreferences("layout", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("bcash_dupreview", Context.MODE_PRIVATE).edit().clear().commit()
        DupReview.tick.value = 0
        ctx.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit()
            .putString("wnums", "{\"$bm\":[\"01098615461\"]}")
            .putString("balances", "{\"$bm\":{\"a\":140000.0,\"t\":$anchor}}")
            .commit()
        val dao = AppDb.get(ctx).dao()
        runBlocking {
            dao.deleteAll()
            dao.insert(Tx(amount = 700.0, type = "OUT", party = "", sender = "BANQUE MISR", body = "تم خصم مبلغ", date = oldTs))
            dao.insert(Tx(amount = 1_297.5, type = "IN", party = "", sender = "BANQUE MISR", body = "تم استلام مبلغ", date = anchor + 6_000))
        }
        revealed.value = false
    }

    private fun rows(): List<Tx> = runBlocking { AppDb.get(ctx).dao().snapshot() }

    private fun show(height: Int) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
                val all = rows()
                val shown = if (revealed.value) all else all.filter { it.date >= anchor }
                Column(Modifier.width(390.dp)) {
                    HomeTab(
                        list = shown,
                        income = shown.filter { it.type == "IN" }.sumOf { it.amount },
                        expense = shown.filter { it.type == "OUT" }.sumOf { it.amount },
                        devs = emptyList(), filter = "", setFilter = {},
                        onOpen = {}, onAll = {}, onType = {}, onLogout = {}, local = false, upd = null, info = "", onUpdate = {},
                        hiddenOld = if (revealed.value) 0 else 1, onRevealOld = { revealed.value = true }
                    )
                }
            }
        }
        rule.waitForIdle()
        relayout(height)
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

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun awaitText(text: String) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            rule.waitForIdle()
            if (count(text) > 0) return
            Thread.sleep(50)
        }
    }

    @Test fun hintShowsThenRevealsTheOldRows() {
        show(shotHeight)
        awaitText(hint)
        assertEquals("السطر ظاهر والحركة القديمة مش ظاهرة", 1, count(hint))
        assertEquals(0, count("-700.00"))
        shot("01-home-old-rows-hint", shotHeight)

        rule.onNodeWithText("اعرضها").performClick()
        rule.waitForIdle()
        assertTrue("بعد الضغط الحركة القديمة بانت", count("-700.00") > 0)
        assertEquals("والسطر اختفى", 0, count(hint))
        shot("02-home-old-rows-revealed", shotHeight)
    }
}

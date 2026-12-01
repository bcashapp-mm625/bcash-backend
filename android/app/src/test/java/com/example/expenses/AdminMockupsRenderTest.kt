package com.example.expenses

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Mockups only. Synthetic rule names and counts; nothing here is wired into the admin app and
 * no real SMS sample, user or rule set is used. Rendered by Robolectric on the JVM, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AdminMockupsRenderTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<ComponentActivity>()
    private val out = File("build/render-out").also { it.mkdirs() }

    private data class MockRule(
        val name: String, val rx: String, val type: String,
        val amount: Int, val party: Int, val samples: Int, val conflicts: Int
    )

    private val staged = listOf(
        MockRule("خصم محفظة", "تم خصم ([0-9,.]+) جنيه لصالح (\\S+)", "OUT", 1, 2, 42, 0),
        MockRule("إيداع", "تم إيداع ([0-9,.]+) جنيه", "IN", 1, 0, 17, 1),
        MockRule("رسوم تحويل", "رسوم تحويل ([0-9,.]+) جنيه", "OUT", 1, 0, 9, 0)
    )

    private val card = Color(0xFFFFFFFF)
    private val ink = Color(0xFF10231B)
    private val muted = Color(0xFF5C6F66)
    private val mint = Color(0xFF0B9E6F)
    private val warn = Color(0xFFB42318)
    private val bg = Color(0xFFF2F7F4)

    @Composable
    private fun RulesActivationMockup() {
        Column(Modifier.fillMaxWidth().background(bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("قواعد القراءة: مراجعة وتفعيل", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = ink)
            Text(
                "دي القواعد اللي وصلت من السيرفر. مش شغالة على أي تليفون، ومفيش قاعدة بتتطبق غير بعد مراجعتك وتفعيلك.",
                fontSize = 12.sp, color = muted
            )
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF4E5)).padding(10.dp)) {
                Text("النسخة المفعّلة حاليًا: مفيش", fontSize = 12.sp, color = Color(0xFF8A5A00), fontWeight = FontWeight.SemiBold)
            }
            staged.forEach { r ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ink)
                        Text(if (r.type == "IN") "دخل" else "صرف", fontSize = 11.sp, color = mint, fontWeight = FontWeight.SemiBold)
                    }
                    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("\u2066" + r.rx + "\u2069", fontSize = 11.sp, color = muted, textAlign = androidx.compose.ui.text.style.TextAlign.Left)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("مبلغ: مجموعة ${r.amount}", fontSize = 11.sp, color = muted)
                        Text(if (r.party > 0) "الطرف: مجموعة ${r.party}" else "الطرف: —", fontSize = 11.sp, color = muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("بيطابق ${r.samples} رسالة مصنفة", fontSize = 11.sp, color = mint)
                        if (r.conflicts > 0) Text("يتعارض مع ${r.conflicts}", fontSize = 11.sp, color = warn)
                        Text("فحص الأمان: سليم", fontSize = 11.sp, color = mint)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = true, onCheckedChange = null)
                Text("راجعت كل قاعدة ووافقت على مطابقتها", fontSize = 12.sp, color = ink)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = mint)) { Text("تفعيل النسخة المراجَعة") }
                OutlinedButton(onClick = {}) { Text("رفض المجموعة") }
            }
            Text("التفعيل بيتسجل باسمك ووقت التفعيل في سجل العمليات، وتقدر ترجع للنسخة السابقة بضغطة.", fontSize = 11.sp, color = muted)
        }
    }

    @Composable
    private fun FlagsMockup() {
        Column(Modifier.fillMaxWidth().background(bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("الأعلام المدعومة", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = ink)
            Text("التطبيق بيفهم مفتاحين بس. أي مفتاح تاني في الجدول بيتجاهله التطبيق.", fontSize = 12.sp, color = muted)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("parser_rules_enabled", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ink)
                Text("نوع: تشغيل/إيقاف · الافتراضي: مقفول · الحالي: مقفول", fontSize = 11.sp, color = muted)
                Text("بيسمح بتطبيق قواعد القراءة المراجَعة. مقفول معناها مفيش قاعدة بعيدة بتشتغل.", fontSize = 11.sp, color = muted)
                Switch(checked = false, onCheckedChange = null)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("feed_interval_sec", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ink)
                Text("نوع: رقم · المدى: 15 إلى 300 ثانية · الافتراضي: 15 · الحالي: 15", fontSize = 11.sp, color = muted)
                Text("كل ما الرقم كبر، الإشعارات بتوصل أبطأ والبطارية بتوفر أكتر. مفيش قيمة أسرع من 15.", fontSize = 11.sp, color = muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {}) { Text("−") }
                    Text("15", Modifier.padding(horizontal = 14.dp), fontWeight = FontWeight.Bold, color = ink)
                    OutlinedButton(onClick = {}) { Text("+") }
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFE8F3EE)).padding(12.dp)) {
                Text(
                    "مفيش مفتاح بيقدر يفعّل مشاركة رسائل، أو يغيّر الوصول للحساب، أو يمسح بيانات، أو يبعت إشعارات لناس معينة.",
                    fontSize = 11.sp, color = ink
                )
            }
            Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = mint)) { Text("حفظ") }
        }
    }

    private fun relayout(height: Int = 1800) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 1080, height)
        rule.waitForIdle()
    }

    private fun shot(name: String, height: Int = 1800) {
        relayout(height)
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).also { it.drawColor(android.graphics.Color.WHITE); v.draw(it) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2.75f, 1f)) {
            MaterialTheme { Column(Modifier.width(390.dp)) { content() } }
        }
    }

    @Test fun renderRulesActivationMockup() {
        show { RulesActivationMockup() }
        rule.waitForIdle()
        shot("m1-rules-activation", 2400)
    }

    @Test fun renderFlagsMockup() {
        show { FlagsMockup() }
        rule.waitForIdle()
        shot("m2-typed-flags")
    }
}

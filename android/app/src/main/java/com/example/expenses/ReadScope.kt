package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة الشفافية: إيه اللي التطبيق بيقراه فعلًا. القايمة بتتولد من نفس تعريفات المحافظ والبنوك
 * في الكود، مش مكتوبة بالإيد، وفي تست بيفشل لو محفظة أو بنك اتضاف في الكود ومالوش سطر هنا.
 */
object ReadScope {
    data class Source(val label: String, val kind: String)

    fun sources(wallets: List<WalletInfo>, banks: List<Bank>): List<Source> =
        wallets.map { Source(it.name, "محفظة") } + banks.map { Source(it.name, "بنك") }

    val sources: List<Source> = sources(Wallets.all, Banks.all)

    /** اللي بيتجاهله التطبيق قبل ما يتسجل كعملية (نفس ترتيب Classifier). */
    val ignored = listOf(
        "رموز التحقق (OTP) وكلمات المرور المؤقتة",
        "الإعلانات والعروض والكاش باك والمسابقات",
        "العمليات الفاشلة أو الملغية أو المرتجعة",
        "طلبات تحويل الأموال (مش عملية تمت)",
        "الرسايل اللي فيها روابط دعائية"
    )

    /** اللي بيتسجل مع كل عملية. */
    val recorded = listOf(
        "المبلغ والنوع (دخل/صرف) والتاريخ",
        "اسم المرسل ونص الرسالة",
        "المحفظة اللي اتحددت والرقم لو موجود في الرسالة"
    )

    /** اللي بيتبعت لحسابك على السيرفر (نفس الحقول في Api.pushTransactions). */
    val uploaded = listOf(
        "المبلغ والنوع والتاريخ",
        "اسم المرسل ونص الرسالة والطرف لو اتقرا",
        "رقم المحفظة اللي استلمت الرسالة"
    )

    /** اللي بيفضل على الموبايل بس. */
    val localOnly = listOf(
        "الاستبعادات (محتوى العملية المستبعدة)",
        "الملاحظات والوسوم والتصنيفات اللي تعدلها",
        "الميزانيات والأهداف والاختيارات الشخصية"
    )
}

@Composable
fun ReadScopeScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("رجوع", fontSize = 13.sp) }
            Spacer(Modifier.weight(1f))
        }
        Text("إيه اللي بيتقري من رسايلك", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), fontSize = 18.sp)
        Text("قايمة المصادر متولّدة من كود التطبيق نفسه، مش مكتوبة بالإيد، والباقي بيوصف اللي الكود بيعمله فعلًا.", fontSize = 11.sp, color = Color(0xFF6B7A76))
        Spacer(Modifier.height(10.dp))

        SectionCard("المصادر اللي بتتقرا (${ReadScope.sources.size})") {
            ReadScope.sources.forEach { s -> Text("• ${s.label} — ${s.kind}", fontSize = 12.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(vertical = 1.dp)) }
            Text("أي مرسل تاني تختاره بنفسك من \"إضافة بنك أو مصدر\" بيتقرا كمان.", fontSize = 11.sp, color = Color(0xFF6B7A76), modifier = Modifier.padding(top = 4.dp))
            Text("التطبيق بيستقبل كل رسالة SMS على الموبايل عشان يعرف إذا كانت عملية. اللي جاي من مصدر مش في القايمة دي مش بيتسجل في محفظة، وبيظهر في \"رسائل غير مضافة\" لو فيه عملية اتقرت.", fontSize = 11.sp, color = Color(0xFF6B7A76), modifier = Modifier.padding(top = 4.dp))
        }
        SectionCard("بيتسجل مع كل عملية") {
            ReadScope.recorded.forEach { Text("• $it", fontSize = 12.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(vertical = 1.dp)) }
        }
        SectionCard("بيتبعت لحسابك على السيرفر") {
            ReadScope.uploaded.forEach { Text("• $it", fontSize = 12.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(vertical = 1.dp)) }
            Text("ده عشان الحساب يبان على أجهزتك التانية. مش بيتبعت لأي حد تاني.", fontSize = 11.sp, color = Color(0xFF6B7A76), modifier = Modifier.padding(top = 4.dp))
        }
        SectionCard("بيفضل على الموبايل بس") {
            ReadScope.localOnly.forEach { Text("• $it", fontSize = 12.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(vertical = 1.dp)) }
        }
        SectionCard("بيتجاهل ومش بيتسجل كعملية") {
            ReadScope.ignored.forEach { Text("• $it", fontSize = 12.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(vertical = 1.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text("القراءة كلها على الموبايل. اللي بيتبعت للسيرفر هو اللي مكتوب فوق بس.", fontSize = 10.sp, color = Color(0xFF6B7A76))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp))
            .background(Th.card).padding(14.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), fontSize = 13.sp)
        Spacer(Modifier.height(5.dp))
        content()
    }
}

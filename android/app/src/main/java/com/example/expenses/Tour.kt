package com.example.expenses

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** جولة سريعة بتشرح الشاشات الأساسية. بتظهر مرة واحدة وممكن تتفتح تاني من الإعدادات. */
object Tour {
    val show = mutableStateOf(false)
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun checkFirstRun(c: Context) { if (!sp(c).getBoolean("tour_done", false)) show.value = true }
    fun done(c: Context) { sp(c).edit().putBoolean("tour_done", true).apply(); show.value = false }
    val steps = listOf(
        "الرئيسية" to "رصيدك وأرقام الدخل والصرف في الأعلى. تحتها أقسام: تنبيهات، الأرصدة، الميزانية، وآخر العمليات. اضغط على أي رقم يفتح تفاصيله، واضغط على علامة i جنب أي كارت يشرحلك الرقم ده جاي منين.",
        "الرسائل" to "كل رسائل البنوك والمحافظ اللي اتقرت. ابحث، فلتر بالنوع أو المحفظة، واضغط على أي عملية تعدل تصنيفها أو تضيف ملاحظة ووسم.",
        "الإحصائيات" to "رسم الدخل مقابل الصرف، التصنيفات، مقارنة الشهر بالشهر اللي فات، وتصدير CSV وPDF. اختار الفترة من فوق.",
        "اشتراكات" to "بتكتشف الاشتراكات والدفعات الشهرية المتكررة من رسايلك وتعرض إجماليها وموعد التجديد التقريبي. القسم ده ممكن الأدمن يقفله.",
        "الإعدادات" to "منظمة في أقسام: المظهر، الرسائل والإشعارات، الأدوات، الأمان والخصوصية، الحساب. وفي الرئيسية والإحصائيات زر تخصيص الشاشة لإخفاء الأقسام وترتيبها."
    )
}

@Composable
fun TourDialog() {
    val ctx = LocalContext.current
    if (!Tour.show.value) return
    var i by remember { mutableStateOf(0) }
    val (t, x) = Tour.steps[i]
    AlertDialog(
        onDismissRequest = { Tour.done(ctx) },
        title = { Text("${i + 1}/${Tour.steps.size}  $t", fontWeight = FontWeight.Bold) },
        text = { Text(x, fontSize = 14.sp) },
        confirmButton = { TextButton(onClick = { if (i < Tour.steps.size - 1) i++ else Tour.done(ctx) }) { Text(if (i < Tour.steps.size - 1) "التالي" else "تمام") } },
        dismissButton = { TextButton(onClick = { Tour.done(ctx) }) { Text("تخطي") } }
    )
}

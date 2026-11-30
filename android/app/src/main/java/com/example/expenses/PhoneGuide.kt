package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** دليل تشغيل التطبيق في الخلفية حسب الشركة المصنعة (الخطوات عامة، وأسماء القوايم بتختلف حسب إصدار النظام). */
object PhoneGuide {
    fun brand(m: String): String { val s = m.lowercase(); return when {
        s.contains("xiaomi") || s.contains("redmi") || s.contains("poco") -> "xiaomi"
        s.contains("oppo") || s.contains("oneplus") -> "oppo"
        s.contains("realme") -> "realme"
        s.contains("samsung") -> "samsung"
        s.contains("vivo") || s.contains("iqoo") -> "vivo"
        s.contains("huawei") || s.contains("honor") -> "huawei"
        s.contains("infinix") || s.contains("tecno") || s.contains("itel") -> "transsion"
        else -> "other" } }
    fun steps(b: String): List<String> = when (b) {
        "xiaomi" -> listOf("الإعدادات > التطبيقات > إدارة التطبيقات > B Cash > التشغيل التلقائي: فعّله.", "نفس الصفحة > توفير الطاقة (Battery saver) > بدون قيود.", "افتح قايمة التطبيقات الأخيرة، اسحب بطاقة B Cash لتحت أو اضغط القفل 🔒 عشان متتقفلش.")
        "oppo", "realme" -> listOf("الإعدادات > إدارة التطبيقات > B Cash > استخدام البطارية: السماح بالنشاط في الخلفية.", "الإعدادات > إدارة التطبيقات > B Cash > بدء التشغيل التلقائي: فعّله.", "اقفل التطبيق في القايمة الأخيرة (سحب لتحت > قفل).")
        "samsung" -> listOf("الإعدادات > التطبيقات > B Cash > البطارية: غير مقيد.", "الإعدادات > العناية بالجهاز > البطارية > حدود الاستخدام في الخلفية: شيل B Cash من تطبيقات النوم.", "Never auto-sleeping apps: ضيف B Cash.")
        "vivo" -> listOf("الإعدادات > البطارية > استهلاك البطارية في الخلفية > B Cash: السماح.", "i Manager > مدير التطبيقات > إدارة الإقلاع التلقائي: فعّل B Cash.")
        "huawei" -> listOf("الإعدادات > البطارية > إطلاق التطبيقات > B Cash: إدارة يدوية وفعّل التشغيل التلقائي والتشغيل الثانوي والتشغيل في الخلفية.")
        "transsion" -> listOf("الإعدادات > إدارة الهاتف/Phone Master > إدارة التشغيل التلقائي: فعّل B Cash.", "البطارية > B Cash: بدون قيود.")
        else -> listOf("الإعدادات > التطبيقات > B Cash > البطارية: بدون قيود (Unrestricted).", "اقفل التطبيق في الأخيرة لو الجهاز بيقفله (قفل 🔒).")
    }
}

@Composable
fun PhoneGuideCard() {
    val b = remember { PhoneGuide.brand(android.os.Build.MANUFACTURER) }
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)) {
        Text("📱 خلي التطبيق يقرا الرسايل في الخلفية", fontWeight = FontWeight.Bold)
        Text("جهازك: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL, fontSize = 11.sp, color = Color.Gray)
        TextButton(onClick = { open = !open }) { Text(if (open) "إخفاء الخطوات" else "اعرض الخطوات") }
        if (open) {
            PhoneGuide.steps(b).forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp)) }
            Text("أسماء القوايم تختلف حسب إصدار النظام. ولو الرسايل لسه بتفوت، جرب 🔍 تشخيص رسالة.", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

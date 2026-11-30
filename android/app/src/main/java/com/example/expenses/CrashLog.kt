package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

/** تقرير عطل بدون بيانات شخصية: اسم نوع الخطأ + مسار الدوال في التطبيق بس. رسالة الخطأ بتتشال لأنها ممكن تحتوي أرقام/أسماء. */
object CrashLog {
    val ver = mutableStateOf(0)
    fun sanitize(t: Throwable, version: String): String {
        val sb = StringBuilder("B Cash $version\n")
        var e: Throwable? = t; var depth = 0
        while (e != null && depth < 3) {
            sb.append(if (depth == 0) "" else "caused by ").append(e.javaClass.name).append('\n')
            e.stackTrace.filter { it.className.startsWith("com.example.expenses") }.take(12).forEach { sb.append("  at ").append(it.className.removePrefix("com.example.expenses.")).append('.').append(it.methodName).append(':').append(it.lineNumber).append('\n') }
            e = e.cause; depth++
        }
        return sb.toString()
    }
    fun install(c: Context) {
        val app = c.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, ex ->
            runCatching {
                app.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().putString("last_crash", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()) + "\n" + sanitize(ex, BuildConfig.VERSION_NAME)).commit()
            }
            prev?.uncaughtException(th, ex)
        }
    }
    fun last(c: Context): String { ver.value; return c.getSharedPreferences("bcash", Context.MODE_PRIVATE).getString("last_crash", "") ?: "" }
    fun clear(c: Context) { c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit().remove("last_crash").apply(); ver.value++ }
}

@Composable
fun CrashCard() {
    val ctx = LocalContext.current
    val cr = CrashLog.last(ctx)
    if (cr.isBlank()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFFDEBEC)).padding(14.dp)) {
        Text("⚠ التطبيق وقف قبل كده", fontWeight = FontWeight.Bold, color = Th.ink)
        Text("التقرير فيه نوع الخطأ ومكانه في الكود بس، من غير رسائلك أو أرقامك. ابعته لو حابب نصلحه.", fontSize = 10.sp, color = Th.muted)
        Text(cr.lines().take(4).joinToString("\n"), fontSize = 10.sp, color = Th.ink)
        Row {
            TextButton(onClick = {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, "B Cash crash").putExtra(android.content.Intent.EXTRA_TEXT, cr)
                runCatching { ctx.startActivity(android.content.Intent.createChooser(i, "إرسال تقرير العطل").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("مشاركة التقرير") }
            TextButton(onClick = { CrashLog.clear(ctx) }) { Text("مسح") }
        }
    }
}

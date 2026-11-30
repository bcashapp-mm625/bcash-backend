package com.example.expenses

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

object Req {
    fun notif(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun sms(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(c, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun all(c: Context) = notif(c) && sms(c) && battery(c) && overlay(c)
}

@Composable
fun SetupScreen(onReady: () -> Unit) {
    val ctx = LocalContext.current
    var n by remember { mutableStateOf(Req.notif(ctx)) }
    var s by remember { mutableStateOf(Req.sms(ctx)) }
    var b by remember { mutableStateOf(Req.battery(ctx)) }
    var o by remember { mutableStateOf(Req.overlay(ctx)) }
    var denied by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            n = Req.notif(ctx); s = Req.sms(ctx); b = Req.battery(ctx); o = Req.overlay(ctx)
            if (n && s && b && o) { onReady(); break }
            delay(700)
        }
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { n = Req.notif(ctx) }
    val smsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> s = Req.sms(ctx); if (!s) denied = true }
    fun go(i: Intent) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
    val done = listOf(n, s, b, o).count { it }

    Column(Modifier.fillMaxSize().background(Th.c(0xFFF4F7F6)).verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF0B7A5A), Color(0xFF12B886), Color(0xFF38D9A9)))).padding(24.dp)
        ) {
            Text("B Cash", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text("إعداد لازم قبل ما تبدأ", color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
            Text("فعّل الخطوات دي عشان الرسائل تتقري والإشعارات تظهر. التطبيق مش هيفتح غير لما كلهم يتفعلوا ($done/4).", color = Color.White.copy(alpha = .9f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        @Composable fun Step(i: Int, title: String, sub: String, ok: Boolean, btn: String, enabled: Boolean = true, onClick: () -> Unit) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(if (ok) Color(0xFF0B9E6F) else Th.c(0xFFE3F6EF)), contentAlignment = Alignment.Center) {
                    Text(if (ok) "✓" else "$i", color = if (ok) Color.White else Color(0xFF0B7A5A), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Th.c(0xFF16302B))
                    Text(sub, fontSize = 11.sp, color = Color(0xFF6B8580), lineHeight = 17.sp)
                }
                if (!ok) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (enabled) Color(0xFF0B9E6F) else Color(0xFFC5D2CE)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Text(btn, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
        Step(1, "الإشعارات", "عشان الإشعار العائم يظهر مع كل عملية.", n, "تفعيل") {
            if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            else go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            if (Build.VERSION.SDK_INT >= 33 && !n) {
                // لو المستخدم رفض قبل كده أندرويد مش هيعرض النافذة تاني، فنفتح إعدادات الإشعارات
            }
        }
        if (!n && Build.VERSION.SDK_INT >= 33) Text(
            "لو ما ظهرتش نافذة الإذن: ", Modifier.padding(horizontal = 24.dp), fontSize = 11.sp, color = Color(0xFF6B8580)
        )
        if (!n) Box(Modifier.padding(horizontal = 24.dp, vertical = 2.dp).clickable { go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) {
            Text("افتح إعدادات الإشعارات", color = Color(0xFF0B9E6F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Step(2, "السماح بالإعدادات المقيّدة", "أندرويد بيقفل إذن الرسائل للتطبيقات من خارج المتجر. افتح معلومات التطبيق > النقط التلاتة فوق > \"السماح بالإعدادات المقيّدة\" ثم ارجع.", s, "افتح الإعدادات") { go(appInfo) }
        Step(3, "قراءة الرسائل (SMS)", "عشان التطبيق يقرا رسائل البنك والمحافظ ويحسبها. اعمل الخطوة 2 الأول.", s, "تفعيل") {
            smsPerm.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
        }
        if (denied && !s) Text("لو الإذن اتحجب، ارجع للخطوة 2 وبعدين اضغط تفعيل تاني.", Modifier.padding(horizontal = 24.dp), fontSize = 11.sp, color = Th.c(0xFFE5484D))
        Step(4, "بدون قيود البطارية", "عشان الإشعارات توصل والتطبيق مقفول (خصوصا شاومي وسامسونج).", b, "تفعيل") {
            go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
        }
        Step(5, "الظهور فوق التطبيقات", "عشان الفقاعة العائمة تظهر فوق أي تطبيق.", o, "تفعيل") {
            go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
        }
        Spacer(Modifier.height(24.dp))
    }
}

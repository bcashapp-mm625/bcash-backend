package com.example.expenses

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.*

object Paywall {
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("paywall", false)
    fun until(c: Context) = sp(c).getLong("sub_until", 0L)
    fun active(c: Context) = until(c) > System.currentTimeMillis()
    /** التطبيق مجاني افتراضي. بيتقفل بس لو الأدمن فعّل الاشتراكات والمستخدم مش مشترك (وفي وضع الحساب) */
    fun locked(c: Context) = gated(c, "stats") || gated(c, "subs")
    fun gated(c: Context, f: String): Boolean {
        if (!enabled(c) || Prefs.localMode(c)) return false
        if (!(sp(c).getString("gated", "stats,subs") ?: "").split(",").contains(f)) return false
        val feats = (sp(c).getString("sub_feats", "all") ?: "all").split(",")
        return !(active(c) && (feats.contains("all") || feats.contains(f)))
    }
    fun numLimit(c: Context) = if (enabled(c) && !active(c) && !Prefs.localMode(c)) sp(c).getInt("num_limit", 0) else 0
    fun limitMsg(c: Context) = "وصلت للحد المجاني (${sp(c).getInt("num_limit", 0)} أرقام). اشترك من الأدمن لإضافة المزيد."
    fun plans(c: Context): List<Triple<Int, Double, String>> {
        val a = runCatching { JSONArray(sp(c).getString("plans", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Triple(o.optInt("days"), o.optDouble("price"), o.optString("title")) } }
    }
}

@Composable
fun PaywallScreen() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("🔒", fontSize = 44.sp)
        Text("الميزة دي للمشتركين", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text("الإحصائيات وتتبّع الاشتراكات متاحة بالاشتراك. باقي التطبيق مجاني.", textAlign = TextAlign.Center, color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        Paywall.plans(ctx).forEach { (days, price, title) ->
            Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFE3F6EF)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(title.ifBlank { "اشتراك $days يوم" }, fontWeight = FontWeight.Bold); Text("$days يوم", fontSize = 11.sp, color = Color.Gray) }
                Text("%,.0f ج.م".format(Locale.US, price), fontWeight = FontWeight.ExtraBold, color = Color(0xFF0E9A6B))
            }
        }
        Text("للاشتراك تواصل مع الإدارة بعد الدفع وهيتم تفعيل حسابك.", textAlign = TextAlign.Center, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
        if (Paywall.until(ctx) > 0) Text("آخر اشتراك انتهى " + SimpleDateFormat("d/M/yyyy", Locale.US).format(Date(Paywall.until(ctx))), fontSize = 10.sp, color = Color.Gray)
    }
}

/** قسم "مشترياتي": الاشتراكات المدفوعة اللي بيديرها الأدمن (منفصلة عن المدفوعات المتكررة المكتشفة) */
@Composable
fun MyPurchases() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val left = ((Paywall.until(ctx) - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp)
    ) {
        Text("🛒 مشترياتي (اشتراكات التطبيق)", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text(
            if (!Paywall.enabled(ctx)) "التطبيق مجاني حاليا، مفيش اشتراك مطلوب."
            else if (Paywall.active(ctx)) "اشتراكك ساري لحد " + SimpleDateFormat("d/M/yyyy", Locale.US).format(Date(Paywall.until(ctx))) + " (باقي $left يوم)"
            else "مفيش اشتراك ساري.",
            fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFF6B8580)
        )
        if (Paywall.enabled(ctx)) Paywall.plans(ctx).forEach { (days, price, title) ->
            Text("• ${title.ifBlank { "$days يوم" }}: $days يوم بـ ${"%,.0f".format(Locale.US, price)} ج.م", fontSize = 12.sp)
        }
        Text("التفعيل بيتم من الأدمن (الدفع الإلكتروني مش متوصل).", fontSize = 10.sp, color = androidx.compose.ui.graphics.Color.Gray)
    }
}

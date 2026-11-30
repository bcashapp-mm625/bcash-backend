package com.example.expenses

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** ويدجت الشاشة الرئيسية: إجمالي أرصدة المحافظ اللي أضفتها (آخر رسالة رصيد لكل محفظة). بيحترم "إخفاء الأرصدة". */
class BalanceWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { ids.forEach { m.updateAppWidget(it, build(c)) } }
    companion object {
        fun text(total: Double?, hidden: Boolean): String = if (total == null) "--" else if (hidden) "••••" else "%,.2f ج.م".format(java.util.Locale.US, total)
        fun build(c: Context): RemoteViews {
            val rv = RemoteViews(c.packageName, R.layout.widget_balance)
            val added = runCatching { Wallets.added(c) }.getOrDefault(emptySet())
            val bals = runCatching { Wallets.load(c).filterKeys { it in added } }.getOrDefault(emptyMap())
            val hidden = c.getSharedPreferences("bcash_sec", Context.MODE_PRIVATE).getBoolean("hide", false)
            rv.setTextViewText(R.id.wvalue, text(if (bals.isEmpty()) null else bals.values.sumOf { it.first }, hidden))
            rv.setTextViewText(R.id.wsub, if (bals.isEmpty()) "ضيف محفظة من التطبيق" else "${bals.size} محفظة")
            val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.wroot, pi)
            return rv
        }
        fun refresh(c: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(c)
                val ids = m.getAppWidgetIds(ComponentName(c, BalanceWidget::class.java))
                ids.forEach { m.updateAppWidget(it, build(c)) }
            }
        }
    }
}

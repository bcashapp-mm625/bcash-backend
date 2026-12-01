package com.example.expenses

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * أزرار الإشعار: "استبعاد" و"فتح".
 * لو نية الاستبعاد مش ممكن تتبعت على نسخة أندرويد دي، الزرار بياخد نية فتح التطبيق
 * بدل ما يعمل ولا حاجة، ولو التنفيذ نفسه فشل بنطلع إشعار بيفتح التطبيق.
 */
object NotifyActions {
    const val ACTION_EXCLUDE = "com.bcash.EXCLUDE_TX"

    fun excludeIntent(c: Context, t: Tx): PendingIntent? = runCatching {
        val i = Intent(c, ExcludeReceiver::class.java).setAction(ACTION_EXCLUDE)
            .putExtra("sender", t.sender).putExtra("body", t.body)
            .putExtra("date", t.date).putExtra("amount", t.amount)
        PendingIntent.getBroadcast(
            c, (t.date / 1000).toInt(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }.getOrNull()

    /** الزرار بيستخدم الاستبعاد لو متاح، وغير كده بيفتح التطبيق. */
    fun pick(exclude: PendingIntent?, fallback: PendingIntent): PendingIntent = exclude ?: fallback

    fun actionIntent(c: Context, t: Tx, fallback: PendingIntent): PendingIntent = pick(excludeIntent(c, t), fallback)

    fun attach(b: NotificationCompat.Builder, c: Context, t: Tx, open: PendingIntent): NotificationCompat.Builder =
        b.addAction(0, "استبعاد", actionIntent(c, t, open)).addAction(0, "فتح", open)
}

/** بيستبعد العملية من الإشعار على طول، ولو مقدرش بيطلع إشعار بيفتح التطبيق. */
class ExcludeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val date = i.getLongExtra("date", 0L)
        val ok = handle(c, i.getStringExtra("sender") ?: "", i.getStringExtra("body") ?: "", date, i.getDoubleExtra("amount", 0.0))
        runCatching { c.getSystemService(NotificationManager::class.java).cancel((date / 1000).toInt()) }
        if (!ok) Notify.fallback(c, "مقدرتش أستبعد الحركة دي", "افتح التطبيق واستبعدها من القائمة.")
    }

    companion object {
        fun handle(c: Context, sender: String, body: String, date: Long, amount: Double): Boolean = runCatching {
            if (body.isBlank() || date <= 0L) return false
            DupReview.exclude(c, Tx(amount = amount, type = "OUT", party = "", sender = sender, body = body, date = date))
            true
        }.getOrDefault(false)
    }
}

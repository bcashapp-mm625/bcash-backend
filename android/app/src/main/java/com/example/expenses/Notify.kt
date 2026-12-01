package com.example.expenses

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat

object Notify {
    const val CH = "bcash_tx"
    const val CH_OTHER = "bcash_other"

    fun ensure(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH) == null) {
                val ch = NotificationChannel(CH, "عمليات B Cash", NotificationManager.IMPORTANCE_HIGH)
                ch.description = "إشعار بكل عملية جديدة من رسائل البنك"
                ch.enableLights(true)
                ch.lightColor = 0xFF14B87A.toInt()
                ch.enableVibration(true)
                ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(CH_OTHER) == null) {
                val o = NotificationChannel(CH_OTHER, "رسائل مش مهمة", NotificationManager.IMPORTANCE_DEFAULT)
                o.description = "رسائل SMS مش من البنك أو المحفظة - متسجلة كعملية"
                nm.createNotificationChannel(o)
            }
        }
    }

    /** heads-up pop-up notification */
    fun tx(c: Context, t: Tx) {
        if (!Prefs.notifOn(c)) return
        try {
            ensure(c)
            val inc = t.type == "IN"
            val title = if (inc) "وارد +%.2f ج.م".format(t.amount) else "صادر -%.2f ج.م".format(t.amount)
            val who = if (t.party.isNotBlank()) t.party else t.sender
            val body = if (who.isNotBlank()) "$who\n${t.body.take(120)}" else t.body.take(140)

            val open = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n: Notification = NotifyActions.attach(NotificationCompat.Builder(c, CH), c, t, open)
                .setSmallIcon(if (inc) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_sys_upload_done)
                .setContentTitle(title)
                .setContentText(who.ifBlank { body.replace("\n", " ") })
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setColor(if (inc) 0xFF14B87A.toInt() else 0xFFC62828.toInt())
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(open)
                .build()
            c.getSystemService(NotificationManager::class.java).notify((t.date / 1000).toInt(), n)
        } catch (_: Throwable) {
        }
    }

    /** إشعار احتياطي: لو زرار الاستبعاد مقدرش ينفّذ، التكة بتفتح التطبيق بدل ما تروح ولا حاجة. */
    fun fallback(c: Context, title: String, body: String) {
        try {
            ensure(c)
            val open = PendingIntent.getActivity(
                c, 3, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(c, CH_OTHER).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT).setAutoCancel(true).setContentIntent(open).build()
            c.getSystemService(NotificationManager::class.java).notify(("fb" + title.hashCode()).hashCode(), n)
        } catch (_: Throwable) {
        }
    }

    /** heads-up for admin notifications / other phones' transactions, plus the floating bubble */
    fun push(c: Context, title: String, body: String) {
        try {
            ensure(c)
            val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(c, CH).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setDefaults(NotificationCompat.DEFAULT_ALL).setAutoCancel(true).setContentIntent(open).build()
            c.getSystemService(NotificationManager::class.java).notify((System.nanoTime() / 1000).toInt(), n)
            Handler(Looper.getMainLooper()).post { Bubble.show(c, "$title\n$body".take(120), true) }
        } catch (_: Throwable) {}
    }

    /** SMS that is not a bank / wallet message: tell the user it was ignored */
    fun ignored(c: Context, sender: String, body: String) {
        if (!Prefs.otherOn(c)) return
        try {
            ensure(c)
            val open = PendingIntent.getActivity(
                c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n: Notification = NotificationCompat.Builder(c, CH_OTHER)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("رسالة غير مهمة")
                .setContentText(if (sender.isNotBlank()) "$sender — اتجاهلت" else "اتجاهلت")
                .setStyle(NotificationCompat.BigTextStyle().bigText("مش رسالة بنك ولا محفظة، فمتسجلتش كعملية.\n\n" + body.take(200)))
                .setColor(0xFF607D8B.toInt())
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            c.getSystemService(NotificationManager::class.java).notify(("ig" + body.hashCode()).hashCode(), n)
        } catch (_: Throwable) {
        }
    }
}

/** floating bubble over other apps (needs SYSTEM_ALERT_WINDOW granted once) */
object Bubble {
    private var view: TextView? = null
    private var wm: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private var hide: Runnable? = null

    fun canShow(c: Context): Boolean =
        Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(c)

    fun show(c: Context, text: String, incoming: Boolean) {
        if (!canShow(c) || !Prefs.notifOn(c)) return
        try {
            val app = c.applicationContext
            val w = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            hideNow()
            val tv = TextView(app).apply {
                this.text = text
                setTextColor(Color.WHITE)
                textSize = 15f
                setPadding(46, 28, 46, 28)
                background = GradientDrawable().apply {
                    cornerRadius = 60f
                    setColor(if (incoming) 0xFF0E9A6B.toInt() else 0xFFB3261E.toInt())
                }
                elevation = 16f
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 110
            }
            w.addView(tv, lp)
            view = tv
            wm = w
            val r = Runnable { hideNow() }
            hide = r
            handler.postDelayed(r, 4500)
        } catch (_: Throwable) {
        }
    }

    private fun hideNow() {
        try {
            hide?.let { handler.removeCallbacks(it) }
            view?.let { v -> wm?.removeView(v) }
        } catch (_: Throwable) {
        }
        view = null
        hide = null
    }
}

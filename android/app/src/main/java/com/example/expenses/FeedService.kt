package com.example.expenses

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

/** Foreground service: polls the server every ~15s for admin notifications and transactions from the account's other phones. No Firebase. */
class FeedService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("bcash_svc") == null)
            nm.createNotificationChannel(NotificationChannel("bcash_svc", "خدمة الإشعارات", NotificationManager.IMPORTANCE_MIN))
        val n = NotificationCompat.Builder(this, "bcash_svc").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("B Cash شغال").setContentText("بيستقبل الإشعارات والعمليات").setPriority(NotificationCompat.PRIORITY_MIN).build()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(7, n)
        } catch (_: Throwable) { stopSelf(); return START_NOT_STICKY }
        if (job?.isActive != true) job = scope.launch {
            var flagsAt = 0L
            while (isActive) {
                if (Prefs.token(applicationContext) != null) runCatching {
                    // فترة السحب من الأعلام المدعومة (١٥..٣٠٠ ثانية). بتتقرأ من السيرفر كل ١٠ دقايق
                    // وبعد كده بتتخدم من الكاش، عشان الرقم يفضل شغال من غير نت.
                    if (System.currentTimeMillis() - flagsAt > FLAGS_EVERY_MS) {
                        runCatching { RemoteFlags.store(applicationContext, RemoteCfg.flags(applicationContext)) }
                        flagsAt = System.currentTimeMillis()
                    }
                    val f = Api.feed(applicationContext)
                    f.notes.forEach { (t, b) -> Notify.push(applicationContext, t, b) }
                    f.txs.forEach { x ->
                        val sign = if (x.type == "IN") "+" else "-"
                        Notify.push(applicationContext, "عملية جديدة $sign%.2f ج.م".format(x.amount),
                            (if (x.party.isNotBlank()) x.party + " · " else "") + (if (x.phone.isNotBlank()) x.phone else "رقم آخر"))
                    }
                    Prefs.setFeed(applicationContext, f.lastN, f.lastT)
                    if (f.txs.isNotEmpty()) sendBroadcast(Intent("com.bcash.REFRESH").setPackage(packageName))
                }
                runCatching { Advisor.dailyNotify(applicationContext) }
                runCatching { BillAlert.check(applicationContext) }
                delay(RemoteFlags.feedMs(applicationContext))
            }
        }
        return START_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        /** كل قد إيه بنسأل السيرفر عن الأعلام. السحب نفسه بيستخدم الرقم اللي جاي من الأعلام. */
        private const val FLAGS_EVERY_MS = 10 * 60 * 1000L

        fun start(c: Context) {
            if (Prefs.token(c) == null) return
            runCatching {
                val i = Intent(c, FeedService::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { FeedService.start(c) }
}

/** self-hosted update: download the APK from the server-provided URL, then open the installer */
object Updater {
    /** -1 = مفيش تحميل، 0..100 = نسبة التحميل، 101 = خلص وبيفتح التثبيت */
    val progress = androidx.compose.runtime.mutableStateOf(-1)
    private fun watch(dm: DownloadManager, id: Long) {
        Thread {
            var done = false
            while (!done) {
                val q = dm.query(DownloadManager.Query().setFilterById(id))
                if (q != null && q.moveToFirst()) {
                    val st = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val got = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val tot = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    if (st == DownloadManager.STATUS_SUCCESSFUL) { progress.value = 101; done = true }
                    else if (st == DownloadManager.STATUS_FAILED) { progress.value = -1; done = true }
                    else progress.value = if (tot > 0) (got * 100 / tot).toInt().coerceIn(0, 99) else 0
                } else { progress.value = -1; done = true }
                q?.close()
                if (!done) Thread.sleep(400)
            }
        }.start()
    }
    /** ملف مرفوع من تطبيق الأدمن: بيتنزل أجزاء من السيرفر ويتراجع md5 */
    private fun chunked(c: Context, url: String, name: String, onFail: () -> Unit) {
        progress.value = 0
        Thread {
            try {
                val base = url.trimEnd('/')
                fun get(u: String): ByteArray { val k = java.net.URL(u).openConnection() as java.net.HttpURLConnection; k.connectTimeout = 20000; k.readTimeout = 60000; try { if (k.responseCode != 200) throw RuntimeException("http " + k.responseCode); return k.inputStream.readBytes() } finally { k.disconnect() } }
                val meta = org.json.JSONObject(String(get("$base/meta")))
                val parts = meta.getInt("parts")
                val file = java.io.File(c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "bcash-$name.apk")
                if (file.exists()) file.delete()
                val md = java.security.MessageDigest.getInstance("MD5")
                file.outputStream().use { o -> for (i in 0 until parts) { val b = get("$base/$i"); md.update(b); o.write(b); progress.value = ((i + 1) * 100 / parts).coerceIn(0, 99) } }
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != meta.getString("md5")) { file.delete(); progress.value = -1; onFail(); return@Thread }
                progress.value = 101
                install(c, file, onFail)
            } catch (_: Throwable) { progress.value = -1; onFail() }
        }.start()
    }

    fun download(c: Context, url: String, name: String, onFail: () -> Unit) {
        if (url.contains("/api/v1/app/apk/")) { chunked(c, url, name, onFail); return }
        try {
            val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val file = java.io.File(c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "bcash-$name.apk")
            if (file.exists()) file.delete()
            val req = DownloadManager.Request(android.net.Uri.parse(url)).setTitle("تحديث B Cash")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(android.net.Uri.fromFile(file))
            val id = dm.enqueue(req)
            progress.value = 0
            watch(dm, id)
            val rc = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, i: Intent) {
                    if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                    runCatching { ctx.applicationContext.unregisterReceiver(this) }
                    install(ctx, file, onFail)
                }
            }
            val f = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= 33) c.applicationContext.registerReceiver(rc, f, Context.RECEIVER_EXPORTED) else c.applicationContext.registerReceiver(rc, f)
        } catch (_: Throwable) { onFail() }
    }

    fun install(c: Context, file: java.io.File, onFail: () -> Unit) {
        try {
            if (!file.exists() || file.length() < 100000) { onFail(); return }
            val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", file)
            c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) { onFail() }
    }
}

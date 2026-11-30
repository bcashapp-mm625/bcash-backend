package com.example.expenses.admin

import android.app.DownloadManager
import android.content.*
import android.os.Build

object Updater {
    /** ملف مرفوع من تطبيق الأدمن: بيتنزل أجزاء من السيرفر ويتراجع md5 */
    private fun chunked(c: Context, url: String, name: String, onFail: () -> Unit) {
        Thread {
            try {
                val base = url.trimEnd('/')
                fun get(u: String): ByteArray { val k = java.net.URL(u).openConnection() as java.net.HttpURLConnection; k.connectTimeout = 20000; k.readTimeout = 60000; try { if (k.responseCode != 200) throw RuntimeException("http " + k.responseCode); return k.inputStream.readBytes() } finally { k.disconnect() } }
                val meta = org.json.JSONObject(String(get("$base/meta")))
                val parts = meta.getInt("parts")
                val file = java.io.File(c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "bcash-admin-$name.apk")
                if (file.exists()) file.delete()
                val md = java.security.MessageDigest.getInstance("MD5")
                file.outputStream().use { o -> for (i in 0 until parts) { val b = get("$base/$i"); md.update(b); o.write(b) } }
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != meta.getString("md5")) { file.delete(); onFail(); return@Thread }
                install(c, file, onFail)
            } catch (_: Throwable) { onFail() }
        }.start()
    }

    fun download(c: Context, url: String, name: String, onFail: () -> Unit) {
        if (url.contains("/api/v1/app/apk/")) { chunked(c, url, name, onFail); return }
        try {
            val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val file = java.io.File(c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "bcash-admin-$name.apk")
            if (file.exists()) file.delete()
            val req = DownloadManager.Request(android.net.Uri.parse(url)).setTitle("تحديث B Cash Admin")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(android.net.Uri.fromFile(file))
            val id = dm.enqueue(req)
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

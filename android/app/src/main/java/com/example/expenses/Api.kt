package com.example.expenses

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)

    fun baseUrl(c: Context): String {
        val b = sp(c).getString("base", null)
        // old placeholder address from v1.0/1.1 -> always use the real server
        if (b == null || b.contains("api.bcash.app") || b.contains("onrender.com")) {
            if (b != null) sp(c).edit().remove("base").apply()
            return BuildConfig.API_BASE_URL
        }
        return b
    }
    fun setBaseUrl(c: Context, u: String) {
        var s = u.trim()
        if (!s.startsWith("http")) s = "https://$s"
        sp(c).edit().putString("base", s.trimEnd('/')).apply()
    }
    fun token(c: Context): String? = sp(c).getString("token", null)
    fun email(c: Context): String? = sp(c).getString("email", null)
    fun setSession(c: Context, token: String?, email: String?) {
        val e = sp(c).edit()
        if (token == null) e.remove("token").remove("email") else e.putString("token", token).putString("email", email)
        e.apply()
    }
    fun localMode(c: Context): Boolean = sp(c).getBoolean("local", false)
    fun setLocal(c: Context, v: Boolean) = sp(c).edit().putBoolean("local", v).apply()
    fun notifOn(c: Context): Boolean = sp(c).getBoolean("notif", true)
    fun otherOn(c: Context): Boolean = sp(c).getBoolean("other", true)
    fun setOther(c: Context, v: Boolean) = sp(c).edit().putBoolean("other", v).apply()
    fun setNotif(c: Context, v: Boolean) = sp(c).edit().putBoolean("notif", v).apply()
    fun phone(c: Context): String = sp(c).getString("phone", "") ?: ""
    fun deviceLabel(c: Context): String = sp(c).getString("dlabel", null) ?: android.os.Build.MODEL
    fun deviceId(c: Context): String? = sp(c).getString("device_id", null)
    fun setDevice(c: Context, phone: String, label: String, id: String?) =
        sp(c).edit().putString("phone", phone).putString("dlabel", label).putString("device_id", id).apply()
    fun subsOn(c: Context): Boolean = sp(c).getBoolean("subs_on", true)
    /** الأدمن يقدر يقفل إظهار عمليات ما قبل التثبيت. الافتراضي مسموح، والظهور نفسه مقفول افتراضيًا. */
    fun oldAllowed(c: Context): Boolean = RemoteFlags.cached(c).oldTxAllowed
    fun setFlags(c: Context, subs: Boolean, old: Boolean) = sp(c).edit().putBoolean("subs_on", subs).putBoolean("old_allowed", old).apply()
    fun showOld(c: Context): Boolean = sp(c).getBoolean("show_old", false)
    fun setShowOld(c: Context, v: Boolean) = sp(c).edit().putBoolean("show_old", v).apply()
    fun lastN(c: Context): Long = sp(c).getLong("last_n", -1)
    fun lastT(c: Context): Long = sp(c).getLong("last_t", -1)
    fun setFeed(c: Context, n: Long, t: Long) = sp(c).edit().putLong("last_n", n).putLong("last_t", t).apply()
}

data class AdminUser(
    val id: String, val email: String, val income: Double, val expense: Double,
    val count: Int, val blocked: Boolean
)

/** REST client for the B Cash API (PostgreSQL backend). No Firebase, no Firestore. */
object Api {
    open class Err(message: String) : Exception(message)
    class NetErr(message: String) : Err(message)

    fun supportGet(c: Context, after: Long, wait: Boolean): List<Triple<Long, Boolean, String>> {
        val t = Prefs.token(c) ?: return emptyList()
        val r = call(c, "/api/v1/support/messages?after=$after" + if (wait) "&wait=1" else "", "GET", null, t)
        val a = r.optJSONArray("messages") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Triple(o.getLong("id"), o.getBoolean("from_admin"), o.getString("body")) } }
    }
    fun deleteAccount(c: Context, password: String, email: String) {
        val t = Prefs.token(c) ?: throw RuntimeException("مفيش جلسة")
        call(c, "/api/v1/me/delete", "POST", JSONObject().put("password", password).put("email", email), t)
    }
    fun logoutAll(c: Context) {
        val t = Prefs.token(c) ?: throw RuntimeException("مفيش جلسة")
        val r = call(c, "/api/v1/me/logout-all", "POST", JSONObject(), t)
        val nt = r.optString("token")
        if (nt.isBlank()) throw RuntimeException("السيرفر مرجعش جلسة جديدة")
        Prefs.setSession(c, nt, Prefs.email(c))
    }
    fun supportSend(c: Context, body: String) {
        val t = Prefs.token(c) ?: return
        call(c, "/api/v1/support/messages", "POST", JSONObject().put("body", body), t)
    }

    /** لو النت أو الـ DNS واقع لحظيًا: بنحاول ٣ مرات (بعد ١.٥ و٤ ثواني). الطلب ما وصلش للسيرفر فمفيش خطر تكرار. */
    private fun call(c: Context, path: String, method: String, body: JSONObject?, token: String?): JSONObject {
        var attempt = 0
        while (true) {
            try { return callOnce(c, path, method, body, token) }
            catch (e: NetErr) {
                if (attempt >= NetMsg.DELAYS.size) throw e
                try { Thread.sleep(NetMsg.DELAYS[attempt]) } catch (_: InterruptedException) { throw e }
                attempt++
            }
        }
    }

    private fun callOnce(c: Context, path: String, method: String, body: JSONObject?, token: String?): JSONObject {
        val con = (URL(Prefs.baseUrl(c) + path).openConnection() as HttpURLConnection)
        return try {
            con.requestMethod = method
            con.connectTimeout = 15000
            con.readTimeout = 20000
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.setRequestProperty("Accept", "application/json")
            if (token != null) con.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                con.doOutput = true
                con.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = con.responseCode
            val text = (if (code in 200..299) con.inputStream else con.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val m = try { JSONObject(text).optString("error") } catch (_: Exception) { "" }
                throw Err(if (m.isBlank()) "خطأ من السيرفر ($code)" else m)
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: Err) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            throw NetErr(NetMsg.friendly(e))
        } catch (e: java.net.ConnectException) {
            throw NetErr(NetMsg.friendly(e))
        } catch (e: Exception) {
            throw Err(NetMsg.friendly(e))
        } finally {
            con.disconnect()
        }
    }

    @android.annotation.SuppressLint("HardwareIds")
    fun hw(c: Context): String = runCatching { android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "" }.getOrDefault("")

    fun login(c: Context, email: String, pass: String): String {
        val r = call(c, "/api/v1/auth/login", "POST", JSONObject().put("email", email).put("password", pass).put("hw", hw(c)), null)
        val t = r.getString("token")
        Prefs.setSession(c, t, r.optString("email", email))
        return t
    }

    fun googleLogin(c: Context, idToken: String): String {
        val r = call(c, "/api/v1/auth/google", "POST", JSONObject().put("id_token", idToken).put("hw", hw(c)), null)
        val t = r.getString("token")
        Prefs.setSession(c, t, r.optString("email"))
        return t
    }

    fun register(c: Context, email: String, pass: String, name: String = "", username: String = "", phone: String = ""): String {
        val r = call(c, "/api/v1/auth/register", "POST", JSONObject().put("email", email).put("password", pass).put("name", name).put("username", username).put("phone", phone).put("hw", hw(c)), null)
        val t = r.getString("token")
        Prefs.setSession(c, t, r.optString("email", email))
        return t
    }

    fun logout(c: Context) = Prefs.setSession(c, null, null)

    /** returns true when the account is blocked */
    fun me(c: Context): Boolean {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val r = call(c, "/api/v1/me", "GET", null, t)
        Prefs.setFlags(c, r.optBoolean("subs_enabled", true), r.optBoolean("old_enabled", true))
        runCatching {
            val su = if (r.isNull("sub_until")) 0L else java.time.Instant.parse(r.optString("sub_until")).toEpochMilli()
            val pl = call(c, "/api/v1/plans", "GET", null, null)
            c.getSharedPreferences("bcash", Context.MODE_PRIVATE).edit()
                .putString("sub_feats", r.optString("sub_features", "all")).putLong("sub_until", su).putBoolean("paywall", pl.optBoolean("enabled")).putInt("num_limit", pl.optInt("number_limit", 0)).putString("gated", (pl.optJSONArray("gated") ?: org.json.JSONArray(listOf("stats", "subs"))).let { g -> (0 until g.length()).joinToString(",") { g.getString(it) } }).putString("plans", pl.optJSONArray("plans")?.toString() ?: "[]").apply()
        }
        return r.optBoolean("blocked", false)
    }

    fun deleteRemote(c: Context, cids: List<String>?, all: Boolean) {
        val t = Prefs.token(c) ?: return
        val b = JSONObject()
        if (all) b.put("all", true).put("device_id", Prefs.deviceId(c) ?: "") else b.put("cids", org.json.JSONArray(cids ?: emptyList<String>()))
        if (all && Prefs.deviceId(c) == null) b.remove("device_id")
        call(c, "/api/v1/transactions/delete", "POST", b, t)
    }

    fun pushTotals(c: Context, income: Double, expense: Double, count: Int) {
        val t = Prefs.token(c) ?: return
        call(c, "/api/v1/sync/totals", "POST",
            JSONObject().put("income", income).put("expense", expense).put("count", count), t)
    }

    // ---------- admin ----------
    fun adminLogin(c: Context, email: String, pass: String): Boolean {
        val r = call(c, "/api/v1/auth/login", "POST", JSONObject().put("email", email).put("password", pass), null)
        if (!r.optBoolean("admin", false)) throw Err("الحساب ده مش أدمن")
        Prefs.setSession(c, r.getString("token"), r.optString("email", email))
        return true
    }

    fun adminUsers(c: Context): List<AdminUser> {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val r = call(c, "/api/v1/admin/users?limit=500", "GET", null, t)
        val arr = r.optJSONArray("users") ?: return emptyList()
        val out = ArrayList<AdminUser>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                AdminUser(
                    o.optString("id"), o.optString("email"),
                    o.optDouble("income", 0.0), o.optDouble("expense", 0.0),
                    o.optInt("count", 0), o.optBoolean("blocked", false)
                )
            )
        }
        return out
    }

    fun setBlocked(c: Context, id: String, blocked: Boolean) {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        call(c, "/api/v1/admin/users/$id/blocked", "PATCH", JSONObject().put("blocked", blocked), t)
    }

    // ---------- v1.2: numbers, transactions, feed, update ----------
    data class Dev(val id: String, val label: String, val phone: String, val count: Int, val income: Double, val expense: Double, val balances: List<Triple<String, Double, Long>> = emptyList())
    data class RTx(val seq: Long, val phone: String, val amount: Double, val type: String, val party: String, val sender: String, val ts: Long, val cid: String = "")
    data class Feed(val notes: List<Pair<String, String>>, val txs: List<RTx>, val lastN: Long, val lastT: Long)
    data class Upd(val code: Int, val name: String, val url: String, val notes: String)

    private fun tok(c: Context) = Prefs.token(c) ?: throw Err("مش مسجل دخول")
    fun raw(c: Context, path: String, method: String, body: JSONObject?): JSONObject = call(c, path, method, body, tok(c))

    fun registerDevice(c: Context, label: String, phone: String): String {
        val r = call(c, "/api/v1/devices", "POST", JSONObject().put("label", label).put("phone", phone).put("platform", "android"), tok(c))
        val id = r.getString("id")
        Prefs.setDevice(c, phone, label, id)
        return id
    }

    fun addNumber(c: Context, label: String, phone: String): String =
        call(c, "/api/v1/devices", "POST", JSONObject().put("label", label).put("phone", phone).put("platform", "android"), tok(c)).getString("id")
    fun deleteDevice(c: Context, id: String) { call(c, "/api/v1/devices/$id", "DELETE", null, tok(c)) }

    fun devices(c: Context): List<Dev> {
        val arr = call(c, "/api/v1/devices", "GET", null, tok(c)).optJSONArray("devices") ?: return emptyList()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Dev(o.getString("id"), o.optString("label"), o.optString("phone"), o.optInt("count"), o.optDouble("income"), o.optDouble("expense"),
                (o.optJSONArray("balances") ?: org.json.JSONArray()).let { b -> (0 until b.length()).map { i -> b.getJSONObject(i).let { x -> Triple(x.optString("wallet"), x.optDouble("amount"), runCatching { java.time.Instant.parse(x.optString("ts")).toEpochMilli() }.getOrDefault(0L)) } } })
        }
    }

    fun pushBalance(c: Context, wallet: String, amount: Double, ts: Long, manual: Boolean) {
        val t = Prefs.token(c) ?: return
        if (Prefs.deviceId(c) == null) registerDevice(c, Prefs.deviceLabel(c), Prefs.phone(c))
        call(c, "/api/v1/devices/balance", "POST", JSONObject().put("device_id", Prefs.deviceId(c)).put("wallet", wallet).put("amount", amount).put("ts", ts).put("manual", manual), t)
    }

    fun cid(t: Tx): String {
        val h = java.security.MessageDigest.getInstance("SHA-256").digest("${t.sender}|${t.date}|${t.body}".toByteArray())
        return h.joinToString("") { "%02x".format(it) }.take(40)
    }

    fun pushTransactions(c: Context, list: List<Tx>) {
        val t = tok(c)
        if (Prefs.deviceId(c) == null) registerDevice(c, Prefs.deviceLabel(c), Prefs.phone(c))
        val dev = Prefs.deviceId(c)
        list.chunked(40).forEach { chunk ->
            val items = org.json.JSONArray()
            chunk.forEach { x ->
                items.put(JSONObject().put("cid", cid(x)).put("amount", x.amount).put("type", x.type).put("party", x.party)
                    .put("sender", x.sender).put("body", x.body).put("ts", x.date).put("phone", x.phone.ifBlank { Prefs.phone(c) }))
            }
            call(c, "/api/v1/transactions", "POST", JSONObject().put("items", items).put("device_id", dev), t)
        }
    }

    /** Production decoding of the /transactions response; kept separate so it can be tested with synthetic JSON. */
    fun parseTxItems(r: org.json.JSONObject): List<RTx> {
        val arr = r.optJSONArray("items") ?: org.json.JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val ts = try { java.time.Instant.parse(o.getString("ts")).toEpochMilli() } catch (_: Exception) { 0L }
            RTx(o.optLong("seq"), o.optString("phone"), o.optDouble("amount"), o.optString("kind"), o.optString("party"), o.optString("sender"), ts, o.optString("cid"))
        }
    }

    fun remoteTx(c: Context, phone: String?): Triple<List<RTx>, Double, Double> {
        val q = "/api/v1/transactions?limit=300" + if (!phone.isNullOrBlank()) "&phone=" + java.net.URLEncoder.encode(phone, "UTF-8") else ""
        val r = call(c, q, "GET", null, tok(c))
        val l = parseTxItems(r)
        return Triple(l, r.optDouble("income", 0.0), r.optDouble("expense", 0.0))
    }

    /** Feed rows are only used for notifications and a refresh broadcast (FeedService); they never enter the merged list. cid is kept anyway. */
    fun parseFeedTxs(r: org.json.JSONObject): List<RTx> {
        val ta = r.optJSONArray("transactions") ?: org.json.JSONArray()
        return (0 until ta.length()).map {
            val o = ta.getJSONObject(it)
            RTx(o.optLong("seq"), o.optString("phone"), o.optDouble("amount"), o.optString("kind"), o.optString("party"), "", 0L, o.optString("cid"))
        }
    }

    fun feed(c: Context): Feed {
        val r = call(c, "/api/v1/feed?after_n=${Prefs.lastN(c)}&after_t=${Prefs.lastT(c)}" +
            (Prefs.deviceId(c)?.let { "&device_id=$it" } ?: ""), "GET", null, tok(c))
        val na = r.optJSONArray("notifications") ?: org.json.JSONArray()
        val ta = r.optJSONArray("transactions") ?: org.json.JSONArray()
        val notes = (0 until na.length()).map { na.getJSONObject(it).let { o -> o.optString("title") to o.optString("body") } }
        val txs = parseFeedTxs(r)
        val first = Prefs.lastN(c) < 0 || Prefs.lastT(c) < 0
        return Feed(if (first) emptyList() else notes, if (first) emptyList() else txs, r.optLong("last_n"), r.optLong("last_t"))
    }

    private var updateKey=""
    private var updateCheckedAt=0L
    private var updateCached:Upd?=null
    @Synchronized fun checkUpdate(c: Context, app: String, current: Int): Upd? {
        val key=Prefs.baseUrl(c)+"|"+app+"|"+current
        val now=android.os.SystemClock.elapsedRealtime()
        if(key==updateKey && now-updateCheckedAt<60_000L)return updateCached
        // Bound failed checks too, so feed refreshes cannot hammer a broken DNS.
        if(key!=updateKey)updateCached=null
        updateKey=key;updateCheckedAt=now

        val r = call(c, "/api/v1/app/version?app=$app&cur=$current", "GET", null, null)
        val code = r.optInt("version_code", 0)
        updateCached=if (code > current) Upd(code, r.optString("version_name"), r.optString("apk_url"), r.optString("notes")) else null
        return updateCached
    }

    fun adminNotify(c: Context, title: String, body: String, userId: String?) {
        val o = JSONObject().put("title", title).put("body", body)
        if (!userId.isNullOrBlank()) o.put("user_id", userId)
        call(c, "/api/v1/admin/notify", "POST", o, tok(c))
    }
}

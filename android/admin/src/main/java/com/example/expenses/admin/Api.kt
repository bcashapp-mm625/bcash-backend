package com.example.expenses.admin

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("bcash_admin", Context.MODE_PRIVATE)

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
}

data class U(val id: String, val email: String, val income: Double, val expense: Double, val count: Int, val blocked: Boolean, val subs: Boolean = true, val old: Boolean = true)
data class Dev(val label: String, val phone: String, val platform: String, val count: Int, val income: Double, val expense: Double, val lastSeen: String, val balances: String = "")
data class Detail(val u: U, val devices: List<Dev>, val created: String, val profile: String = "", val subUntil: String = "", val recent: List<String> = emptyList())

object Api {
    class Err(message: String) : Exception(message)

    private fun call(c: Context, path: String, method: String, body: JSONObject?, token: String?): JSONObject {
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
        } catch (e: Exception) {
            throw Err("مش قادر أوصل للسيرفر: ${e.message ?: "خطأ شبكة"}")
        } finally {
            con.disconnect()
        }
    }

    fun raw(c: Context, path: String, method: String = "GET", body: JSONObject? = null): JSONObject = call(c, "/api/v1" + path, method, body, Prefs.token(c) ?: throw Err("مش مسجل دخول"))

    fun login(c: Context, email: String, pass: String, code: String = "") {
        val r = call(c, "/api/v1/auth/login", "POST", JSONObject().put("email", email).put("password", pass).apply { if (code.isNotBlank()) put("code", code.trim()) }, null)
        if (!r.optBoolean("admin", false)) throw Err("الحساب ده مش أدمن")
        Prefs.setSession(c, r.getString("token"), r.optString("email", email))
    }

    fun logout(c: Context) = Prefs.setSession(c, null, null)

    fun users(c: Context): List<U> {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val r = call(c, "/api/v1/admin/users?limit=500", "GET", null, t)
        val arr = r.optJSONArray("users") ?: return emptyList()
        val out = ArrayList<U>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(U(o.optString("id"), o.optString("email"), o.optDouble("income", 0.0),
                o.optDouble("expense", 0.0), o.optInt("count", 0), o.optBoolean("blocked", false), o.optBoolean("subs_enabled", true), o.optBoolean("old_enabled", true)))
        }
        return out
    }

    fun detail(c: Context, id: String): Detail {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val o = call(c, "/api/v1/admin/users/$id", "GET", null, t)
        val arr = o.optJSONArray("devices") ?: org.json.JSONArray()
        val ds = (0 until arr.length()).map { arr.getJSONObject(it).let { d -> Dev(d.optString("label"), d.optString("phone"), d.optString("platform"), d.optInt("count"), d.optDouble("income"), d.optDouble("expense"), d.optString("last_seen"), (d.optJSONArray("balances") ?: org.json.JSONArray()).let { b -> (0 until b.length()).joinToString("\n") { i -> b.getJSONObject(i).let { x -> "💰 " + x.optString("wallet") + ": " + "%,.2f".format(x.optDouble("amount")) + " ج.م" } } }) } }
        return Detail(U(o.optString("id"), o.optString("email"), o.optDouble("income", 0.0), o.optDouble("expense", 0.0), o.optInt("count"), o.optBoolean("blocked"), o.optBoolean("subs_enabled", true), o.optBoolean("old_enabled", true)), ds, o.optString("created"), "الاسم: ${o.optString("name").ifBlank { "-" }} | المستخدم: ${o.optString("username").ifBlank { "-" }} | موبايل: ${o.optString("phone").ifBlank { "-" }}", if (o.isNull("sub_until")) "" else o.optString("sub_until"),
            (o.optJSONArray("recent") ?: org.json.JSONArray()).let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { x ->
                val inc = x.optString("kind") == "IN"; val p = x.optString("party").ifBlank { x.optString("sender") }
                (if (inc) "⬇ استلم" + (if (p.isNotBlank()) " من $p" else "") else "⬆ أرسل" + (if (p.isNotBlank()) " إلى $p" else "")) + " · " + "%,.2f".format(x.optDouble("amount")) + " ج.م · " + x.optString("ts").take(16).replace('T', ' ') } } })
    }

    fun setFlags(c: Context, id: String, subs: Boolean?, old: Boolean?) {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val b = JSONObject(); if (subs != null) b.put("subs_enabled", subs); if (old != null) b.put("old_enabled", old)
        call(c, "/api/v1/admin/users/$id/flags", "PATCH", b, t)
    }

    fun setBlocked(c: Context, id: String, blocked: Boolean) {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        call(c, "/api/v1/admin/users/$id/blocked", "PATCH", JSONObject().put("blocked", blocked), t)
    }

    data class Upd(val code: Int, val name: String, val url: String, val notes: String)

    fun adminNotify(c: Context, title: String, body: String, userId: String?) {
        val t = Prefs.token(c) ?: throw Err("مش مسجل دخول")
        val o = JSONObject().put("title", title).put("body", body)
        if (!userId.isNullOrBlank()) o.put("user_id", userId)
        call(c, "/api/v1/admin/notify", "POST", o, t)
    }

    fun publishedCode(c: Context, app: String): Int = call(c, "/api/v1/app/version?app=$app", "GET", null, null).optInt("version_code", 0)

    fun checkUpdate(c: Context, current: Int): Upd? {
        val r = call(c, "/api/v1/app/version?app=admin&cur=$current", "GET", null, null)
        val code = r.optInt("version_code", 0)
        return if (code > current) Upd(code, r.optString("version_name"), r.optString("apk_url"), r.optString("notes")) else null
    }

    data class Plan(val id: Int, val days: Int, val price: Double, val title: String, val features: List<String> = listOf("all"))
    data class Plans(val enabled: Boolean, val plans: List<Plan>)

    fun plans(c: Context): Plans {
        val r = call(c, "/api/v1/plans", "GET", null, null)
        val a = r.optJSONArray("plans") ?: org.json.JSONArray()
        return Plans(r.optBoolean("enabled"), (0 until a.length()).map { a.getJSONObject(it).let { o -> Plan(o.optInt("id"), o.optInt("days"), o.optDouble("price"), o.optString("title"), (o.optJSONArray("features") ?: org.json.JSONArray()).let { f -> (0 until f.length()).map { f.getString(it) } }) } })
    }
    private fun tk(c: Context) = Prefs.token(c) ?: throw Err("مش مسجل دخول")
    fun setSubsEnabled(c: Context, on: Boolean) { call(c, "/api/v1/admin/subscriptions", "PUT", JSONObject().put("enabled", on), tk(c)) }
    fun addPlan(c: Context, days: Int, price: Double, title: String, features: List<String> = emptyList()) { call(c, "/api/v1/admin/plans", "POST", JSONObject().put("days", days).put("price", price).put("title", title).put("features", org.json.JSONArray(features)), tk(c)) }
    fun grantPlan(c: Context, userId: String, planId: Int): String = call(c, "/api/v1/admin/users/$userId/subscription", "POST", JSONObject().put("plan_id", planId), tk(c)).optString("sub_until")
    fun deletePlan(c: Context, id: Int) { call(c, "/api/v1/admin/plans/$id", "DELETE", null, tk(c)) }
    fun grantSub(c: Context, userId: String, days: Int): String = call(c, "/api/v1/admin/users/$userId/subscription", "POST", JSONObject().put("days", days), tk(c)).optString("sub_until")

    data class Stats(val total: Int, val new7: Int, val subs: Int, val blocked: Int, val devices: Int, val usersByDay: List<Pair<String, Int>>, val txByDay: List<Pair<String, Int>>, val expiring7: Int = 0, val expired: Int = 0, val new30: Int = 0, val txToday: Int = 0, val active1: Int = 0, val active7: Int = 0, val active30: Int = 0)
    fun stats(c: Context): Stats {
        val o = call(c, "/api/v1/admin/stats", "GET", null, tk(c))
        fun arr(k: String) = (o.optJSONArray(k) ?: org.json.JSONArray()).let { a -> (0 until a.length()).map { a.getJSONObject(it).let { x -> x.optString("d") to x.optInt("n") } } }
        return Stats(o.optInt("total"), o.optInt("new7"), o.optInt("subs"), o.optInt("blocked"), o.optInt("devices"), arr("users_by_day"), arr("tx_by_day"), o.optInt("expiring7"), o.optInt("expired"), o.optInt("new30"), o.optInt("tx_today"), o.optInt("active1"), o.optInt("active7"), o.optInt("active30"))
    }

    data class Thread(val id: String, val email: String, val name: String, val last: String, val lastAt: String, val fromAdmin: Boolean)
    data class Msg(val id: Long, val fromAdmin: Boolean, val body: String)
    fun threads(c: Context): List<Thread> {
        val a = call(c, "/api/v1/admin/support", "GET", null, tk(c)).optJSONArray("threads") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Thread(o.getString("id"), o.optString("email"), o.optString("name"), o.optString("last_body"), o.optString("last_at"), o.optBoolean("last_from_admin")) } }
    }
    fun msgs(c: Context, uid: String, after: Long, wait: Boolean): List<Msg> {
        val a = call(c, "/api/v1/admin/support/$uid?after=$after" + if (wait) "&wait=1" else "", "GET", null, tk(c)).optJSONArray("messages") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Msg(o.getLong("id"), o.getBoolean("from_admin"), o.getString("body")) } }
    }
    fun sendMsg(c: Context, uid: String, body: String) { call(c, "/api/v1/admin/support/$uid", "POST", JSONObject().put("body", body), tk(c)) }
    /** وسوم كل المستخدمين مرة واحدة للفلترة. لو فشل بنرجع فاضي ومبنعطّلش القايمة. */
    fun userTags(c: Context): Map<String, List<String>> {
        val o = call(c, "/api/v1/admin/user-tags", "GET", null, tk(c)).optJSONObject("tags") ?: return emptyMap()
        return o.keys().asSequence().associateWith { k -> val a = o.getJSONArray(k); (0 until a.length()).map { a.getString(it) } }
    }
    /** وسوم وملاحظة داخلية للمستخدم. الأدمن بس بيشوفها، مبتروحش لتطبيق المستخدم. */
    fun userNotes(c: Context, id: String): Pair<List<String>, String> {
        val o = call(c, "/api/v1/admin/users/$id/notes", "GET", null, tk(c))
        val a = o.optJSONArray("tags")
        return (0 until (a?.length() ?: 0)).map { a!!.getString(it) } to o.optString("note")
    }
    fun saveUserNotes(c: Context, id: String, tags: List<String>, note: String) {
        call(c, "/api/v1/admin/users/$id/notes", "PUT", JSONObject().put("tags", org.json.JSONArray(tags)).put("note", note), tk(c))
    }
    /** ملف CSV بالمستخدمين (بيتسجل في سجل الأدمن). بيرجع النص. */
    fun exportUsersCsv(c: Context): String = call(c, "/api/v1/admin/users/export", "POST", JSONObject(), tk(c)).optString("csv")
    fun deleteUser(c: Context, id: String, ban: Boolean) { call(c, "/api/v1/admin/users/$id" + if (ban) "?ban=1" else "", "DELETE", null, tk(c)) }
    data class Ver(val id: Int, val app: String, val name: String, val code: Int, val notes: String, val at: String)
    fun versions(c: Context): List<Ver> {
        val a = call(c, "/api/v1/admin/app-versions", "GET", null, tk(c)).optJSONArray("versions") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Ver(o.getInt("id"), o.optString("app"), o.optString("version_name"), o.optInt("version_code"), o.optString("notes"), o.optString("created_at")) } }
    }
    fun putVersion(c: Context, app: String, code: Int, name: String, url: String, notes: String) {
        call(c, "/api/v1/admin/app-version", "PUT", JSONObject().put("app", app).put("version_code", code).put("version_name", name).put("apk_url", url).put("notes", notes), tk(c))
    }
    /** يرفع جزء من الـAPK (حد أقصى 3MB). بيرجع JSON الرد (فيه done/md5 في آخر جزء) */
    fun uploadPart(c: Context, app: String, part: Int, parts: Int, data: ByteArray): JSONObject {
        val con = URL(Prefs.baseUrl(c) + "/api/v1/admin/apk/$app/part?part=$part&parts=$parts").openConnection() as HttpURLConnection
        return try {
            con.requestMethod = "POST"; con.connectTimeout = 20000; con.readTimeout = 60000; con.doOutput = true
            con.setRequestProperty("Content-Type", "application/octet-stream"); con.setRequestProperty("Authorization", "Bearer " + tk(c))
            con.setFixedLengthStreamingMode(data.size)
            con.outputStream.use { it.write(data) }
            val code = con.responseCode
            val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Err(runCatching { JSONObject(text).optString("error") }.getOrDefault("").ifBlank { "فشل رفع الجزء ${part + 1} ($code)" })
            JSONObject(text)
        } catch (e: Err) { throw e } catch (e: Exception) { throw Err("مش قادر أرفع: ${e.message ?: "خطأ شبكة"}") } finally { con.disconnect() }
    }
    fun deleteVersion(c: Context, id: Int) { call(c, "/api/v1/admin/app-versions/$id", "DELETE", null, tk(c)) }

    fun features(c: Context): Pair<Set<String>, Int> {
        val o = call(c, "/api/v1/plans", "GET", null, null)
        val g = o.optJSONArray("gated") ?: org.json.JSONArray(listOf("stats", "subs"))
        return (0 until g.length()).map { g.getString(it) }.toSet() to o.optInt("number_limit", 0)
    }
    fun setFeatures(c: Context, gated: Set<String>, limit: Int) {
        call(c, "/api/v1/admin/features", "PUT", JSONObject().put("gated", org.json.JSONArray(gated.toList())).put("number_limit", limit), tk(c))
    }
}

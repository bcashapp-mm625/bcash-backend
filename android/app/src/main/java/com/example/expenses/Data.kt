package com.example.expenses

import android.content.Context
import android.net.Uri
import androidx.room.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tx", indices = [Index(value = ["sender", "date", "body"], unique = true)])
data class Tx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double, val type: String, val party: String,
    val sender: String, val body: String, val date: Long,
    @ColumnInfo(defaultValue = "") val phone: String = ""
)

@Dao
interface TxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(t: Tx): Long
    @Query("SELECT * FROM tx ORDER BY date DESC") fun all(): Flow<List<Tx>>
    @Delete suspend fun delete(t: Tx)
    @Query("DELETE FROM tx WHERE id IN (:ids)") suspend fun deleteIds(ids: List<Long>)
    @Query("DELETE FROM tx") suspend fun deleteAll()
    @Query("SELECT COALESCE(SUM(amount),0) FROM tx WHERE type=:t") suspend fun sum(t: String): Double
    @Query("SELECT COUNT(*) FROM tx") suspend fun count(): Int
    @Query("SELECT * FROM tx ORDER BY date DESC") suspend fun snapshot(): List<Tx>
    @Query("SELECT COUNT(*) FROM tx WHERE sender=:s AND body=:b AND date BETWEEN :from AND :to") suspend fun nearSame(s: String, b: String, from: Long, to: Long): Int
}

val MIG_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tx ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
    }
}

@Database(entities = [Tx::class], version = 2, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): TxDao
    companion object {
        @Volatile private var i: AppDb? = null
        fun get(c: Context): AppDb = i ?: synchronized(this) {
            i ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "tx.db").addMigrations(MIG_1_2).build().also { i = it }
        }
    }
}

object Importer {
    /** Network boundary for pushing a balance; tests replace it so no traffic is sent. */
    @Volatile var balancePush: (Context, String, Double, Long) -> Unit = { c, w, b, d -> Api.pushBalance(c, w, b, d, false) }
    /** يسجل الرصيد (آخر رسالة بالتاريخ بتكسب). بيرجع true لو الرسالة فيها رصيد */
    fun balance(c: Context, sender: String, body: String, date: Long): Boolean {
        val b = Parser.parseBalance(body) ?: return false
        if (b < 0 || b > 50_000_000) return false
        val w = Wallets.detect(sender, body)
        if (Wallets.set(c, w, b, date)) runCatching { balancePush(c, w, b, date) }
        return true
    }

    /** سبب التخطي بالتصنيف بس (للعرض). مبيأثرش على اللي بيتحفظ. */
    fun skipKey(body: String): String = when (Classifier.classify(body)) {
        Kind.OTP, Kind.PROMO -> "ad"
        Kind.FAILED -> "failed"
        Kind.BALANCE -> "balance"
        Kind.OTHER -> "other"
        Kind.TRANSACTION -> "dupOrReview"
    }

    private val saveLock = kotlinx.coroutines.sync.Mutex()
    /** Same source timestamp, sender and body only. Distinct timestamps are distinct messages. */
    const val DUP_WINDOW_MS = 0L

    suspend fun save(c: Context, sender: String, body: String, date: Long, receiptAlias: Long? = null): Tx? = saveLock.withLock {
        val dao=AppDb.get(c).dao()
        for (stamp in SmsIdentity.timestamps(date,receiptAlias)) {
            if (dao.nearSame(sender,body,stamp,stamp)>0) return@withLock null
        }
        saveInner(c, sender, body, date)
    }

    /** يمسح التكرار الموجود (مرة لكل نسخة) ويسيب الأقدم. */
    suspend fun dedupeExisting(c: Context): Int {
        // Ambiguous historical matches are never deleted automatically.
        // Only identical source timestamp/sender/body are rejected at insert.
        return 0
    }

    /** A transaction-like message the parser can't read goes to user review; it must not move the balance before the user decides. */
    fun mayRecordBalance(body: String): Boolean =
        Parser.parse(body) != null || !(Classifier.classify(body) == Kind.TRANSACTION || Classifier.needsReview(body))

    private suspend fun saveInner(c: Context, sender: String, body: String, date: Long): Tx? {
        if (mayRecordBalance(body)) balance(c, sender, body, date)
        val p = Parser.parse(body)
        if (p == null) {
            val lk = Learn.lookup(c, sender, body)
            if (lk == "IGN") return null
            val la = Parser.firstAmount(body)
            if ((lk == "IN" || lk == "OUT") && la != null && la > 0) {
                val lt = Tx(amount = la, type = lk, party = "", sender = sender, body = body, date = date, phone = Prefs.phone(c))
                return if (AppDb.get(c).dao().insert(lt) > 0) lt else null
            }
        }
        if (p == null) { if (Classifier.classify(body) == Kind.TRANSACTION || Classifier.needsReview(body)) ReviewStore.add(c, sender, body, date); return null }
        val t = Tx(amount = p.amount, type = p.type, party = p.party, sender = sender, body = body, date = date, phone = Prefs.phone(c))
        val id = AppDb.get(c).dao().insert(t)
        return if (id > 0) t else null
    }

    /** فحص تاني للرسائل المخزنة بالمصنف الجديد: يمسح العمليات الغلط (عروض/OTP) ويعيد حساب الأرصدة. مرة لكل نسخة. */
    suspend fun rescan(c: Context): Int {
        val sp = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
        if (sp.getInt("rescan_ver", 0) >= 6) return 0
        val dao = AppDb.get(c).dao()
        val bad = dao.snapshot().filter { !it.body.startsWith("[يدوي]") && Classifier.classify(it.body) != Kind.TRANSACTION }.map { it.id }
        if (bad.isNotEmpty()) dao.deleteIds(bad)
        dao.snapshot().forEach { t ->
            val p = Parser.parse(t.body)
            if (p != null && !t.body.startsWith("[يدوي]") && (p.type != t.type || Math.abs(p.amount - t.amount) > 0.001 || (p.party != t.party && p.party.isNotBlank()))) { dao.deleteIds(listOf(t.id)); dao.insert(t.copy(id = 0, type = p.type, amount = p.amount, party = if (p.party.isNotBlank()) p.party else t.party)) }
            if (p == null && !t.body.startsWith("[يدوي]")) dao.deleteIds(listOf(t.id))
        }
        sp.edit().putString("balances", "{}").apply()
        val msgs = ArrayList<Triple<String, String, Long>>()
        runCatching {
            c.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date"), null, null, "date ASC")?.use {
                while (it.moveToNext()) msgs.add(Triple(it.getString(0) ?: "", it.getString(1) ?: "", it.getLong(2)))
            }
        }
        dao.snapshot().forEach { msgs.add(Triple(it.sender, it.body, it.date)) }
        msgs.sortBy { it.third }
        msgs.forEach { (a, b, d) ->
            val v = Parser.parseBalance(b)
            if (v != null && v >= 0 && v <= 50_000_000) Wallets.set(c, Wallets.detect(a, b), v, d)
        }
        val now = System.currentTimeMillis()
        runCatching { Wallets.load(c).forEach { (w, v) -> Api.pushBalance(c, w, v.first, now, true) } }
        sp.edit().putInt("rescan_ver", 6).putBoolean("show_old", false).apply()
        return bad.size
    }

    suspend fun importInbox(c: Context, limit: Int = 2000, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }, skips: MutableMap<String, Int>? = null): Int {
        var n = 0
        val cur = c.contentResolver.query(
            Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date", "date_sent"), null, null, "date DESC"
        ) ?: return 0
        cur.use {
            var k = 0
            val total = minOf(it.count, limit)
            onProgress(0, total)
            while (it.moveToNext() && k < limit) {
                k++
                if (k % 25 == 0) onProgress(k, total)
                // PDU timestamp is sent-time, NOT inbox receipt-time.
                // Use the matching inbox sent-time column when supplied by Android.
                val sent = it.getLong(3)
                val sourceTime = if (sent > 0) sent else it.getLong(2)
                val body = it.getString(1) ?: ""
                if (save(c, it.getString(0) ?: "", body, sourceTime, it.getLong(2)) != null) n++
                else skips?.let { m -> val key = skipKey(body); m[key] = (m[key] ?: 0) + 1 }
            }
            onProgress(k, total)
        }
        return n
    }
}

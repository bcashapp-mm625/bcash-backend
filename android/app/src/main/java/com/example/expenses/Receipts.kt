package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** صورة إيصال لكل عملية. محلية بس على الموبايل (مجلد التطبيق الخاص)، مبتتبعتش للسيرفر ولا بتتشارك. */
object Receipts {
    private const val MAX = 1280
    private fun dir(c: Context) = File(c.filesDir, "receipts").also { it.mkdirs() }
    private fun name(t: Tx) = MessageDigest.getInstance("SHA-256").digest(TxMeta.key(t).toByteArray()).take(12).joinToString("") { "%02x".format(it) } + ".jpg"
    fun file(c: Context, t: Tx): File = File(dir(c), name(t))
    fun has(c: Context, t: Tx) = file(c, t).let { it.exists() && it.length() > 0 }

    /** بيصغّر لأقصى 1280px ويحفظ JPEG. بيرجع false لو الملف مش صورة صالحة وبلا ما يكسر الموجود. */
    fun save(c: Context, t: Tx, open: () -> InputStream?): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val stream = open() ?: return false
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var s = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / (s * 2) >= MAX) s *= 2
        val bmp = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: return false
        val k = minOf(1.0, MAX.toDouble() / maxOf(bmp.width, bmp.height))
        val out = if (k < 1.0) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true) else bmp
        val tmp = File(dir(c), name(t) + ".tmp")
        tmp.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        val f = file(c, t)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        tmp.delete()
        return has(c, t)
    }

    /** بيمسح أي صورة مفيش عملية بتطابقها (حذف، استبعاد من القاعدة، ملف ناقص). الصورة بتتعرف بنفس مفتاح العملية، فاسترجاع عملية محذوفة بيرجّع صورتها. */
    fun prune(c: Context, txs: Collection<Tx>): Int {
        val keep = txs.map { name(it) }.toSet()
        var n = 0
        dir(c).listFiles()?.forEach { f -> if (f.name !in keep) { if (f.delete()) n++ } }
        return n
    }

    /** مسح كل الصور (عند حذف كل العمليات). */
    fun clearAll(c: Context): Int = prune(c, emptyList())

    fun remove(c: Context, t: Tx) { file(c, t).delete() }
    fun bitmap(c: Context, t: Tx): Bitmap? = if (has(c, t)) BitmapFactory.decodeFile(file(c, t).path) else null
}

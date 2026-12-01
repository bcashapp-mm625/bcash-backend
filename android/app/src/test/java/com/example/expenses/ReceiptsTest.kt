package com.example.expenses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReceiptsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private fun png(w: Int, h: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF336699.toInt())
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
    private val t1 = Tx(amount = 10.0, type = "OUT", party = "", sender = "X", body = "", date = 1_700_000_000_000)
    private val t2 = t1.copy(amount = 11.0)

    @Test fun savesShrinksAndRemovesPerTransaction() {
        Receipts.remove(ctx, t1); Receipts.remove(ctx, t2)
        assertFalse(Receipts.has(ctx, t1))
        assertTrue(Receipts.save(ctx, t1) { ByteArrayInputStream(png(3000, 1500)) })
        assertTrue(Receipts.has(ctx, t1))
        assertFalse("الصورة مش بتروح لعملية تانية", Receipts.has(ctx, t2))
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(Receipts.file(ctx, t1).path, o)
        assertTrue(maxOf(o.outWidth, o.outHeight) <= 1280)
        assertNotNull(Receipts.bitmap(ctx, t1))
        Receipts.remove(ctx, t1)
        assertFalse(Receipts.has(ctx, t1))
    }

    @Test fun nonImageIsRejectedAndKeepsTheOldPhoto() {
        Receipts.remove(ctx, t1)
        assertTrue(Receipts.save(ctx, t1) { ByteArrayInputStream(png(200, 100)) })
        val before = Receipts.file(ctx, t1).length()
        assertFalse(Receipts.save(ctx, t1) { ByteArrayInputStream("not an image".toByteArray()) })
        assertTrue(Receipts.has(ctx, t1)); assertEquals(before, Receipts.file(ctx, t1).length())
        assertFalse(Receipts.save(ctx, t2) { null })
        Receipts.remove(ctx, t1)
    }

    @Test fun pruneRemovesOnlyPhotosWithNoMatchingTransaction() {
        Receipts.clearAll(ctx)
        assertTrue(Receipts.save(ctx, t1) { ByteArrayInputStream(png(200, 100)) })
        assertTrue(Receipts.save(ctx, t2) { ByteArrayInputStream(png(200, 100)) })
        // t1 اتحذفت، t2 لسه موجودة
        assertEquals(1, Receipts.prune(ctx, listOf(t2.copy(id = 77))))
        assertFalse(Receipts.has(ctx, t1)); assertTrue(Receipts.has(ctx, t2))
    }

    @Test fun undoKeepsThePhotoBecauseTheKeyIsTheSame() {
        Receipts.clearAll(ctx)
        assertTrue(Receipts.save(ctx, t1) { ByteArrayInputStream(png(200, 100)) })
        // الاسترجاع بيدخل نفس العملية بـ id جديد: نفس (التاريخ، المبلغ، المرسل)
        assertEquals(0, Receipts.prune(ctx, listOf(t1.copy(id = 12345))))
        assertTrue(Receipts.has(ctx, t1))
    }

    @Test fun deleteAllAndEmptyDatabaseClearEverythingIncludingStrayFiles() {
        Receipts.clearAll(ctx)
        assertTrue(Receipts.save(ctx, t1) { ByteArrayInputStream(png(200, 100)) })
        assertTrue(Receipts.save(ctx, t2) { ByteArrayInputStream(png(200, 100)) })
        java.io.File(Receipts.file(ctx, t1).parentFile, "stray.tmp").writeText("x")
        assertEquals(3, Receipts.clearAll(ctx))
        assertFalse(Receipts.has(ctx, t1)); assertFalse(Receipts.has(ctx, t2))
        assertEquals(0, Receipts.clearAll(ctx))
    }
}

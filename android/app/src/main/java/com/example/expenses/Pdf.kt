package com.example.expenses

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/** تصدير تقرير الفترة PDF بدون مكتبات. الشكل العربي ما اتجربش على جهاز حقيقي. */
object PdfExport {
    const val MAX_ROWS = 400
    fun lines(list: List<Tx>): List<String> {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return list.sortedByDescending { it.date }.take(MAX_ROWS).map {
            "${f.format(Date(it.date))}   ${if (it.type == "IN") "+" else "-"}${"%,.2f".format(Locale.US, it.amount)}   ${it.party.ifBlank { it.sender }}".take(80)
        }
    }
    fun write(c: Context, list: List<Tx>): File {
        val dir = File(c.getExternalFilesDir(null), "Download").also { it.mkdirs() }
        val file = File(dir, "bcash-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".pdf")
        val doc = PdfDocument()
        val title = Paint().apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val body = Paint().apply { textSize = 11f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val inc = list.filter { it.type == "IN" }.sumOf { it.amount }; val out = list.filter { it.type == "OUT" }.sumOf { it.amount }
        val rows = lines(list)
        val perPage = 48
        val pages = maxOf(1, (rows.size + perPage - 1) / perPage)
        for (p in 0 until pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, p + 1).create())
            val cv = page.canvas
            var y = 50f
            if (p == 0) {
                cv.drawText("تقرير B Cash", 555f, y, title); y += 28f
                cv.drawText("الدخل: ${"%,.2f".format(Locale.US, inc)}   الصرف: ${"%,.2f".format(Locale.US, out)}   الصافي: ${"%,.2f".format(Locale.US, inc - out)}", 555f, y, body); y += 18f
                cv.drawText("عدد العمليات: ${list.size}" + if (list.size > MAX_ROWS) " (المعروض آخر $MAX_ROWS)" else "", 555f, y, body); y += 26f
            }
            rows.drop(p * perPage).take(perPage).forEach { cv.drawText(it, 555f, y, body); y += 15f }
            cv.drawText("${p + 1}/$pages", 300f, 820f, body)
            doc.finishPage(page)
        }
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }
    fun share(c: Context, list: List<Tx>) {
        val file = write(c, list)
        val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", file)
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/pdf").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        c.startActivity(android.content.Intent.createChooser(i, "تصدير PDF").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

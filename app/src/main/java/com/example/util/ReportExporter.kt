package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.AttendanceRecord
import com.example.data.WibTimeUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ReportExporter {

    private fun reportsDir(context: Context): File {
        val dir = File(context.cacheDir, "reports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\n", " ").replace("\r", " ")
        return if (cleaned.contains(",") || cleaned.contains("\"") || cleaned.contains(";")) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else cleaned
    }

    fun exportExcelCsv(
        context: Context,
        title: String,
        records: List<AttendanceRecord>
    ): Result<File> {
        return try {
            val safeName = "HD_TANI_LAPORAN_${WibTimeUtils.todayDateKey()}.csv"
            val file = File(reportsDir(context), safeName)
            val sb = StringBuilder()
            // UTF-8 BOM so Microsoft Excel opens Indonesian characters cleanly
            sb.append('\uFEFF')
            sb.appendLine("# $title")
            sb.appendLine("No,Tanggal,Nama Karyawan,Email,Jam Masuk (WIB),Jam Pulang (WIB),Durasi Kerja,Terlambat (Menit),Status,Lokasi Masuk,Lokasi Pulang,Indikasi GPS Tidak Wajar,Alasan Koreksi")
            records.forEachIndexed { idx, rec ->
                val mockFlag = if (rec.checkInMockSuspected || rec.checkOutMockSuspected) "Ya" else "Tidak"
                sb.appendLine(
                    listOf(
                        (idx + 1).toString(),
                        rec.dateKey,
                        rec.employeeName,
                        rec.employeeEmail,
                        rec.checkInTimeWib.ifBlank { "-" },
                        rec.checkOutTimeWib.ifBlank { "-" },
                        WibTimeUtils.formatDuration(rec.workDurationMinutes),
                        rec.lateMinutes.toString(),
                        rec.parsedStatus().label,
                        rec.checkInAddress.ifBlank { "-" },
                        rec.checkOutAddress.ifBlank { "-" },
                        mockFlag,
                        rec.correctionReason.ifBlank { "-" }
                    ).joinToString(",") { escapeCsv(it) }
                )
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportPdf(
        context: Context,
        title: String,
        subtitle: String,
        records: List<AttendanceRecord>
    ): Result<File> {
        return try {
            val safeName = "HD_TANI_LAPORAN_${WibTimeUtils.todayDateKey()}.pdf"
            val file = File(reportsDir(context), safeName)
            val pdf = PdfDocument()
            // A4 landscape-friendly points (842 x 595)
            val pageWidth = 842
            val pageHeight = 595
            val margin = 32f
            val rowHeight = 20f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F4C29")
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#476354")
                textSize = 10f
            }
            val headerBgPaint = Paint().apply {
                color = Color.parseColor("#0F4C29")
            }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F2418")
                textSize = 9f
            }
            val altBgPaint = Paint().apply {
                color = Color.parseColor("#F3F7F4")
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#DCE7DF")
                strokeWidth = 0.8f
            }

            val colX = floatArrayOf(32f, 58f, 128f, 265f, 325f, 385f, 445f, 515f, 585f)
            val headers = arrayOf("No", "Tanggal", "Nama Karyawan", "Masuk", "Pulang", "Durasi", "Telat", "Status", "Lokasi")

            val rowsPerPage = 20
            val totalPages = ((records.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1

            for (pageIndex in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                // Header
                canvas.drawText("HD TANI ATTENDANCE — $title", margin, 36f, titlePaint)
                canvas.drawText(subtitle, margin, 52f, subPaint)
                canvas.drawText(
                    "Dicetak: ${WibTimeUtils.formatReadableDate()} ${WibTimeUtils.currentTimeHm()} WIB | Halaman ${pageIndex + 1}/$totalPages",
                    margin, 66f, subPaint
                )

                var y = 84f
                canvas.drawRect(margin, y, pageWidth - margin, y + 22f, headerBgPaint)
                headers.forEachIndexed { i, h ->
                    canvas.drawText(h, colX[i] + 4f, y + 14.5f, headerTextPaint)
                }
                y += 22f

                val from = pageIndex * rowsPerPage
                val to = minOf(from + rowsPerPage, records.size)
                if (records.isEmpty()) {
                    canvas.drawText("Tidak ada data absensi pada filter ini.", margin + 8f, y + 18f, cellPaint)
                } else {
                    for (i in from until to) {
                        val rec = records[i]
                        if ((i - from) % 2 == 1) {
                            canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altBgPaint)
                        }
                        canvas.drawText((i + 1).toString(), colX[0] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.dateKey, colX[1] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.employeeName.take(24), colX[2] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.checkInTimeWib.ifBlank { "-" }, colX[3] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.checkOutTimeWib.ifBlank { "-" }, colX[4] + 4f, y + 13f, cellPaint)
                        canvas.drawText(WibTimeUtils.formatDuration(rec.workDurationMinutes), colX[5] + 4f, y + 13f, cellPaint)
                        canvas.drawText(if (rec.lateMinutes > 0) "${rec.lateMinutes}m" else "-", colX[6] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.parsedStatus().label, colX[7] + 4f, y + 13f, cellPaint)
                        canvas.drawText(rec.checkInAddress.take(36).ifBlank { "-" }, colX[8] + 4f, y + 13f, cellPaint)
                        canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, linePaint)
                        y += rowHeight
                    }
                }

                // Summary footer on last page
                if (pageIndex == totalPages - 1) {
                    val totalDur = records.sumOf { it.workDurationMinutes }
                    val lateCount = records.count { it.lateMinutes > 0 }
                    val hadirCount = records.count { it.status == "HADIR" || it.status == "TERLAMBAT" || it.status == "DIKOREKSI" }
                    canvas.drawText(
                        "Total Record: ${records.size}  |  Hadir/Terlambat: $hadirCount  |  Keterlambatan: $lateCount  |  Total Jam Kerja: ${WibTimeUtils.formatDuration(totalDur)}",
                        margin, pageHeight - 26f, subPaint
                    )
                }

                pdf.finishPage(page)
            }

            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination!!.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(
            jobName,
            adapter,
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .build()
        )
    }
}

package com.example.voucher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import com.example.data.db.PrintDesignEntity
import com.example.data.db.VoucherEntity
import com.example.domain.validation.ValidationUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object VoucherExporter {

    private fun ensureExportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeFileName(base: String, ext: String): String {
        val clean = base.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).ifBlank { "vouchers" }
        return "${clean}_${System.currentTimeMillis()}.$ext"
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun xmlCell(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    fun exportCsv(context: Context, batchName: String, vouchers: List<VoucherEntity>): Result<File> =
        runCatching {
            val file = File(ensureExportDir(context), safeFileName(batchName, "csv"))
            val sb = StringBuilder()
            sb.append('\uFEFF') // UTF-8 BOM for clean Arabic support in Excel
            sb.appendLine("Batch,Username,Password,Profile,Duration,Validity,RateLimit,DataLimit,Price,Status,RouterSync")
            for (v in vouchers) {
                val dataStr = if (v.dataLimitBytes > 0) ValidationUtils.formatBytes(v.dataLimitBytes) else "Unlimited"
                sb.appendLine(
                    listOf(
                        v.batchName, v.username, v.password, v.profileName,
                        v.durationLabel, v.validityLabel, v.rateLimit, dataStr,
                        v.price, v.status, v.routerSyncState
                    ).joinToString(",") { csvCell(it) }
                )
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            file
        }

    fun exportExcelXml(context: Context, batchName: String, vouchers: List<VoucherEntity>): Result<File> =
        runCatching {
            val file = File(ensureExportDir(context), safeFileName(batchName, "xls"))
            val sb = StringBuilder()
            sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
            sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
            sb.appendLine("""<Worksheet ss:Name="Vouchers"><Table>""")
            val headers = listOf("Batch", "Username", "Password", "Profile", "Duration", "Validity", "Speed", "Data Limit", "Price", "Status", "Sync")
            sb.append("<Row>")
            headers.forEach { sb.append("""<Cell><Data ss:Type="String">${xmlCell(it)}</Data></Cell>""") }
            sb.appendLine("</Row>")
            for (v in vouchers) {
                val dataStr = if (v.dataLimitBytes > 0) ValidationUtils.formatBytes(v.dataLimitBytes) else "Unlimited"
                val vals = listOf(v.batchName, v.username, v.password, v.profileName, v.durationLabel, v.validityLabel, v.rateLimit, dataStr, v.price, v.status, v.routerSyncState)
                sb.append("<Row>")
                vals.forEach { sb.append("""<Cell><Data ss:Type="String">${xmlCell(it)}</Data></Cell>""") }
                sb.appendLine("</Row>")
            }
            sb.appendLine("</Table></Worksheet></Workbook>")
            file.writeText(sb.toString(), Charsets.UTF_8)
            file
        }

    fun exportPdf(
        context: Context,
        batchName: String,
        vouchers: List<VoucherEntity>,
        design: PrintDesignEntity
    ): Result<File> = runCatching {
        val file = File(ensureExportDir(context), safeFileName(batchName, "pdf"))
        val doc = PdfDocument()
        val pageWidth = 595 // A4 pt @ 72dpi
        val pageHeight = 842
        val margin = 24f
        val gap = 10f

        val cols = when (design.cardSize) {
            "LARGE" -> 2
            "COMPACT" -> 3
            else -> if (design.cardsPerPage <= 6) 2 else 3
        }
        val rows = (design.cardsPerPage / cols).coerceIn(2, 8)
        val perPage = cols * rows
        val cardW = (pageWidth - margin * 2 - gap * (cols - 1)) / cols
        val cardH = (pageHeight - margin * 2 - gap * (rows - 1)) / rows

        val accentColor = runCatching { Color.parseColor(design.accentHex) }.getOrDefault(Color.parseColor("#00A8E8"))
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 7f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7f
        }

        val pages = vouchers.chunked(perPage).ifEmpty { listOf(emptyList()) }
        pages.forEachIndexed { pageIndex, pageCards ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            pageCards.forEachIndexed { idx, v ->
                val c = idx % cols
                val r = idx / cols
                val left = margin + c * (cardW + gap)
                val top = margin + r * (cardH + gap)
                val rect = RectF(left, top, left + cardW, top + cardH)

                canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
                canvas.drawRoundRect(rect, 6f, 6f, borderPaint)

                val headerH = 20f
                val headerRect = RectF(left, top, left + cardW, top + headerH)
                canvas.drawRoundRect(headerRect, 6f, 6f, barPaint)
                canvas.drawRect(left, top + headerH - 6f, left + cardW, top + headerH, barPaint)
                canvas.drawText(design.networkName.take(22), left + 7f, top + 13.5f, titlePaint)

                if (design.showPrice && v.price.isNotBlank()) {
                    val pText = v.price
                    val pw = titlePaint.measureText(pText)
                    canvas.drawText(pText, left + cardW - pw - 7f, top + 13.5f, titlePaint)
                }

                val contentTop = top + headerH + 12f
                val textMaxW = if (design.showQrCode) cardW - 56f else cardW - 14f

                canvas.drawText("USER:", left + 7f, contentTop, labelPaint)
                canvas.drawText(v.username.take(14), left + 7f, contentTop + 11f, valuePaint)

                canvas.drawText("PASS:", left + 7f, contentTop + 24f, labelPaint)
                canvas.drawText(v.password.take(14), left + 7f, contentTop + 35f, valuePaint)

                val infoParts = mutableListOf<String>()
                infoParts += v.durationLabel
                if (design.showSpeed) infoParts += v.rateLimit
                if (design.showDataLimit && v.dataLimitBytes > 0) infoParts += ValidationUtils.formatBytes(v.dataLimitBytes)
                canvas.drawText(infoParts.joinToString(" • ").take((textMaxW / 3.4f).toInt().coerceAtLeast(18)), left + 7f, top + cardH - 8f, metaPaint)

                if (design.showQrCode) {
                    val qrSize = minOf(46f, cardH - headerH - 16f)
                    val qrBmp = QrMatrixGenerator.renderBitmap("U:${v.username};P:${v.password}", 160)
                    val qrRect = RectF(left + cardW - qrSize - 6f, top + headerH + 6f, left + cardW - 6f, top + headerH + 6f + qrSize)
                    canvas.drawBitmap(qrBmp, null, qrRect, null)
                }
            }
            doc.finishPage(page)
        }

        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        file
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }
}

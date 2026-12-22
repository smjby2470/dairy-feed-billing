package com.dairyfeed.billing.domain

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.dairyfeed.billing.data.local.*
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

object ReceiptAndPdfHelper {
    private val inr = NumberFormat.getNumberInstance(Locale("en", "IN"))
    private val dtFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    fun buildBillText(shopName: String, bill: BillEntity, currentBalanceAfterBill: Double, isHi: Boolean): String {
        val isFeed = bill.mode == SaleMode.FEED
        val unit = if (isFeed) "kg" else "L"
        val bagDetail = if (!bill.bagWeightsCsv.isNullOrBlank()) {
            val parts = bill.bagWeightsCsv.split(",")
            if (parts.size > 1) " (${parts.size} bags: ${parts.joinToString("+")} kg)" else ""
        } else ""

        return if (isHi) {
            buildString {
                appendLine("*$shopName*")
                appendLine(if (isFeed) "पशु आहार बिल" else "दूध बिल")
                appendLine("दिनांक: ${dtFmt.format(Date(bill.billTimestamp))} (${if (bill.shift == ShiftType.MORNING) "सुबह" else "शाम"})")
                appendLine("ग्राहक: ${bill.customerNameSnapshot} (${bill.customerVillageSnapshot})")
                appendLine("मात्रा: ${bill.quantity} $unit$bagDetail @ ₹${bill.rateApplied}/$unit")
                appendLine("आज का बिल: ₹${inr.format(bill.totalAmount)}")
                appendLine("पिछला बाकी: ₹${inr.format(bill.previousBalanceSnapshot)}")
                appendLine("जमा (${bill.paymentMethod}): ₹${inr.format(bill.paidAmount)}")
                appendLine("*कुल शेष: ₹${inr.format(currentBalanceAfterBill)}*")
            }
        } else {
            buildString {
                appendLine("*$shopName*")
                appendLine(if (isFeed) "Cattle Feed Bill" else "Milk Bill")
                appendLine("Date: ${dtFmt.format(Date(bill.billTimestamp))} (${bill.shift.name})")
                appendLine("Customer: ${bill.customerNameSnapshot} (${bill.customerVillageSnapshot})")
                appendLine("Qty: ${bill.quantity} $unit$bagDetail @ ₹${bill.rateApplied}/$unit")
                appendLine("Today's Bill: ₹${inr.format(bill.totalAmount)}")
                appendLine("Previous Balance: ₹${inr.format(bill.previousBalanceSnapshot)}")
                appendLine("Paid (${bill.paymentMethod}): ₹${inr.format(bill.paidAmount)}")
                appendLine("*Remaining Balance: ₹${inr.format(currentBalanceAfterBill)}*")
            }
        }
    }

    fun buildReminderText(shopName: String, customerName: String, mode: SaleMode, pendingAmount: Double, isHi: Boolean): String {
        val typeLabel = if (mode == SaleMode.FEED) {
            if (isHi) "पशु आहार" else "Cattle Feed"
        } else {
            if (isHi) "दूध" else "Milk"
        }
        return if (isHi) {
            "नमस्ते $customerName जी,\n$shopName की तरफ से निवेदन है कि आपका $typeLabel का बकाया ₹${inr.format(pendingAmount)} है। कृपया सुविधा अनुसार भुगतान करें। धन्यवाद!"
        } else {
            "Hello $customerName,\nFriendly reminder from $shopName: your pending balance for $typeLabel is ₹${inr.format(pendingAmount)}. Please pay at your convenience. Thank you!"
        }
    }

    fun openWhatsAppWithMessage(context: Context, phone: String?, message: String) {
        val digits = (phone ?: "").filter(Char::isDigit)
        val encoded = URLEncoder.encode(message, "UTF-8")
        val intent = if (digits.length == 10) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$digits?text=$encoded"))
        } else if (digits.length > 10) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$encoded"))
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage("com.whatsapp")
            }
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(fallback, "Share via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun generateAndSharePdf(context: Context, fileName: String, title: String, lines: List<String>) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 14f
        }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin + 12f
        canvas.drawText(title, margin, y, titlePaint)
        y += 28f
        canvas.drawLine(margin, y, pageWidth - margin, y, bodyPaint)
        y += 22f

        for (line in lines) {
            val layout = StaticLayout.Builder.obtain(line, 0, line.length, bodyPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(4f, 1f).build()
            if (y + layout.height > pageHeight - margin) {
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin
            }
            canvas.save(); canvas.translate(margin, y); layout.draw(canvas); canvas.restore()
            y += layout.height + 10f
        }
        doc.finishPage(page)

        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val pdfFile = File(dir, "$fileName.pdf")
        FileOutputStream(pdfFile).use { out -> doc.writeTo(out) }
        doc.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Save / Share PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
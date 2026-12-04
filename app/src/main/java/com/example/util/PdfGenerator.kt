package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.model.DonationRecord
import com.example.model.LedgerTransaction
import com.example.model.MemberProfile
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {

    private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    fun exportMemberListPdf(context: Context, members: List<MemberProfile>): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Member Directory Report", "Generated: ${dateFmt.format(Date())}")

        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 10.5f }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 11f; typeface = Typeface.DEFAULT_BOLD }

        canvas.drawText("Total Members: ${members.size}", 40f, y, boldPaint)
        y += 22f

        members.forEachIndexed { idx, m ->
            if (y > pageHeight - 60) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — Member Directory (Cont.)", "Page $pageNum")
            }
            canvas.drawText("${idx + 1}. ${m.fullName} [${m.membershipNumber}]", 40f, y, boldPaint)
            y += 14f
            canvas.drawText("   Category: ${m.category} | Status: ${m.status} (${m.approvalStatus}) | Blood: ${m.bloodGroup} | Phone: ${m.phone}", 40f, y, bodyPaint)
            y += 18f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_members_${System.currentTimeMillis()}.pdf")
    }

    fun exportFinancialReportPdf(
        context: Context,
        reportTitle: String,
        totalIncome: Double,
        totalExpense: Double,
        netBalance: Double,
        transactions: List<LedgerTransaction>
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — $reportTitle", "Generated: ${dateFmt.format(Date())}")

        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 10.5f }

        canvas.drawText("Verified Income: ₹${String.format(Locale.ENGLISH, "%.2f", totalIncome)}", 40f, y, boldPaint)
        y += 16f
        canvas.drawText("Verified Expenses: ₹${String.format(Locale.ENGLISH, "%.2f", totalExpense)}", 40f, y, boldPaint)
        y += 16f
        canvas.drawText("Net Fund Balance: ₹${String.format(Locale.ENGLISH, "%.2f", netBalance)}", 40f, y, boldPaint)
        y += 24f

        transactions.forEachIndexed { idx, tx ->
            if (y > pageHeight - 60) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — $reportTitle (Cont.)", "Page $pageNum")
            }
            val dateStr = if (tx.dateMillis > 0) dateFmt.format(Date(tx.dateMillis)) else "-"
            canvas.drawText("${idx + 1}. [${tx.type}] ${tx.referenceNumber} — ₹${tx.amount} (${tx.approvalStatus})", 40f, y, boldPaint)
            y += 14f
            canvas.drawText("   ${tx.category} | $dateStr | ${tx.description.take(65)}", 40f, y, bodyPaint)
            y += 18f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_finance_report_${System.currentTimeMillis()}.pdf")
    }

    fun exportDonationReceiptPdf(context: Context, donation: DonationRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 500, 1).create())
        val canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Official Donation Receipt", "Receipt No: ${donation.receiptNumber}")

        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11.5f }

        val donorDisplay = if (donation.anonymous) "Anonymous Devotee" else donation.donorName
        val lines = listOf(
            "Donor Name: $donorDisplay",
            "Amount Received: ₹${String.format(Locale.ENGLISH, "%.2f", donation.amount)}",
            "Category: ${donation.category}",
            "Purpose: ${donation.purpose}",
            "Payment Method: ${donation.paymentMethod}",
            "Transaction ID: ${donation.transactionId}",
            "Verification Status: ${donation.status}",
            "Date: ${if (donation.dateMillis > 0) dateFmt.format(Date(donation.dateMillis)) else dateFmt.format(Date())}"
        )
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, 40f, y, if (idx <= 1) boldPaint else bodyPaint)
            y += 24f
        }
        y += 20f
        canvas.drawText("Thank you for supporting Om Shiva religious & social welfare initiatives.", 40f, y, bodyPaint)
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_receipt_${donation.receiptNumber}.pdf")
    }

    fun exportMembershipCardPdf(context: Context, member: MemberProfile): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 420, 1).create())
        val canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Digital Membership Card", "Membership No: ${member.membershipNumber}")

        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 13f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }

        canvas.drawText(member.fullName, 40f, y, boldPaint); y += 22f
        canvas.drawText("Member ID: ${member.id}", 40f, y, bodyPaint); y += 18f
        canvas.drawText("Category: ${member.category} | Status: ${member.status} (${member.approvalStatus})", 40f, y, bodyPaint); y += 18f
        canvas.drawText("Blood Group: ${member.bloodGroup} | Joining: ${member.joiningDate}", 40f, y, bodyPaint); y += 24f

        val qrPayload = QrCodeUtils.buildMemberQrPayload(member.id, member.membershipNumber, member.qrToken)
        val qrBitmap = QrCodeUtils.generateQrBitmap(qrPayload, 160)
        canvas.drawBitmap(qrBitmap, 40f, y, null)
        canvas.drawText("Scan QR code to verify membership", 220f, y + 80f, bodyPaint)

        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_card_${member.membershipNumber}.pdf")
    }

    private fun drawHeader(canvas: Canvas, title: String, subtitle: String): Float {
        val headerBg = Paint().apply { color = Color.parseColor("#153A75") }
        canvas.drawRect(0f, 0f, 595f, 82f, headerBg)

        val accentBar = Paint().apply { color = Color.parseColor("#D9531E") }
        canvas.drawRect(0f, 82f, 595f, 88f, accentBar)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#FFF4D6")
            textSize = 11f
        }
        canvas.drawText(title, 40f, 38f, titlePaint)
        canvas.drawText(subtitle, 40f, 62f, subPaint)
        return 118f
    }

    private fun savePdfFile(context: Context, doc: PdfDocument, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        FileOutputStream(outFile).use { fos ->
            doc.writeTo(fos)
        }
        doc.close()
        return outFile
    }

    fun sharePdf(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
    }
}

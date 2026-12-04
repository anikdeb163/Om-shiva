package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.AreaCampaign
import com.example.model.AreaCollectionEntry
import com.example.model.DonationRecord
import com.example.model.LedgerTransaction
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {

    private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Int,
        paint: TextPaint
    ): Float {
        if (text.isBlank()) return y
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height + 4f
    }

    fun exportMemberListPdf(context: Context, members: List<MemberProfile>): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Member Directory Report", "Generated: ${dateFmt.format(Date())}")

        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 10.5f; isAntiAlias = true }
        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }

        canvas.drawText("Total Members: ${members.size}", 40f, y, boldPaint)
        y += 22f

        members.forEachIndexed { idx, m ->
            if (y > pageHeight - 70) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — Member Directory (Cont.)", "Page $pageNum")
            }
            y = drawWrappedText(canvas, "${idx + 1}. ${m.fullName} [${m.membershipNumber}]", 40f, y, 515, boldPaint)
            y = drawWrappedText(canvas, "   Category: ${m.category} | Status: ${m.status} (${m.approvalStatus}) | Blood: ${m.bloodGroup} | Phone: ${m.phone}", 40f, y, 515, bodyPaint)
            y += 6f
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

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 10.5f; isAntiAlias = true }

        canvas.drawText("Verified Income: ₹${String.format(Locale.ENGLISH, "%.2f", totalIncome)}", 40f, y, boldPaint)
        y += 16f
        canvas.drawText("Verified Expenses: ₹${String.format(Locale.ENGLISH, "%.2f", totalExpense)}", 40f, y, boldPaint)
        y += 16f
        canvas.drawText("Net Fund Balance: ₹${String.format(Locale.ENGLISH, "%.2f", netBalance)}", 40f, y, boldPaint)
        y += 24f

        transactions.forEachIndexed { idx, tx ->
            if (y > pageHeight - 70) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — $reportTitle (Cont.)", "Page $pageNum")
            }
            val dateStr = if (tx.dateMillis > 0) dateFmt.format(Date(tx.dateMillis)) else "-"
            y = drawWrappedText(canvas, "${idx + 1}. [${tx.type}] ${tx.referenceNumber} — ₹${tx.amount} (${tx.approvalStatus})", 40f, y, 515, boldPaint)
            y = drawWrappedText(canvas, "   ${tx.category} | $dateStr | ${tx.description}", 40f, y, 515, bodyPaint)
            y += 6f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_finance_report_${System.currentTimeMillis()}.pdf")
    }

    fun exportMonthlyChandaPdf(
        context: Context,
        records: List<MonthlyChandaRecord>,
        reportTitle: String = "Monthly Chanda Report"
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — $reportTitle", "Generated: ${dateFmt.format(Date())}")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 10f; isAntiAlias = true }

        val totalCollected = records.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
        val totalDue = records.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }

        y = drawWrappedText(
            canvas,
            "Records: ${records.size} | Collected: ৳${String.format(Locale.ENGLISH, "%.2f", totalCollected)} | Due: ৳${String.format(Locale.ENGLISH, "%.2f", totalDue)}",
            40f,
            y,
            515,
            boldPaint
        )
        y += 10f

        records.forEachIndexed { idx, r ->
            if (y > pageHeight - 72) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — $reportTitle (Cont.)", "Page $pageNum")
            }
            val monthText = r.monthLabel.ifBlank { r.monthKey }
            val line1 = "${idx + 1}. ${r.memberName} (${r.memberNumber.ifBlank { "Member" }}) — $monthText [৳${String.format(Locale.ENGLISH, "%.2f", r.amount)}]"
            val dateStr = if (r.paidAtMillis > 0L) dateFmt.format(Date(r.paidAtMillis)) else "-"
            val line2 = "   Status: ${r.status} | Paid: ৳${String.format(Locale.ENGLISH, "%.2f", r.paidAmount)} | Method: ${r.paymentMethod.ifBlank { "-" }} | Tx: ${r.transactionId.ifBlank { "-" }} | Date: $dateStr"
            y = drawWrappedText(canvas, line1, 40f, y, 515, boldPaint)
            y = drawWrappedText(canvas, line2, 40f, y, 515, bodyPaint)
            y += 6f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_chanda_${System.currentTimeMillis()}.pdf")
    }

    fun exportChandaReceiptPdf(context: Context, record: MonthlyChandaRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 500, 1).create())
        val canvas = page.canvas
        val rcpNo = record.receiptNumber.ifBlank { record.id.take(10) }
        var y = drawHeader(canvas, "Om Shiva Samity — Monthly Chanda Receipt", "Receipt No: $rcpNo")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 11f; isAntiAlias = true }

        val paidVal = if (record.paidAmount > 0) record.paidAmount else record.amount
        val dateStr = if (record.paidAtMillis > 0L) dateFmt.format(Date(record.paidAtMillis)) else dateFmt.format(Date())
        val lines = listOf(
            "Member: ${record.memberName} (${record.memberNumber})",
            "Month: ${record.monthLabel.ifBlank { record.monthKey }} — Amount Paid: ৳${String.format(Locale.ENGLISH, "%.2f", paidVal)}",
            "Status: ${record.status}",
            "Payment Method: ${record.paymentMethod.ifBlank { "CASH" }}",
            "Transaction ID: ${record.transactionId.ifBlank { "-" }}",
            "Phone: ${record.memberPhone.ifBlank { "-" }}",
            "Date: $dateStr",
            "Notes: ${record.notes.ifBlank { "-" }}"
        )
        lines.forEachIndexed { idx, line ->
            y = drawWrappedText(canvas, line, 40f, y, 515, if (idx <= 1) boldPaint else bodyPaint)
            y += 6f
        }
        y += 14f
        drawWrappedText(canvas, "Thank you for your monthly Samity contribution to Om Shiva.", 40f, y, 515, bodyPaint)
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_chanda_receipt_$rcpNo.pdf")
    }

    fun exportAreaCollectionsPdf(
        context: Context,
        campaigns: List<AreaCampaign>,
        entries: List<AreaCollectionEntry>
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Area Chanda Collection Report", "Generated: ${dateFmt.format(Date())}")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 10f; isAntiAlias = true }
        val campaignMap = campaigns.associateBy { it.id }

        y = drawWrappedText(
            canvas,
            "Campaigns: ${campaigns.size} | Total Entries: ${entries.size} | Total Collected: ৳${String.format(Locale.ENGLISH, "%.2f", entries.sumOf { it.amount })}",
            40f,
            y,
            515,
            boldPaint
        )
        y += 8f

        campaigns.forEach { c ->
            if (y > pageHeight - 70) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — Area Collection (Cont.)", "Page $pageNum")
            }
            y = drawWrappedText(
                canvas,
                "Area: ${c.areaName} (${c.campaignTitle}) — Target: ৳${c.targetAmount} | Collected: ৳${c.collectedAmount} (${c.entryCount} entries)",
                40f,
                y,
                515,
                bodyPaint
            )
        }
        y += 10f

        entries.forEachIndexed { idx, e ->
            if (y > pageHeight - 72) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — Area Collection Entries (Cont.)", "Page $pageNum")
            }
            val area = e.areaName.ifBlank { campaignMap[e.campaignId]?.areaName.orEmpty() }
            val dateStr = if (e.dateMillis > 0L) dateFmt.format(Date(e.dateMillis)) else "-"
            y = drawWrappedText(
                canvas,
                "${idx + 1}. ${e.donorName} [$area] — ৳${String.format(Locale.ENGLISH, "%.2f", e.amount)} (${e.paymentMethod})",
                40f,
                y,
                515,
                boldPaint
            )
            y = drawWrappedText(
                canvas,
                "   House/Shop: ${e.houseOrShop.ifBlank { "-" }} | Phone: ${e.phone.ifBlank { "-" }} | Receipt: ${e.receiptNumber} | By: ${e.collectedByName} | $dateStr",
                40f,
                y,
                515,
                bodyPaint
            )
            y += 6f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_area_collection_${System.currentTimeMillis()}.pdf")
    }

    fun exportDonationReceiptPdf(context: Context, donation: DonationRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 500, 1).create())
        val canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Official Donation Receipt", "Receipt No: ${donation.receiptNumber}")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 11.5f; isAntiAlias = true }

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
            y = drawWrappedText(canvas, line, 40f, y, 515, if (idx <= 1) boldPaint else bodyPaint)
            y += 6f
        }
        y += 14f
        drawWrappedText(canvas, "Thank you for supporting Om Shiva religious & social welfare initiatives.", 40f, y, 515, bodyPaint)
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_receipt_${donation.receiptNumber}.pdf")
    }

    fun exportMembershipCardPdf(context: Context, member: MemberProfile): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 420, 1).create())
        val canvas = page.canvas
        var y = drawHeader(canvas, "Om Shiva — Digital Membership Card", "Membership No: ${member.membershipNumber}")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 11f; isAntiAlias = true }

        y = drawWrappedText(canvas, member.fullName, 40f, y, 515, boldPaint); y += 4f
        y = drawWrappedText(canvas, "Member ID: ${member.id}", 40f, y, 515, bodyPaint); y += 2f
        y = drawWrappedText(canvas, "Category: ${member.category} | Status: ${member.status} (${member.approvalStatus})", 40f, y, 515, bodyPaint); y += 2f
        y = drawWrappedText(canvas, "Blood Group: ${member.bloodGroup} | Joining: ${member.joiningDate}", 40f, y, 515, bodyPaint); y += 12f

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

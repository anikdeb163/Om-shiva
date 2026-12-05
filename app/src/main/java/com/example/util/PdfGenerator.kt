package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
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
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import java.io.File
import java.io.FileInputStream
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

        val totalCollected = records.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
        val totalDue = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
        val totalFines = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }

        y = drawWrappedText(
            canvas,
            "Records: ${records.size} | Collected: ৳${String.format(Locale.ENGLISH, "%.2f", totalCollected)} | Due: ৳${String.format(Locale.ENGLISH, "%.2f", totalDue)} | Fines: ৳${String.format(Locale.ENGLISH, "%.2f", totalFines)}",
            40f,
            y,
            515,
            boldPaint
        )
        y += 10f

        records.forEachIndexed { idx, r ->
            if (y > pageHeight - 80) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, "Om Shiva — $reportTitle (Cont.)", "Page $pageNum")
            }
            val monthText = r.monthLabel.ifBlank { r.monthKey }
            val fine = r.effectiveFine()
            val line1 = "${idx + 1}. ${r.memberName} (${r.memberNumber.ifBlank { "Member" }}) — $monthText [Base: ৳${String.format(Locale.ENGLISH, "%.2f", r.amount)} | Fine: ৳${String.format(Locale.ENGLISH, "%.2f", fine)} | Payable: ৳${String.format(Locale.ENGLISH, "%.2f", r.totalPayable())}]"
            val dateStr = if (r.paidAtMillis > 0L) dateFmt.format(Date(r.paidAtMillis)) else "-"
            val rejectPart = if (r.rejectionReason.isNotBlank()) " | Reject: ${r.rejectionReason}" else ""
            val line2 = "   Status: ${r.status} | Paid: ৳${String.format(Locale.ENGLISH, "%.2f", r.paidAmount)} | Method: ${r.paymentMethod.ifBlank { "-" }} | Tx: ${r.transactionId.ifBlank { "-" }} | Receipt: ${r.receiptNumber.ifBlank { "-" }} | Date: $dateStr$rejectPart"
            y = drawWrappedText(canvas, line1, 40f, y, 515, boldPaint)
            y = drawWrappedText(canvas, line2, 40f, y, 515, bodyPaint)
            y += 6f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_chanda_${System.currentTimeMillis()}.pdf")
    }

    fun exportChandaReceiptPdf(context: Context, record: MonthlyChandaRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 520, 1).create())
        val canvas = page.canvas
        val rcpNo = record.receiptNumber.ifBlank { record.id.take(10) }
        var y = drawHeader(canvas, "Om Shiva Samity — Monthly Chanda Receipt", "Receipt No: $rcpNo")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 11f; isAntiAlias = true }

        val paidVal = record.collectedAmount()
        val fineVal = record.effectiveFine()
        val dateStr = if (record.paidAtMillis > 0L) dateFmt.format(Date(record.paidAtMillis)) else dateFmt.format(Date())
        val lines = listOf(
            "Member: ${record.memberName} (${record.memberNumber})",
            "Month: ${record.monthLabel.ifBlank { record.monthKey }} — Total Paid: ৳${String.format(Locale.ENGLISH, "%.2f", paidVal)}",
            "Base Amount: ৳${String.format(Locale.ENGLISH, "%.2f", record.amount)} | Fine: ৳${String.format(Locale.ENGLISH, "%.2f", fineVal)}${if (record.fineWaived) " (Waived)" else ""}",
            "Status: ${record.status}",
            "Payment Method: ${record.paymentMethod.ifBlank { "BKASH" }}",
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

        val paidContributors = entries.count { it.amount > 0.0 }
        val zeroEntries = entries.count { it.amount == 0.0 }
        y = drawWrappedText(
            canvas,
            "Campaigns: ${campaigns.size} | Entries: ${entries.size} (Paid: $paidContributors, Zero: $zeroEntries) | Total Collected: ৳${String.format(Locale.ENGLISH, "%.2f", entries.sumOf { it.amount })}",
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

    /**
     * Generates a print-ready A4 PDF sheet containing both Front and Back sides of the
     * Digital Member ID Card at exact physical Bangladesh NID CR80 dimensions (85.6mm x 54mm = 243pt x 153pt).
     */
    fun exportMembershipCardPdf(context: Context, member: MemberProfile): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas

        var y = drawHeader(
            canvas,
            "Om Shiva Samity — Smart NID Member Card",
            "CR80 Standard Print Size (85.6mm × 54mm) • ID: ${member.membershipNumber}"
        )

        val sectionPaint = TextPaint().apply {
            color = Color.parseColor("#132D61")
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val helperPaint = TextPaint().apply {
            color = Color.DKGRAY
            textSize = 9.5f
            isAntiAlias = true
        }
        canvas.drawText(
            "ACTUAL PRINT SIZE (CR80: 85.6mm × 54mm) — Front & Back Side-by-Side",
            44f,
            y,
            sectionPaint
        )
        y += 14f

        val cardW = 243f // 85.6mm at 72 dpi
        val cardH = 153f // 54.0mm at 72 dpi
        val frontLeft = 44f
        val backLeft = frontLeft + cardW + 20f
        val topY = y + 8f

        val photoBitmap = ImageEncodingUtils.decodeDataUriAndroidBitmap(member.photoUrl)
        val qrBitmap = run {
            val payload = QrCodeUtils.buildMemberQrPayload(member.id, member.membershipNumber, member.qrToken)
            QrCodeUtils.generateQrBitmap(payload, 260)
        }

        // Draw dashed cutting guides
        val cutPaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
            isAntiAlias = true
        }
        canvas.drawRect(frontLeft - 3f, topY - 3f, frontLeft + cardW + 3f, topY + cardH + 3f, cutPaint)
        canvas.drawRect(backLeft - 3f, topY - 3f, backLeft + cardW + 3f, topY + cardH + 3f, cutPaint)

        // Draw Front & Back at exact 1:1 NID CR80 dimensions
        drawNidCardFront(canvas, member, photoBitmap, frontLeft, topY, cardW, cardH)
        drawNidCardBack(canvas, member, qrBitmap, backLeft, topY, cardW, cardH)

        canvas.drawText("FRONT SIDE (সামনের অংশ)", frontLeft, topY + cardH + 16f, helperPaint)
        canvas.drawText("BACK SIDE (পিছনের অংশ ও QR)", backLeft, topY + cardH + 16f, helperPaint)

        // Draw a 1.5x enlarged reference copy lower on the A4 sheet for easy visual inspection
        val refTop = topY + cardH + 46f
        canvas.drawText("ENLARGED VERIFICATION PREVIEW (1.5x)", 44f, refTop, sectionPaint)
        val scale = 1.5f
        canvas.save()
        canvas.translate(44f, refTop + 14f)
        canvas.scale(scale, scale)
        drawNidCardFront(canvas, member, photoBitmap, 0f, 0f, cardW, cardH)
        canvas.restore()

        canvas.save()
        canvas.translate(44f, refTop + 14f + (cardH * scale) + 18f)
        canvas.scale(scale, scale)
        drawNidCardBack(canvas, member, qrBitmap, 0f, 0f, cardW, cardH)
        canvas.restore()

        if (photoBitmap != null && !photoBitmap.isRecycled) {
            photoBitmap.recycle()
        }
        if (!qrBitmap.isRecycled) {
            qrBitmap.recycle()
        }

        doc.finishPage(page)
        savePdfFile(context, doc, "om_shiva_nid_card_${member.membershipNumber.ifBlank { member.id }}.pdf")
    }

    private fun drawNidCardFront(
        canvas: Canvas,
        member: MemberProfile,
        photoBitmap: Bitmap?,
        left: Float,
        top: Float,
        w: Float,
        h: Float
    ) {
        val rect = RectF(left, top, left + w, top + h)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFDF7") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C2820A")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(rect, 8f, 8f, bgPaint)

        // Header band
        val headerRect = RectF(left, top, left + w, top + 34f)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#132D61") }
        canvas.save()
        val clipPath = android.graphics.Path().apply { addRoundRect(rect, 8f, 8f, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clipPath)
        canvas.drawRect(headerRect, headerPaint)
        canvas.drawRect(left, top + 34f, left + w, top + 37.5f, Paint().apply { color = Color.parseColor("#D9531E") })

        val orgTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFF0C4")
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val orgSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 6.8f
        }
        canvas.drawText("ওম শিব সমিতি • OM SHIVA SAMITY", left + 10f, top + 14.5f, orgTitlePaint)
        canvas.drawText("সদস্য পরিচয়পত্র / MEMBER IDENTITY CARD", left + 10f, top + 25.5f, orgSubPaint)

        // Status badge on header right
        val badgeText = if (member.approvalStatus == "APPROVED") member.status else member.approvalStatus
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (badgeText == "ACTIVE") Color.parseColor("#15803D") else Color.parseColor("#B45309")
        }
        canvas.drawRoundRect(RectF(left + w - 52f, top + 8f, left + w - 8f, top + 24f), 6f, 6f, badgeBg)
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 6.5f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(badgeText.take(8), left + w - 30f, top + 18.2f, badgeTextPaint)

        // Photo frame (left side, NID style)
        val photoLeft = left + 10f
        val photoTop = top + 45f
        val photoW = 50f
        val photoH = 62f
        val photoRect = RectF(photoLeft, photoTop, photoLeft + photoW, photoTop + photoH)
        canvas.drawRect(photoRect, Paint().apply { color = Color.parseColor("#F1E7D2") })
        if (photoBitmap != null) {
            drawBitmapCenterCrop(canvas, photoBitmap, photoRect)
        } else {
            val phPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#132D61")
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val initial = member.fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "O"
            canvas.drawText(initial, photoRect.centerX(), photoRect.centerY() + 6f, phPaint)
        }
        canvas.drawRect(photoRect, Paint().apply {
            color = Color.parseColor("#C2820A")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })

        // Blood group pill under photo
        val bgPill = RectF(photoLeft, photoTop + photoH + 5f, photoLeft + photoW, photoTop + photoH + 20f)
        canvas.drawRoundRect(bgPill, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B91C1C") })
        canvas.drawText(
            "Blood: ${member.bloodGroup.ifBlank { "O+" }}",
            bgPill.centerX(),
            bgPill.centerY() + 2.5f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
        )

        // Right column NID details
        val infoX = photoLeft + photoW + 10f
        val infoMaxW = (left + w - infoX - 8f).toInt().coerceAtLeast(80)
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 6.2f
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val idNoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 7.4f
        }

        var ty = top + 46f
        canvas.drawText("Name / নাম:", infoX, ty + 6f, labelPaint)
        ty = drawWrappedText(canvas, member.fullName.ifBlank { "Om Shiva Member" }, infoX, ty + 8f, infoMaxW, namePaint) + 2f

        canvas.drawText("Membership ID No:", infoX, ty + 5f, labelPaint)
        canvas.drawText(member.membershipNumber.ifBlank { "OS-PENDING" }, infoX, ty + 14f, idNoPaint)
        ty += 19f

        canvas.drawText("Category: ${member.category}", infoX, ty + 6f, valPaint)
        ty += 10f
        canvas.drawText("Joined: ${member.joiningDate.ifBlank { "-" }}", infoX, ty + 6f, valPaint)
        ty += 10f
        canvas.drawText("Phone: ${member.phone.ifBlank { "-" }}", infoX, ty + 6f, valPaint)

        // Footer strip
        canvas.drawRect(left, top + h - 14f, left + w, top + h, Paint().apply { color = Color.parseColor("#FFF4E3") })
        canvas.drawText(
            "Digital Samity Identity • Authorized by Om Shiva Committee",
            left + 10f,
            top + h - 4.5f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#92400E"); textSize = 6f }
        )

        canvas.restore()
        canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
    }

    private fun drawNidCardBack(
        canvas: Canvas,
        member: MemberProfile,
        qrBitmap: Bitmap,
        left: Float,
        top: Float,
        w: Float,
        h: Float
    ) {
        val rect = RectF(left, top, left + w, top + h)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFDF7") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C2820A")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(rect, 8f, 8f, bgPaint)

        canvas.save()
        val clipPath = android.graphics.Path().apply { addRoundRect(rect, 8f, 8f, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // Security strip header
        canvas.drawRect(left, top, left + w, top + 24f, Paint().apply { color = Color.parseColor("#132D61") })
        canvas.drawRect(left, top + 24f, left + w, top + 27f, Paint().apply { color = Color.parseColor("#C2820A") })
        canvas.drawText(
            "VERIFICATION & EMERGENCY DETAILS",
            left + 10f,
            top + 15.5f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFF0C4")
                textSize = 7.8f
                typeface = Typeface.DEFAULT_BOLD
            }
        )

        // QR Code box on right
        val qrSize = 78f
        val qrLeft = left + w - qrSize - 12f
        val qrTop = top + 36f
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        canvas.drawRoundRect(
            RectF(qrLeft - 3f, qrTop - 3f, qrLeft + qrSize + 3f, qrTop + qrSize + 3f),
            4f,
            4f,
            Paint().apply { color = Color.WHITE }
        )
        canvas.drawRoundRect(
            RectF(qrLeft - 3f, qrTop - 3f, qrLeft + qrSize + 3f, qrTop + qrSize + 3f),
            4f,
            4f,
            Paint().apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 0.8f }
        )
        canvas.drawBitmap(qrBitmap, null, qrRect, null)
        canvas.drawText(
            "SCAN TO VERIFY",
            qrRect.centerX(),
            qrTop + qrSize + 12f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#132D61")
                textSize = 6.2f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
        )

        // Left details
        val infoX = left + 10f
        val infoW = (qrLeft - infoX - 10f).toInt().coerceAtLeast(80)
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 6.2f
        }
        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 7.2f
        }
        var ty = top + 36f
        canvas.drawText("Present Address:", infoX, ty + 6f, labelPaint)
        ty = drawWrappedText(canvas, member.presentAddress.ifBlank { "Om Shiva Samity Area" }, infoX, ty + 8f, infoW, valPaint) + 3f

        canvas.drawText("Occupation:", infoX, ty + 5f, labelPaint)
        ty = drawWrappedText(canvas, member.occupation.ifBlank { "-" }, infoX, ty + 7f, infoW, valPaint) + 3f

        canvas.drawText("Emergency Contact:", infoX, ty + 5f, labelPaint)
        drawWrappedText(canvas, member.emergencyContact.ifBlank { member.phone.ifBlank { "-" } }, infoX, ty + 7f, infoW, valPaint)

        // Bottom notice strip
        canvas.drawRect(left, top + h - 20f, left + w, top + h, Paint().apply { color = Color.parseColor("#FFF4E3") })
        canvas.drawText(
            "This card is the property of Om Shiva Samity. Valid ID: ${member.membershipNumber.ifBlank { "-" }}",
            left + 10f,
            top + h - 7f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#78350F"); textSize = 6f }
        )

        canvas.restore()
        canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
    }

    private fun drawBitmapCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val srcRatio = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (bitmap.height * dstRatio).toInt().coerceAtLeast(1)
            val dx = (bitmap.width - newW) / 2
            Rect(dx, 0, dx + newW, bitmap.height)
        } else {
            val newH = (bitmap.width / dstRatio).toInt().coerceAtLeast(1)
            val dy = (bitmap.height - newH) / 2
            Rect(0, dy, bitmap.width, dy + newH)
        }
        canvas.drawBitmap(bitmap, srcRect, dst, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    fun printMembershipCard(context: Context, member: MemberProfile): Result<Unit> = runCatching {
        val pdfFile = exportMembershipCardPdf(context, member).getOrThrow()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Printing service is not available on this device.")
        val jobName = "Om Shiva ID Card - ${member.membershipNumber.ifBlank { member.fullName }}"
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
                    .setPageCount(1)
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
                    callback.onWriteFailed(e.localizedMessage ?: "Failed to write print output")
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(jobName, adapter, attrs)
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

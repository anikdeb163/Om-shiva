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
import com.example.model.FinanceExpense
import com.example.model.FinanceIncome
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

    private data class PdfTableColumn(
        val title: String,
        val width: Float,
        val align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    )

    private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    private val shortDateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    private fun toBnDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            if (ch in '0'..'9') append(bnDigits[ch - '0']) else append(ch)
        }
    }

    private fun formatBnTaka(amount: Double): String {
        val num = if (kotlin.math.abs(amount - amount.toLong().toDouble()) < 0.005) {
            String.format(Locale.ENGLISH, "%,d", amount.toLong())
        } else {
            String.format(Locale.ENGLISH, "%,.2f", amount)
        }
        return "৳ ${toBnDigits(num)}"
    }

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
        var y = drawHeader(canvas, "Shiva Sangha — Member Directory Report", "Generated: ${dateFmt.format(Date())}")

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
                y = drawHeader(canvas, "Shiva Sangha — Member Directory (Cont.)", "Page $pageNum")
            }
            y = drawWrappedText(canvas, "${idx + 1}. ${m.fullName} [${m.membershipNumber}]", 40f, y, 515, boldPaint)
            y = drawWrappedText(canvas, "   Category: ${m.category} | Status: ${m.status} (${m.approvalStatus}) | Blood: ${m.bloodGroup} | Phone: ${m.phone}", 40f, y, 515, bodyPaint)
            y += 6f
        }
        doc.finishPage(page)
        savePdfFile(context, doc, "shiva_sangha_members_${System.currentTimeMillis()}.pdf")
    }

    fun exportFinancialReportPdf(
        context: Context,
        reportTitle: String,
        totalIncome: Double,
        totalExpense: Double,
        netBalance: Double,
        transactions: List<LedgerTransaction>
    ): Result<File> = runCatching {
        val columns = listOf(
            PdfTableColumn("নং", 34f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("ধরন / খাত", 112f),
            PdfTableColumn("বিবরণ ও রেফারেন্স", 172f),
            PdfTableColumn("তারিখ", 68f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("অবস্থা", 57f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("টাকা (৳)", 80f, Layout.Alignment.ALIGN_OPPOSITE)
        )
        val rows = transactions.mapIndexed { idx, tx ->
            val dateStr = if (tx.dateMillis > 0L) shortDateFmt.format(Date(tx.dateMillis)) else "-"
            val typeLabel = if (tx.type == "INCOME") "আয়" else "ব্যয়"
            val descText = listOfNotNull(
                tx.description.takeIf { it.isNotBlank() },
                tx.referenceNumber.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            listOf(
                toBnDigits((idx + 1).toString().padStart(2, '0')),
                "$typeLabel • ${tx.category.replace('_', ' ')}",
                descText.ifBlank { "-" },
                dateStr,
                tx.approvalStatus,
                formatBnTaka(tx.amount)
            )
        }
        val summaryLines = listOf(
            "মোট যাচাইকৃত আয়: ${formatBnTaka(totalIncome)}   |   মোট যাচাইকৃত ব্যয়: ${formatBnTaka(totalExpense)}",
            "নিট তহবিল ব্যালেন্স: ${formatBnTaka(netBalance)}   |   মোট লেনদেন: ${toBnDigits(transactions.size.toString())} টি"
        )
        buildGridTableReportPdf(
            context = context,
            headerTitle = "শিব সংঘ — $reportTitle",
            headerSubtitle = "প্রস্তুতকৃত: ${dateFmt.format(Date())}",
            summaryLines = summaryLines,
            columns = columns,
            rows = rows,
            totalRow = listOf("", "সর্বমোট নিট ব্যালেন্স", "", "", "", formatBnTaka(netBalance)),
            filePrefix = "shiva_sangha_finance_report"
        )
    }

    fun exportIncomeStatementPdf(
        context: Context,
        incomes: List<FinanceIncome>,
        reportTitle: String = "আয় খাত মিনি স্টেটমেন্ট"
    ): Result<File> = runCatching {
        val columns = listOf(
            PdfTableColumn("নং", 34f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("আয়ের খাত ও বিবরণ", 185f),
            PdfTableColumn("প্রদানকারী / মাধ্যম", 104f),
            PdfTableColumn("তারিখ", 68f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("অবস্থা", 57f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("টাকা (৳)", 75f, Layout.Alignment.ALIGN_OPPOSITE)
        )
        val approvedSum = incomes.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
        val pendingSum = incomes.filter { it.approvalStatus == "PENDING" }.sumOf { it.amount }
        val rows = incomes.mapIndexed { idx, inc ->
            val dateStr = if (inc.dateMillis > 0L) shortDateFmt.format(Date(inc.dateMillis)) else "-"
            val descPart = listOfNotNull(
                inc.category.replace('_', ' '),
                inc.description.takeIf { it.isNotBlank() },
                inc.referenceNumber.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            val methodPart = listOfNotNull(
                inc.memberName.takeIf { it.isNotBlank() },
                inc.paymentMethod.ifBlank { "CASH" },
                inc.transactionId.takeIf { it.isNotBlank() }?.let { "Tx: $it" }
            ).joinToString("\n")
            listOf(
                toBnDigits((idx + 1).toString().padStart(2, '0')),
                descPart,
                methodPart.ifBlank { "-" },
                dateStr,
                inc.approvalStatus,
                formatBnTaka(inc.amount)
            )
        }
        buildGridTableReportPdf(
            context = context,
            headerTitle = "শিব সংঘ — $reportTitle",
            headerSubtitle = "তারিখ: ${shortDateFmt.format(Date())} • মোট এন্ট্রি: ${toBnDigits(incomes.size.toString())} টি",
            summaryLines = listOf(
                "অনুমোদিত মোট আয়: ${formatBnTaka(approvedSum)}   |   যাচাই অপেক্ষমাণ: ${formatBnTaka(pendingSum)}"
            ),
            columns = columns,
            rows = rows,
            totalRow = listOf("", "মোট অনুমোদিত আয়", "", "", "", formatBnTaka(approvedSum)),
            filePrefix = "shiva_sangha_income_mini_statement"
        )
    }

    fun exportExpenseStatementPdf(
        context: Context,
        expenses: List<FinanceExpense>,
        reportTitle: String = "ব্যয় খাত মিনি স্টেটমেন্ট"
    ): Result<File> = runCatching {
        val columns = listOf(
            PdfTableColumn("নং", 34f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("ব্যয়ের খাত ও বিবরণ", 215f),
            PdfTableColumn("রেফারেন্স / তহবিল", 74f),
            PdfTableColumn("তারিখ", 68f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("অবস্থা", 57f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("টাকা (৳)", 75f, Layout.Alignment.ALIGN_OPPOSITE)
        )
        val approvedSum = expenses.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
        val pendingSum = expenses.filter { it.approvalStatus == "PENDING" }.sumOf { it.amount }
        val rows = expenses.mapIndexed { idx, exp ->
            val dateStr = if (exp.dateMillis > 0L) shortDateFmt.format(Date(exp.dateMillis)) else "-"
            val descPart = listOfNotNull(
                exp.category.replace('_', ' '),
                exp.description.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            val refPart = listOfNotNull(
                exp.referenceNumber.takeIf { it.isNotBlank() },
                exp.fundId.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            listOf(
                toBnDigits((idx + 1).toString().padStart(2, '0')),
                descPart,
                refPart.ifBlank { "-" },
                dateStr,
                exp.approvalStatus,
                formatBnTaka(exp.amount)
            )
        }
        buildGridTableReportPdf(
            context = context,
            headerTitle = "শিব সংঘ — $reportTitle",
            headerSubtitle = "তারিখ: ${shortDateFmt.format(Date())} • মোট এন্ট্রি: ${toBnDigits(expenses.size.toString())} টি",
            summaryLines = listOf(
                "অনুমোদিত মোট ব্যয়: ${formatBnTaka(approvedSum)}   |   যাচাই অপেক্ষমাণ: ${formatBnTaka(pendingSum)}"
            ),
            columns = columns,
            rows = rows,
            totalRow = listOf("", "মোট অনুমোদিত ব্যয়", "", "", "", formatBnTaka(approvedSum)),
            filePrefix = "shiva_sangha_expense_mini_statement"
        )
    }

    fun exportMonthlyChandaPdf(
        context: Context,
        records: List<MonthlyChandaRecord>,
        reportTitle: String = "মাসিক চাঁদা মিনি স্টেটমেন্ট"
    ): Result<File> = runCatching {
        val totalCollected = records.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
        val totalDue = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
        val totalFines = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }

        val columns = listOf(
            PdfTableColumn("নং", 32f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("সদস্যের নাম ও আইডি", 160f),
            PdfTableColumn("মাস", 86f),
            PdfTableColumn("মাধ্যম / TxID", 92f),
            PdfTableColumn("অবস্থা", 68f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("টাকা (৳)", 85f, Layout.Alignment.ALIGN_OPPOSITE)
        )
        val rows = records.mapIndexed { idx, r ->
            val fine = r.effectiveFine()
            val amtDisplay = if (r.isPaidStatus()) {
                formatBnTaka(r.collectedAmount())
            } else if (fine > 0.0) {
                "${formatBnTaka(r.totalPayable())}\n(জরিমানা ${formatBnTaka(fine)})"
            } else {
                formatBnTaka(r.totalPayable())
            }
            val memberPart = listOfNotNull(
                r.memberName.ifBlank { "Member" },
                r.memberNumber.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            val methodPart = listOfNotNull(
                r.paymentMethod.takeIf { it.isNotBlank() },
                r.transactionId.takeIf { it.isNotBlank() }?.let { "Tx: $it" },
                r.receiptNumber.takeIf { it.isNotBlank() }
            ).joinToString("\n").ifBlank { "-" }
            listOf(
                toBnDigits((idx + 1).toString().padStart(2, '0')),
                memberPart,
                r.monthLabel.ifBlank { r.monthKey },
                methodPart,
                r.status,
                amtDisplay
            )
        }
        buildGridTableReportPdf(
            context = context,
            headerTitle = "শিব সংঘ — $reportTitle",
            headerSubtitle = "তারিখ: ${shortDateFmt.format(Date())} • মোট কিস্তি: ${toBnDigits(records.size.toString())} টি",
            summaryLines = listOf(
                "মোট পরিশোধিত: ${formatBnTaka(totalCollected)}   |   মোট বকেয়া: ${formatBnTaka(totalDue)}   |   জরিমানা: ${formatBnTaka(totalFines)}"
            ),
            columns = columns,
            rows = rows,
            totalRow = listOf("", "সর্বমোট আদায়", "", "", "", formatBnTaka(totalCollected)),
            filePrefix = "shiva_sangha_chanda_mini_statement"
        )
    }

    fun exportChandaReceiptPdf(context: Context, record: MonthlyChandaRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 520, 1).create())
        val canvas = page.canvas
        val rcpNo = record.receiptNumber.ifBlank { record.id.take(10) }
        var y = drawHeader(canvas, "Shiva Sangha — Monthly Chanda Receipt", "Receipt No: $rcpNo")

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
        drawSignatureFooter(canvas, 595f, 520f)
        doc.finishPage(page)
        savePdfFile(context, doc, "shiva_sangha_chanda_receipt_$rcpNo.pdf")
    }

    fun exportAreaCollectionsPdf(
        context: Context,
        campaigns: List<AreaCampaign>,
        entries: List<AreaCollectionEntry>,
        activeAreaLabel: String = "সকল এলাকা",
        activeOccasionLabel: String = "সকল অনুষ্ঠান"
    ): Result<File> = runCatching {
        val campaignMap = campaigns.associateBy { it.id }
        val paidContributors = entries.count { it.amount > 0.0 }
        val zeroEntries = entries.count { it.amount == 0.0 }
        val totalAmount = entries.sumOf { it.amount }

        val columns = listOf(
            PdfTableColumn("নং", 36f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("দাতার নাম ও বিবরণ", 197f),
            PdfTableColumn("এলাকা / মাধ্যম", 122f),
            PdfTableColumn("তারিখ", 78f, Layout.Alignment.ALIGN_CENTER),
            PdfTableColumn("টাকা (৳)", 90f, Layout.Alignment.ALIGN_OPPOSITE)
        )
        val rows = entries.mapIndexed { idx, e ->
            val area = e.areaName.ifBlank { campaignMap[e.campaignId]?.areaName.orEmpty() }
            val dateStr = if (e.dateMillis > 0L) shortDateFmt.format(Date(e.dateMillis)) else "-"
            val donorDetails = listOfNotNull(
                e.donorName,
                e.houseOrShop.takeIf { it.isNotBlank() },
                e.phone.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            val areaMethod = listOfNotNull(
                area.takeIf { it.isNotBlank() },
                e.paymentMethod.takeIf { it.isNotBlank() }?.let { "মাধ্যম: $it" }
            ).joinToString("\n").ifBlank { "-" }
            listOf(
                toBnDigits((idx + 1).toString().padStart(2, '0')),
                donorDetails,
                areaMethod,
                dateStr,
                formatBnTaka(e.amount)
            )
        }
        buildGridTableReportPdf(
            context = context,
            headerTitle = "শিব সংঘ — এলাকার চাঁদা আদায় খাতা",
            headerSubtitle = "এলাকা: $activeAreaLabel • উপলক্ষ্য: $activeOccasionLabel • তারিখ: ${shortDateFmt.format(Date())}",
            summaryLines = listOf(
                "মোট ক্রমিক: ${toBnDigits(entries.size.toString())} জন (প্রদানকারী: ${toBnDigits(paidContributors.toString())}, ০ টাকা: ${toBnDigits(zeroEntries.toString())})",
                "সর্বমোট সংগৃহীত টাকা: ${formatBnTaka(totalAmount)}"
            ),
            columns = columns,
            rows = rows,
            totalRow = listOf("", "সর্বমোট আদায় (${toBnDigits(entries.size.toString())} জন)", "", "", formatBnTaka(totalAmount)),
            filePrefix = "shiva_sangha_area_collection"
        )
    }

    fun exportDonationReceiptPdf(context: Context, donation: DonationRecord): Result<File> = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 520, 1).create())
        val canvas = page.canvas
        var y = drawHeader(canvas, "Shiva Sangha — Official Donation Receipt", "Receipt No: ${donation.receiptNumber}")

        val boldPaint = TextPaint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val bodyPaint = TextPaint().apply { color = Color.DKGRAY; textSize = 11.5f; isAntiAlias = true }

        val donorDisplay = if (donation.anonymous) "Anonymous Devotee" else donation.donorName
        val lines = listOf(
            "Donor Name: $donorDisplay",
            "Amount Received: ৳${String.format(Locale.ENGLISH, "%.2f", donation.amount)}",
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
        drawSignatureFooter(canvas, 595f, 520f)
        doc.finishPage(page)
        savePdfFile(context, doc, "shiva_sangha_receipt_${donation.receiptNumber}.pdf")
    }

    private fun buildGridTableReportPdf(
        context: Context,
        headerTitle: String,
        headerSubtitle: String,
        summaryLines: List<String>,
        columns: List<PdfTableColumn>,
        rows: List<List<String>>,
        totalRow: List<String>?,
        filePrefix: String
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val tableLeft = 36f
        val tableWidth = columns.sumOf { it.width.toDouble() }.toFloat()
        val maxContentY = pageHeight - 92f

        val headerCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val bodyCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.2f
        }
        val boldCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val summaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#451A03")
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = drawHeader(canvas, headerTitle, headerSubtitle)

        if (summaryLines.isNotEmpty()) {
            val boxH = summaryLines.size * 18f + 14f
            val summaryRect = RectF(tableLeft, y - 6f, tableLeft + tableWidth, y - 6f + boxH)
            canvas.drawRoundRect(summaryRect, 8f, 8f, Paint().apply { color = Color.parseColor("#FFF4E3") })
            canvas.drawRoundRect(
                summaryRect,
                8f,
                8f,
                Paint().apply {
                    color = Color.parseColor("#E2B97B")
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
            )
            var sy = y + 2f
            summaryLines.forEach { line ->
                sy = drawWrappedText(canvas, line, tableLeft + 10f, sy, (tableWidth - 20f).toInt(), summaryPaint)
            }
            y = summaryRect.bottom + 12f
        }

        y = drawGridRow(
            canvas = canvas,
            topY = y,
            tableLeft = tableLeft,
            columns = columns,
            cells = columns.map { it.title },
            paint = headerCellPaint,
            bgColor = Color.parseColor("#132D61"),
            borderColor = Color.parseColor("#132D61")
        )

        if (rows.isEmpty()) {
            y = drawGridRow(
                canvas = canvas,
                topY = y,
                tableLeft = tableLeft,
                columns = columns,
                cells = columns.mapIndexed { i, _ -> if (i == 1) "কোনো তথ্য পাওয়া যায়নি" else "-" },
                paint = bodyCellPaint,
                bgColor = Color.WHITE,
                borderColor = Color.parseColor("#CBD5E1")
            )
        } else {
            rows.forEachIndexed { idx, rowCells ->
                val estH = estimateGridRowHeight(columns, rowCells, bodyCellPaint)
                if (y + estH > maxContentY) {
                    drawPageNumberFooter(canvas, pageWidth.toFloat(), pageHeight.toFloat(), pageNum)
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawHeader(canvas, headerTitle, "$headerSubtitle • Page $pageNum")
                    y = drawGridRow(
                        canvas = canvas,
                        topY = y,
                        tableLeft = tableLeft,
                        columns = columns,
                        cells = columns.map { it.title },
                        paint = headerCellPaint,
                        bgColor = Color.parseColor("#132D61"),
                        borderColor = Color.parseColor("#132D61")
                    )
                }
                val rowBg = if (idx % 2 == 1) Color.parseColor("#F8FAFC") else Color.WHITE
                y = drawGridRow(
                    canvas = canvas,
                    topY = y,
                    tableLeft = tableLeft,
                    columns = columns,
                    cells = rowCells,
                    paint = bodyCellPaint,
                    bgColor = rowBg,
                    borderColor = Color.parseColor("#CBD5E1")
                )
            }
        }

        if (totalRow != null) {
            val estTotalH = estimateGridRowHeight(columns, totalRow, boldCellPaint)
            if (y + estTotalH > maxContentY) {
                drawPageNumberFooter(canvas, pageWidth.toFloat(), pageHeight.toFloat(), pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, headerTitle, "$headerSubtitle • Page $pageNum")
            }
            y = drawGridRow(
                canvas = canvas,
                topY = y,
                tableLeft = tableLeft,
                columns = columns,
                cells = totalRow,
                paint = boldCellPaint,
                bgColor = Color.parseColor("#FFF4E3"),
                borderColor = Color.parseColor("#94A3B8")
            )
        }

        if (y > pageHeight - 86f) {
            drawPageNumberFooter(canvas, pageWidth.toFloat(), pageHeight.toFloat(), pageNum)
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            drawHeader(canvas, headerTitle, "$headerSubtitle • Page $pageNum")
        }

        drawSignatureFooter(canvas, pageWidth.toFloat(), pageHeight.toFloat())
        drawPageNumberFooter(canvas, pageWidth.toFloat(), pageHeight.toFloat(), pageNum)
        doc.finishPage(page)
        return savePdfFile(context, doc, "${filePrefix}_${System.currentTimeMillis()}.pdf")
    }

    private fun estimateGridRowHeight(
        columns: List<PdfTableColumn>,
        cells: List<String>,
        paint: TextPaint
    ): Float {
        var maxH = 22f
        columns.forEachIndexed { idx, col ->
            val txt = cells.getOrElse(idx) { "" }.ifBlank { " " }
            val contentW = (col.width - 10f).toInt().coerceAtLeast(16)
            val layout = StaticLayout.Builder.obtain(txt, 0, txt.length, paint, contentW)
                .setAlignment(col.align)
                .setIncludePad(false)
                .build()
            val h = layout.height + 12f
            if (h > maxH) maxH = h
        }
        return maxH
    }

    private fun drawGridRow(
        canvas: Canvas,
        topY: Float,
        tableLeft: Float,
        columns: List<PdfTableColumn>,
        cells: List<String>,
        paint: TextPaint,
        bgColor: Int,
        borderColor: Int
    ): Float {
        val layouts = columns.mapIndexed { idx, col ->
            val txt = cells.getOrElse(idx) { "" }.ifBlank { " " }
            val contentW = (col.width - 10f).toInt().coerceAtLeast(16)
            StaticLayout.Builder.obtain(txt, 0, txt.length, paint, contentW)
                .setAlignment(col.align)
                .setIncludePad(false)
                .build()
        }
        val rowHeight = (layouts.maxOfOrNull { it.height } ?: 12) + 12f
        val totalW = columns.sumOf { it.width.toDouble() }.toFloat()

        canvas.drawRect(tableLeft, topY, tableLeft + totalW, topY + rowHeight, Paint().apply { color = bgColor })
        val strokePaint = Paint().apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRect(tableLeft, topY, tableLeft + totalW, topY + rowHeight, strokePaint)

        var x = tableLeft
        columns.forEachIndexed { idx, col ->
            if (idx > 0) {
                canvas.drawLine(x, topY, x, topY + rowHeight, strokePaint)
            }
            val layout = layouts[idx]
            val textTop = topY + ((rowHeight - layout.height) / 2f).coerceAtLeast(5f)
            canvas.save()
            canvas.translate(x + 5f, textTop)
            layout.draw(canvas)
            canvas.restore()
            x += col.width
        }
        return topY + rowHeight
    }

    private fun drawSignatureFooter(canvas: Canvas, pageWidth: Float, pageHeight: Float) {
        val lineY = pageHeight - 54f
        val linePaint = Paint().apply {
            color = Color.parseColor("#475569")
            strokeWidth = 1f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }

        // Left signature: Collector
        val leftStart = 42f
        val leftEnd = 212f
        val leftMid = (leftStart + leftEnd) / 2f
        canvas.drawLine(leftStart, lineY, leftEnd, lineY, linePaint)
        canvas.drawText("সংগ্রহকারীর স্বাক্ষর", leftMid, lineY + 13f, labelPaint)
        canvas.drawText("(নাম ও তারিখ)", leftMid, lineY + 24f, subPaint)

        // Right signature: President / Treasurer
        val rightStart = pageWidth - 222f
        val rightEnd = pageWidth - 42f
        val rightMid = (rightStart + rightEnd) / 2f
        canvas.drawLine(rightStart, lineY, rightEnd, lineY, linePaint)
        canvas.drawText("সভাপতি / কোষাধ্যক্ষের স্বাক্ষর", rightMid, lineY + 13f, labelPaint)
        canvas.drawText("শিব সংঘ", rightMid, lineY + 24f, subPaint)
    }

    private fun drawPageNumberFooter(canvas: Canvas, pageWidth: Float, pageHeight: Float, pageNum: Int) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "শিব সংঘ • ডিজিটাল হিসাব বিবরণী • পৃষ্ঠা ${toBnDigits(pageNum.toString())}",
            pageWidth / 2f,
            pageHeight - 14f,
            paint
        )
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
            "Shiva Sangha — Smart NID Member Card",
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
        savePdfFile(context, doc, "shiva_sangha_nid_card_${member.membershipNumber.ifBlank { member.id }}.pdf")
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
        canvas.drawText("শিব সংঘ • SHIVA SANGHA", left + 10f, top + 14.5f, orgTitlePaint)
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
        ty = drawWrappedText(canvas, member.fullName.ifBlank { "Shiva Sangha Member" }, infoX, ty + 8f, infoMaxW, namePaint) + 2f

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
            "Digital Samity Identity • Authorized by Shiva Sangha Committee",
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
        ty = drawWrappedText(canvas, member.presentAddress.ifBlank { "Shiva Sangha Area" }, infoX, ty + 8f, infoW, valPaint) + 3f

        canvas.drawText("Occupation:", infoX, ty + 5f, labelPaint)
        ty = drawWrappedText(canvas, member.occupation.ifBlank { "-" }, infoX, ty + 7f, infoW, valPaint) + 3f

        canvas.drawText("Emergency Contact:", infoX, ty + 5f, labelPaint)
        drawWrappedText(canvas, member.emergencyContact.ifBlank { member.phone.ifBlank { "-" } }, infoX, ty + 7f, infoW, valPaint)

        // Bottom notice strip
        canvas.drawRect(left, top + h - 20f, left + w, top + h, Paint().apply { color = Color.parseColor("#FFF4E3") })
        canvas.drawText(
            "This card is the property of Shiva Sangha. Valid ID: ${member.membershipNumber.ifBlank { "-" }}",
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
        val jobName = "Shiva Sangha ID Card - ${member.membershipNumber.ifBlank { member.fullName }}"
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

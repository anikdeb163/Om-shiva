package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.model.AreaCampaign
import com.example.model.AreaCollectionEntry
import com.example.model.MonthlyChandaRecord
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelGenerator {

    private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    fun exportMonthlyChandaExcel(
        context: Context,
        records: List<MonthlyChandaRecord>,
        reportTitle: String = "Shiva Sangha Monthly Chanda Report"
    ): Result<File> = runCatching {
        val headers = listOf(
            "SL",
            "Member No",
            "Member Name",
            "Phone",
            "Month",
            "Base Amount",
            "Fine",
            "Total Payable",
            "Paid Amount",
            "Status",
            "Method",
            "Transaction ID",
            "Receipt No",
            "Rejection Reason",
            "Paid Date",
            "Notes"
        )
        val rows = buildList {
            add(listOf(reportTitle, "Generated: ${dateFmt.format(Date())}", "Total Records: ${records.size}"))
            add(emptyList())
            add(headers)
            records.forEachIndexed { idx, r ->
                val dateStr = if (r.paidAtMillis > 0L) dateFmt.format(Date(r.paidAtMillis)) else "-"
                val fine = r.effectiveFine()
                add(
                    listOf(
                        (idx + 1).toString(),
                        r.memberNumber,
                        r.memberName,
                        r.memberPhone,
                        r.monthLabel.ifBlank { r.monthKey },
                        String.format(Locale.ENGLISH, "%.2f", r.amount),
                        String.format(Locale.ENGLISH, "%.2f", fine),
                        String.format(Locale.ENGLISH, "%.2f", r.totalPayable()),
                        String.format(Locale.ENGLISH, "%.2f", r.paidAmount),
                        r.status,
                        r.paymentMethod,
                        r.transactionId,
                        r.receiptNumber,
                        r.rejectionReason,
                        dateStr,
                        r.notes
                    )
                )
            }
            add(emptyList())
            val totalPaid = records.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
            val totalDue = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
            val totalFines = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }
            add(
                listOf(
                    "Summary",
                    "Total Collected:",
                    String.format(Locale.ENGLISH, "%.2f", totalPaid),
                    "Total Due:",
                    String.format(Locale.ENGLISH, "%.2f", totalDue),
                    "Fines Due:",
                    String.format(Locale.ENGLISH, "%.2f", totalFines)
                )
            )
        }
        writeSimpleXlsx(
            context = context,
            fileName = "shiva_sangha_chanda_${System.currentTimeMillis()}.xlsx",
            sheetName = "Monthly Chanda",
            rows = rows
        )
    }

    fun exportAreaCollectionsExcel(
        context: Context,
        campaigns: List<AreaCampaign>,
        entries: List<AreaCollectionEntry>
    ): Result<File> = runCatching {
        val campaignMap = campaigns.associateBy { it.id }
        val paidContributors = entries.count { it.amount > 0.0 }
        val zeroEntries = entries.count { it.amount == 0.0 }
        val rows = buildList {
            add(listOf("Shiva Sangha — Area Chanda Collection Report", "Generated: ${dateFmt.format(Date())}"))
            add(
                listOf(
                    "Total Campaigns: ${campaigns.size}",
                    "Total Entries: ${entries.size}",
                    "Paid Contributors: $paidContributors",
                    "Zero Entries: $zeroEntries",
                    "Total Collected: ${String.format(Locale.ENGLISH, "%.2f", entries.sumOf { it.amount })}"
                )
            )
            add(emptyList())
            add(
                listOf(
                    "SL",
                    "Area Name",
                    "Campaign Title",
                    "Donor / Contributor",
                    "House / Shop",
                    "Phone",
                    "Amount",
                    "Method",
                    "Receipt No",
                    "Collector",
                    "Date",
                    "Notes"
                )
            )
            entries.forEachIndexed { idx, e ->
                val camp = campaignMap[e.campaignId]
                val area = e.areaName.ifBlank { camp?.areaName.orEmpty() }
                val campTitle = camp?.campaignTitle ?: "-"
                val dateStr = if (e.dateMillis > 0L) dateFmt.format(Date(e.dateMillis)) else "-"
                add(
                    listOf(
                        (idx + 1).toString(),
                        area,
                        campTitle,
                        e.donorName,
                        e.houseOrShop,
                        e.phone,
                        String.format(Locale.ENGLISH, "%.2f", e.amount),
                        e.paymentMethod,
                        e.receiptNumber,
                        e.collectedByName,
                        dateStr,
                        e.notes
                    )
                )
            }
            if (campaigns.isNotEmpty()) {
                add(emptyList())
                add(listOf("Area Campaign Summary", "Area", "Campaign", "Collector", "Target", "Collected", "Entries", "Status"))
                campaigns.forEach { c ->
                    add(
                        listOf(
                            "",
                            c.areaName,
                            c.campaignTitle,
                            c.collectorName,
                            String.format(Locale.ENGLISH, "%.2f", c.targetAmount),
                            String.format(Locale.ENGLISH, "%.2f", c.collectedAmount),
                            c.entryCount.toString(),
                            c.status
                        )
                    )
                }
            }
        }
        writeSimpleXlsx(
            context = context,
            fileName = "shiva_sangha_area_collection_${System.currentTimeMillis()}.xlsx",
            sheetName = "Area Collection",
            rows = rows
        )
    }

    private fun writeSimpleXlsx(
        context: Context,
        fileName: String,
        sheetName: String,
        rows: List<List<String>>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        val safeSheet = xmlEscape(sheetName.take(30).ifBlank { "Sheet1" })

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/workbook.xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="$safeSheet" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>""".toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/styles.xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF153A75"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFF4D6"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>""".toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rowIdx, cells ->
                val rNum = rowIdx + 1
                sb.append("<row r=\"$rNum\">")
                val styleAttr = if (rowIdx == 0 || rowIdx == 2) " s=\"1\"" else ""
                cells.forEachIndexed { colIdx, rawVal ->
                    val ref = "${colName(colIdx)}$rNum"
                    val numeric = rawVal.toDoubleOrNull()
                    if (numeric != null && !rawVal.startsWith("0") && !rawVal.contains("+")) {
                        sb.append("<c r=\"$ref\"$styleAttr><v>$numeric</v></c>")
                    } else {
                        sb.append("<c r=\"$ref\" t=\"inlineStr\"$styleAttr><is><t xml:space=\"preserve\">${xmlEscape(rawVal)}</t></is></c>")
                    }
                }
                sb.append("</row>")
            }
            sb.append("</sheetData></worksheet>")
            zip.write(sb.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return outFile
    }

    private fun colName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun shareExcel(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Excel (.xlsx)"))
    }
}

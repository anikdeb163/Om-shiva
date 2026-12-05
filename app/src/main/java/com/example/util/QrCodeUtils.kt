package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

data class ParsedMemberQr(
    val memberId: String,
    val membershipNumber: String,
    val qrToken: String
)

object QrCodeUtils {
    fun buildMemberQrPayload(memberId: String, membershipNumber: String, qrToken: String): String {
        val safeId = memberId.trim()
        val safeNo = membershipNumber.trim()
        val safeToken = qrToken.trim()
        return "OMSHIVA|MEMBER|$safeId|$safeNo|$safeToken"
    }

    fun parseMemberQrPayload(raw: String): ParsedMemberQr? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val parts = trimmed.split("|")
        if (parts.size >= 4 && parts[0] == "OMSHIVA" && parts[1] == "MEMBER") {
            val memberId = parts.getOrNull(2)?.trim().orEmpty()
            val membershipNumber = parts.getOrNull(3)?.trim().orEmpty()
            val qrToken = parts.getOrNull(4)?.trim().orEmpty()
            if (memberId.isBlank() && membershipNumber.isBlank()) return null
            return ParsedMemberQr(memberId, membershipNumber, qrToken)
        }
        if (trimmed.startsWith("OS-", ignoreCase = true) && trimmed.length >= 5) {
            return ParsedMemberQr(memberId = "", membershipNumber = trimmed.uppercase(), qrToken = "")
        }
        return null
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.parseColor("#132D61") else Color.WHITE)
            }
        }
        return bitmap
    }
}

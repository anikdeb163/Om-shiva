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
        return "OMSHIVA|MEMBER|$memberId|$membershipNumber|$qrToken"
    }

    fun parseMemberQrPayload(raw: String): ParsedMemberQr? {
        val parts = raw.trim().split("|")
        if (parts.size < 5 || parts[0] != "OMSHIVA" || parts[1] != "MEMBER") return null
        val memberId = parts[2]
        val membershipNumber = parts[3]
        val qrToken = parts[4]
        if (memberId.isBlank() || membershipNumber.isBlank()) return null
        return ParsedMemberQr(memberId, membershipNumber, qrToken)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.parseColor("#153A75") else Color.WHITE)
            }
        }
        return bitmap
    }
}

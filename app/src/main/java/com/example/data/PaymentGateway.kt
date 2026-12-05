package com.example.data

import com.example.model.MonthlyChandaRecord
import com.example.model.PaymentSettingsDoc
import com.example.model.totalPayable

/**
 * Payment gateway abstraction for Om Shiva monthly Samity Chanda.
 *
 * Currently configured with [ManualBkashPaymentGateway] (bKash + Bangla QR + Screenshot + Transaction ID).
 * When official bKash Tokenized / Checkout API merchant credentials are ready, implement [PaymentGatewayService]
 * inside [OfficialBkashApiStub] and swap the active provider without modifying UI or ViewModel flows.
 */
data class PaymentSubmissionRequest(
    val record: MonthlyChandaRecord,
    val paymentMethod: String,
    val transactionId: String,
    val paidAmount: Double,
    val screenshotDataUri: String,
    val notes: String,
    val isAdminEntry: Boolean
)

data class PaymentGatewayPreparation(
    val normalizedMethod: String,
    val normalizedTxId: String,
    val uniqueTxClaimKey: String?,
    val effectivePaidAmount: Double,
    val requiresScreenshot: Boolean
)

interface PaymentGatewayService {
    val gatewayId: String
    fun validateAndPrepare(
        request: PaymentSubmissionRequest,
        settings: PaymentSettingsDoc?
    ): Result<PaymentGatewayPreparation>
}

class ManualBkashPaymentGateway : PaymentGatewayService {
    override val gatewayId: String = "MANUAL_BKASH_QR"

    override fun validateAndPrepare(
        request: PaymentSubmissionRequest,
        settings: PaymentSettingsDoc?
    ): Result<PaymentGatewayPreparation> = runCatching {
        val method = request.paymentMethod.trim().uppercase().ifBlank { "BKASH" }
        val allowed = setOf("BKASH", "QR", "CASH")
        require(method in allowed) {
            "শুধুমাত্র bKash, Bangla QR অথবা নগদ (Cash) পেমেন্ট গ্রহণযোগ্য।"
        }

        val expectedPayable = request.record.totalPayable()
        val effectivePaid = if (request.paidAmount > 0.0) request.paidAmount else expectedPayable
        require(effectivePaid > 0.0) { "পেমেন্টের পরিমাণ শূন্যের বেশি হতে হবে।" }

        val cleanTx = request.transactionId.trim().uppercase()
        val isOnline = method != "CASH"
        if (!request.isAdminEntry) {
            require(isOnline) { "সদস্যদের পেমেন্ট bKash বা Bangla QR-এর মাধ্যমে জমা দিতে হবে।" }
            require(cleanTx.length >= 4) { "সঠিক bKash Transaction ID (কমপক্ষে ৪ অক্ষর) প্রদান করুন।" }
            require(request.screenshotDataUri.isNotBlank()) { "পেমেন্টের স্ক্রিনশট আপলোড করা বাধ্যতামূলক।" }
        } else if (isOnline && cleanTx.isNotBlank()) {
            require(cleanTx.length >= 4) { "Transaction ID কমপক্ষে ৪ অক্ষরের হতে হবে।" }
        }

        val txKey = cleanTx
            .takeIf { it.isNotBlank() }
            ?.replace(Regex("[^A-Z0-9_-]"), "")
            ?.take(100)
            ?.takeIf { it.length >= 4 }

        PaymentGatewayPreparation(
            normalizedMethod = method,
            normalizedTxId = cleanTx,
            uniqueTxClaimKey = txKey,
            effectivePaidAmount = effectivePaid,
            requiresScreenshot = !request.isAdminEntry && isOnline
        )
    }
}

/**
 * Future extension point for Official bKash Merchant Tokenized Checkout API (server-assisted).
 * Wire Cloud Function webhook callback -> `/used_transactions/{trxID}` + `/monthly_dues/{dueId}` status `APPROVED`.
 */
@Suppress("unused")
class OfficialBkashApiStub : PaymentGatewayService {
    override val gatewayId: String = "OFFICIAL_BKASH_API_STUB"

    override fun validateAndPrepare(
        request: PaymentSubmissionRequest,
        settings: PaymentSettingsDoc?
    ): Result<PaymentGatewayPreparation> {
        return Result.failure(
            UnsupportedOperationException("Official bKash Merchant API integration requires backend merchant credentials.")
        )
    }
}

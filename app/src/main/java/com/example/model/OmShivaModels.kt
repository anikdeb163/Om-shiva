package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OrgRole(val code: String, val titleEn: String, val titleBn: String, val rank: Int) {
    SUPER_ADMIN("SUPER_ADMIN", "Super Admin", "সুপার অ্যাডমিন", 1),
    PRESIDENT("PRESIDENT", "President", "সভাপতি", 2),
    GENERAL_SECRETARY("GENERAL_SECRETARY", "General Secretary", "সাধারণ সম্পাদক", 3),
    TREASURER("TREASURER", "Treasurer", "কোষাধ্যক্ষ", 4),
    VICE_PRESIDENT("VICE_PRESIDENT", "Vice President", "সহ-সভাপতি", 5),
    ASSISTANT_SECRETARY("ASSISTANT_SECRETARY", "Assistant Secretary", "সহ-সম্পাদক", 6),
    COMMITTEE_MEMBER("COMMITTEE_MEMBER", "Committee Member", "কমিটি সদস্য", 7),
    SERVICE_COORDINATOR("SERVICE_COORDINATOR", "Service Coordinator", "সেবা সমন্বয়কারী", 8),
    GENERAL_MEMBER("GENERAL_MEMBER", "General Member", "সাধারণ সদস্য", 9);

    companion object {
        fun fromCode(code: String?): OrgRole =
            entries.firstOrNull { it.code == code } ?: GENERAL_MEMBER

        fun defaultPermissionsFor(role: OrgRole): List<String> = when (role) {
            SUPER_ADMIN -> OrgPermission.entries.map { it.code }
            PRESIDENT -> listOf(
                OrgPermission.MANAGE_MEMBERS.code,
                OrgPermission.APPROVE_MEMBERS.code,
                OrgPermission.MANAGE_COMMITTEES.code,
                OrgPermission.APPROVE_TRANSACTIONS.code,
                OrgPermission.MANAGE_EVENTS.code,
                OrgPermission.MANAGE_MEETINGS.code,
                OrgPermission.MANAGE_NOTICES.code,
                OrgPermission.MANAGE_NOTIFICATIONS.code,
                OrgPermission.MANAGE_WELFARE.code,
                OrgPermission.MANAGE_POLLS.code,
                OrgPermission.MANAGE_COMPLAINTS.code,
                OrgPermission.VIEW_AUDIT_LOGS.code
            )
            GENERAL_SECRETARY -> listOf(
                OrgPermission.MANAGE_MEMBERS.code,
                OrgPermission.APPROVE_MEMBERS.code,
                OrgPermission.MANAGE_COMMITTEES.code,
                OrgPermission.MANAGE_EVENTS.code,
                OrgPermission.MANAGE_MEETINGS.code,
                OrgPermission.MANAGE_NOTICES.code,
                OrgPermission.MANAGE_NOTIFICATIONS.code,
                OrgPermission.MANAGE_GALLERY.code,
                OrgPermission.MANAGE_POLLS.code,
                OrgPermission.MANAGE_COMPLAINTS.code,
                OrgPermission.VIEW_AUDIT_LOGS.code
            )
            TREASURER -> listOf(
                OrgPermission.MANAGE_FINANCE.code,
                OrgPermission.APPROVE_TRANSACTIONS.code,
                OrgPermission.MANAGE_DONATIONS.code,
                OrgPermission.VIEW_AUDIT_LOGS.code
            )
            VICE_PRESIDENT -> listOf(
                OrgPermission.APPROVE_MEMBERS.code,
                OrgPermission.MANAGE_EVENTS.code,
                OrgPermission.MANAGE_MEETINGS.code,
                OrgPermission.MANAGE_NOTICES.code
            )
            ASSISTANT_SECRETARY -> listOf(
                OrgPermission.MANAGE_MEMBERS.code,
                OrgPermission.MANAGE_MEETINGS.code,
                OrgPermission.MANAGE_NOTICES.code,
                OrgPermission.MANAGE_GALLERY.code
            )
            COMMITTEE_MEMBER -> listOf(
                OrgPermission.MANAGE_EVENTS.code,
                OrgPermission.MANAGE_GALLERY.code
            )
            SERVICE_COORDINATOR -> listOf(
                OrgPermission.MANAGE_WELFARE.code,
                OrgPermission.MANAGE_EVENTS.code
            )
            GENERAL_MEMBER -> emptyList()
        }
    }
}

enum class OrgPermission(val code: String, val labelEn: String, val labelBn: String) {
    MANAGE_MEMBERS("MANAGE_MEMBERS", "Manage Members", "সদস্য ব্যবস্থাপনা"),
    APPROVE_MEMBERS("APPROVE_MEMBERS", "Approve Members", "সদস্য অনুমোদন"),
    MANAGE_COMMITTEES("MANAGE_COMMITTEES", "Manage Committees", "কমিটি ব্যবস্থাপনা"),
    MANAGE_FINANCE("MANAGE_FINANCE", "Manage Income & Expenses", "আয়-ব্যয় ব্যবস্থাপনা"),
    APPROVE_TRANSACTIONS("APPROVE_TRANSACTIONS", "Approve Transactions", "লেনদেন অনুমোদন"),
    MANAGE_DONATIONS("MANAGE_DONATIONS", "Manage Donations", "অনুদান ব্যবস্থাপনা"),
    MANAGE_EVENTS("MANAGE_EVENTS", "Manage Events & Pujas", "পূজা ও অনুষ্ঠান ব্যবস্থাপনা"),
    MANAGE_MEETINGS("MANAGE_MEETINGS", "Manage Meetings & Minutes", "সভা ও কার্যবিবরণী"),
    MANAGE_NOTICES("MANAGE_NOTICES", "Publish Notices", "নোটিশ প্রকাশ"),
    MANAGE_NOTIFICATIONS("MANAGE_NOTIFICATIONS", "Send Notifications", "বিজ্ঞপ্তি প্রেরণ"),
    MANAGE_GALLERY("MANAGE_GALLERY", "Manage Gallery", "গ্যালারি ব্যবস্থাপনা"),
    MANAGE_WELFARE("MANAGE_WELFARE", "Manage Welfare Support", "কল্যাণ সেবা ব্যবস্থাপনা"),
    MANAGE_POLLS("MANAGE_POLLS", "Create & Manage Polls", "ভোট পরিচালনা"),
    MANAGE_COMPLAINTS("MANAGE_COMPLAINTS", "Resolve Complaints", "অভিযোগ নিষ্পত্তি"),
    VIEW_AUDIT_LOGS("VIEW_AUDIT_LOGS", "View Audit Logs", "অডিট লগ দেখা"),
    MANAGE_SETTINGS("MANAGE_SETTINGS", "Manage App Settings", "অ্যাপ সেটিংস"),
    MANAGE_BACKUPS("MANAGE_BACKUPS", "Manage Backups", "ব্যাকআপ ব্যবস্থাপনা"),
    MANAGE_VERSIONS("MANAGE_VERSIONS", "Manage App Versions", "অ্যাপ ভার্সন ব্যবস্থাপনা")
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String = "",
    val role: String = OrgRole.GENERAL_MEMBER.code,
    val accountStatus: String = "ACTIVE",
    val approvalStatus: String = "PENDING",
    val registrationCompleted: Boolean = false,
    val rejectionReason: String = "",
    val authProviders: List<String> = emptyList(),
    val preferredLanguage: String = "bn",
    val notificationsEnabled: Boolean = true,
    val fcmToken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val membershipNumber: String = "",
    val fullName: String = "",
    val fatherName: String = "",
    val motherName: String = "",
    val dateOfBirth: String = "",
    val gender: String = "MALE",
    val bloodGroup: String = "O+",
    val phone: String = "",
    val email: String = "",
    val presentAddress: String = "",
    val permanentAddress: String = "",
    val occupation: String = "",
    val joiningDate: String = "",
    val photoUrl: String = "",
    val documentType: String = "NID",
    val documentNumber: String = "",
    val documentImageUrl: String = "",
    val status: String = "INACTIVE",
    val approvalStatus: String = "PENDING",
    val rejectionReason: String = "",
    val category: String = "GENERAL",
    val emergencyContact: String = "",
    val qrToken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicMemberProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val membershipNumber: String = "",
    val fullName: String = "",
    val bloodGroup: String = "O+",
    val photoUrl: String = "",
    val category: String = "GENERAL",
    val status: String = "ACTIVE",
    val approvalStatus: String = "APPROVED",
    val joiningDate: String = "",
    val birthMonthDay: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class VerifiedMemberCardResult(
    val publicProfile: PublicMemberProfile,
    val privateProfile: MemberProfile? = null
)

@Keep
@IgnoreExtraProperties
data class Administrator(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = OrgRole.COMMITTEE_MEMBER.code,
    val permissions: List<String> = emptyList(),
    val active: Boolean = true,
    val assignedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Committee(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "EXECUTIVE",
    val termDuration: String = "",
    val appointmentDate: String = "",
    val currentCommittee: Boolean = true,
    val description: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommitteeMember(
    @DocumentId val id: String = "",
    val committeeId: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val position: String = "",
    val appointmentDate: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceIncome(
    @DocumentId val id: String = "",
    val category: String = "SUBSCRIPTION",
    val amount: Double = 0.0,
    val fundId: String = "general_fund",
    val referenceNumber: String = "",
    val description: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val paymentMethod: String = "CASH",
    val transactionId: String = "",
    val screenshotUrl: String = "",
    val receiptUrl: String = "",
    val approvalStatus: String = "PENDING",
    val rejectionReason: String = "",
    val recordedByUid: String = "",
    val approvedByUid: String = "",
    val dateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceExpense(
    @DocumentId val id: String = "",
    val category: String = "ORGANIZATIONAL",
    val amount: Double = 0.0,
    val fundId: String = "general_fund",
    val referenceNumber: String = "",
    val description: String = "",
    val eventId: String = "",
    val receiptUrl: String = "",
    val approvalStatus: String = "PENDING",
    val recordedByUid: String = "",
    val approvedByUid: String = "",
    val dateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DonationRecord(
    @DocumentId val id: String = "",
    val donorUid: String = "",
    val donorName: String = "",
    val amount: Double = 0.0,
    val category: String = "GENERAL",
    val paymentMethod: String = "CASH",
    val transactionId: String = "",
    val screenshotUrl: String = "",
    val purpose: String = "",
    val anonymous: Boolean = false,
    val receiptNumber: String = "",
    val status: String = "PENDING",
    val rejectionReason: String = "",
    val dateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FundAccount(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "GENERAL",
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val currentBalance: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val type: String = "INCOME",
    val category: String = "",
    val amount: Double = 0.0,
    val fundId: String = "general_fund",
    val referenceNumber: String = "",
    val description: String = "",
    val paymentMethod: String = "CASH",
    val transactionId: String = "",
    val screenshotUrl: String = "",
    val receiptUrl: String = "",
    val approvalStatus: String = "PENDING",
    val createdByUid: String = "",
    val approvedByUid: String = "",
    val dateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReligiousEvent(
    @DocumentId val id: String = "",
    val title: String = "",
    val pujaType: String = "SHIVA_PUJA",
    val eventDateMillis: Long = 0L,
    val location: String = "",
    val description: String = "",
    val organizer: String = "",
    val budget: Double = 0.0,
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val photoUrl: String = "",
    val announcement: String = "",
    val participantCount: Long = 0L,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EventBudget(
    @DocumentId val id: String = "",
    val eventId: String = "",
    val entryType: String = "BUDGET",
    val title: String = "",
    val amount: Double = 0.0,
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Meeting(
    @DocumentId val id: String = "",
    val title: String = "",
    val dateTimeMillis: Long = 0L,
    val location: String = "",
    val agenda: String = "",
    val status: String = "SCHEDULED",
    val organizerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MeetingMinute(
    @DocumentId val id: String = "",
    val meetingId: String = "",
    val attendees: List<String> = emptyList(),
    val minutesText: String = "",
    val decisions: String = "",
    val responsibilities: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Notice(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "GENERAL",
    val important: Boolean = false,
    val attachmentUrl: String = "",
    val expiryDateMillis: Long = 0L,
    val publishedByUid: String = "",
    val publishedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "GENERAL",
    val targetType: String = "ALL",
    val targetUid: String = "",
    val targetRole: String = "",
    val readByUids: List<String> = emptyList(),
    val sentByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GalleryAlbum(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "FESTIVAL",
    val description: String = "",
    val coverUrl: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GalleryMedia(
    @DocumentId val id: String = "",
    val albumId: String = "",
    val title: String = "",
    val category: String = "FESTIVAL",
    val mediaType: String = "IMAGE",
    val mediaUrl: String = "",
    val uploadedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WelfareApplication(
    @DocumentId val id: String = "",
    val applicantUid: String = "",
    val applicantName: String = "",
    val beneficiaryName: String = "",
    val assistanceType: String = "FINANCIAL",
    val requestedAmount: Double = 0.0,
    val approvedAmount: Double = 0.0,
    val description: String = "",
    val status: String = "PENDING",
    val adminNotes: String = "",
    val reviewedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BloodDonor(
    @DocumentId val id: String = "",
    val donorUid: String = "",
    val donorName: String = "",
    val bloodGroup: String = "O+",
    val phone: String = "",
    val location: String = "",
    val available: Boolean = true,
    val lastDonationDate: String = "",
    val emergencyContact: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Poll(
    @DocumentId val id: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val optionCounts: List<Long> = emptyList(),
    val deadlineMillis: Long = 0L,
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PollVote(
    @DocumentId val id: String = "",
    val pollId: String = "",
    val voterUid: String = "",
    val selectedOptionIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Complaint(
    @DocumentId val id: String = "",
    val submittedByUid: String = "",
    val submittedByName: String = "",
    val anonymous: Boolean = false,
    val category: String = "GENERAL",
    val subject: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val adminResponse: String = "",
    val resolvedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Suggestion(
    @DocumentId val id: String = "",
    val submittedByUid: String = "",
    val submittedByName: String = "",
    val anonymous: Boolean = false,
    val category: String = "GENERAL",
    val subject: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val adminResponse: String = "",
    val resolvedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val targetCollection: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfigDoc(
    @DocumentId val id: String = "",
    val configType: String = "ORG_INFO",
    val organizationName: String = "Om Shiva",
    val emergencyPhone: String = "",
    val emergencyEmail: String = "",
    val officeAddress: String = "",
    val githubRepo: String = "",
    val totalMembers: Long = 0L,
    val activeMembers: Long = 0L,
    val approvedMembers: Long = 0L,
    val pendingMembers: Long = 0L,
    val rejectedMembers: Long = 0L,
    val pendingPaymentsCount: Long = 0L,
    val totalDonations: Double = 0.0,
    val totalIncome: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val totalMonthlyChanda: Double = 0.0,
    val totalMonthlyDue: Double = 0.0,
    val totalFinesDue: Double = 0.0,
    val totalAreaCollection: Double = 0.0,
    val availableFunds: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentSettingsDoc(
    @DocumentId val id: String = "payment_settings",
    val configType: String = "PAYMENT_SETTINGS",
    val defaultMonthlyChanda: Double = 200.0,
    val installmentDueDay: Int = 10,
    val fineAmountPerInstallment: Double = 10.0,
    val bankName: String = "",
    val bankAccountName: String = "",
    val bankAccountNumber: String = "",
    val bankBranchOrRouting: String = "",
    val bkashNumber: String = "",
    val nagadNumber: String = "",
    val rocketNumber: String = "",
    val paymentInstructions: String = "",
    val qrPayloadText: String = "",
    val paymentQrImageUrl: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlyChandaRecord(
    @DocumentId val id: String = "",
    val memberId: String = "",
    val memberUid: String = "",
    val memberNumber: String = "",
    val memberName: String = "",
    val memberPhone: String = "",
    val monthKey: String = "",
    val monthLabel: String = "",
    val amount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val fineAmount: Double = 0.0,
    val fineApplied: Boolean = false,
    val fineWaived: Boolean = false,
    val fineWaiveReason: String = "",
    val fineWaivedByUid: String = "",
    val dueDateMillis: Long = 0L,
    val status: String = "DUE",
    val paymentMethod: String = "",
    val transactionId: String = "",
    val screenshotUrl: String = "",
    val rejectionReason: String = "",
    val receiptNumber: String = "",
    val notes: String = "",
    val paidAtMillis: Long = 0L,
    val verifiedByUid: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun MonthlyChandaRecord.isPaidStatus(): Boolean = status == "PAID" || status == "APPROVED"

fun MonthlyChandaRecord.isPendingVerification(): Boolean = status == "PENDING" || status == "PENDING_VERIFICATION"

fun MonthlyChandaRecord.isUnpaidDue(): Boolean = status == "DUE" || status == "OVERDUE" || status == "REJECTED"

fun MonthlyChandaRecord.effectiveFine(): Double = if (fineWaived) 0.0 else fineAmount.coerceAtLeast(0.0)

fun MonthlyChandaRecord.totalPayable(): Double = (amount + effectiveFine()).coerceAtLeast(0.0)

fun MonthlyChandaRecord.collectedAmount(): Double = if (paidAmount > 0.0) paidAmount else (amount + effectiveFine())

@Keep
@IgnoreExtraProperties
data class AreaCampaign(
    @DocumentId val id: String = "",
    val areaName: String = "",
    val campaignTitle: String = "",
    val occasion: String = "",
    val targetAmount: Double = 0.0,
    val collectedAmount: Double = 0.0,
    val entryCount: Long = 0L,
    val collectorName: String = "",
    val status: String = "ACTIVE",
    val notes: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AreaCollectionEntry(
    @DocumentId val id: String = "",
    val campaignId: String = "",
    val areaName: String = "",
    val donorName: String = "",
    val phone: String = "",
    val houseOrShop: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val receiptNumber: String = "",
    val notes: String = "",
    val collectedByUid: String = "",
    val collectedByName: String = "",
    val dateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppVersion(
    @DocumentId val id: String = "",
    val versionName: String = "1.0",
    val versionCode: Long = 1L,
    val minSupportedVersionCode: Long = 1L,
    val mandatory: Boolean = false,
    val releaseDate: String = "",
    val description: String = "",
    val changelog: String = "",
    val apkDownloadUrl: String = "",
    val publishedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BackupRecord(
    @DocumentId val id: String = "",
    val backupType: String = "MANUAL_JSON_EXPORT",
    val status: String = "COMPLETED",
    val storagePath: String = "",
    val recordCount: Long = 0L,
    val createdByUid: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpecialDayGreeting(
    @DocumentId val id: String = "",
    val title: String = "",
    val occasionType: String = "SPECIAL_DAY",
    val fullDate: String = "",
    val dateMonthDay: String = "",
    val dateMillis: Long = 0L,
    val honoreeName: String = "",
    val greetingMessage: String = "",
    val themeStyle: String = "SAFFRON_GOLD",
    val recurringYearly: Boolean = true,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

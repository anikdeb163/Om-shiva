package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.R
import com.example.config.SuperAdminConfig
import com.example.data.CoreOrgRepository
import com.example.data.GitHubUpdateChecker
import com.example.data.PreferencesManager
import com.example.model.AppVersion
import com.example.model.NotificationItem
import com.example.model.PublicMemberProfile
import com.example.model.SpecialDayGreeting
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class BackgroundNotificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = PreferencesManager(ctx)
        val notificationsEnabled = runCatching { prefs.notificationsEnabledFlow.first() }.getOrDefault(true)
        if (!notificationsEnabled || !AppNotificationHelper.hasNotificationPermission(ctx)) {
            return Result.success()
        }

        val currentUser = Firebase.auth.currentUser ?: return Result.success()
        val uid = currentUser.uid
        if (uid.isBlank()) return Result.success()

        return try {
            val dbId = ctx.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val userSnap = db.collection("users").document(uid).get().await()
            if (!userSnap.exists()) return Result.success()

            val userNotifPref = userSnap.getBoolean("notificationsEnabled") ?: true
            if (!userNotifPref) return Result.success()

            val isSuperAdmin = SuperAdminConfig.isSuperAdmin(uid)
            val isApproved = isSuperAdmin || (
                userSnap.getBoolean("registrationCompleted") == true &&
                    userSnap.getString("approvalStatus") == "APPROVED" &&
                    userSnap.getString("accountStatus") == "ACTIVE"
                )
            if (!isApproved) return Result.success()

            checkFirestoreNotifications(ctx, db, uid)
            checkAppUpdates(ctx, db)
            checkTodayBirthdaysAndSpecialDays(ctx, db)

            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background notification check skipped: ${e.localizedMessage}")
            Result.success()
        }
    }

    private suspend fun checkFirestoreNotifications(
        ctx: Context,
        db: FirebaseFirestore,
        uid: String
    ) {
        val allSnap = runCatching {
            db.collection("notifications").whereEqualTo("targetType", "ALL").get().await()
        }.getOrNull()
        val userSnap = runCatching {
            db.collection("notifications").whereEqualTo("targetUid", uid).get().await()
        }.getOrNull()

        val items = buildList {
            allSnap?.let {
                addAll(it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
            userSnap?.let {
                addAll(it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
        }
            .distinctBy { it.id }
            .filter { it.id.isNotBlank() && !it.readByUids.contains(uid) }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
            .take(5)

        for (item in items) {
            AppNotificationHelper.showNotification(
                context = ctx,
                title = item.title.ifBlank { ctx.getString(R.string.app_name) },
                body = item.body,
                category = item.category.ifBlank { "GENERAL" },
                dedupeKey = "fs_notif_${item.id}"
            )
        }
    }

    private suspend fun checkAppUpdates(ctx: Context, db: FirebaseFirestore) {
        val versions = runCatching {
            db.collection("app_versions").get().await()
                .toObjects(AppVersion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())

        val orgRepo = runCatching {
            db.collection("app_config").document("org_info").get().await()
                .getString("githubRepo")?.trim()
                ?.takeIf { it.contains("/") }
        }.getOrNull() ?: "anikdeb163/Om-shiva"

        val ghRelease = GitHubUpdateChecker.fetchLatestRelease(orgRepo).getOrNull()
        val effective = GitHubUpdateChecker.resolveEffectiveUpdate(
            firestoreVersions = versions,
            ghRelease = ghRelease,
            currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
            currentVersionName = BuildConfig.VERSION_NAME
        ) ?: return

        val label = if (effective.mandatory) "জরুরি অ্যাপ আপডেট (v${effective.versionName})" else "নতুন অ্যাপ আপডেট (v${effective.versionName})"
        AppNotificationHelper.showNotification(
            context = ctx,
            title = label,
            body = effective.changelog.ifBlank { effective.description }.take(240),
            category = if (effective.mandatory) "EMERGENCY" else "GENERAL",
            dedupeKey = "app_update_${effective.versionCode}_${effective.versionName}"
        )
    }

    private suspend fun checkTodayBirthdaysAndSpecialDays(ctx: Context, db: FirebaseFirestore) {
        val fmt = SimpleDateFormat("MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        }
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        }.format(Date())
        val todayMmDd = fmt.format(Date())

        val dirMembers = runCatching {
            db.collection("member_directory")
                .whereEqualTo("approvalStatus", "APPROVED")
                .get().await()
                .toObjects(PublicMemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())

        val birthdayNames = dirMembers
            .filter {
                CoreOrgRepository.normalizeAsciiDigits(it.birthMonthDay).trim() == todayMmDd
            }
            .map { it.fullName }
            .filter { it.isNotBlank() }
            .distinct()

        if (birthdayNames.isNotEmpty()) {
            AppNotificationHelper.showNotification(
                context = ctx,
                title = "শুভ জন্মদিন! (${birthdayNames.size} জন সদস্য)",
                body = "আজ ${birthdayNames.joinToString(", ")}-এর শুভ জন্মদিন! শিব সংঘ পরিবারের পক্ষ থেকে আন্তরিক শুভেচ্ছা।",
                category = "FESTIVAL",
                dedupeKey = "bday_$dateKey"
            )
        }

        val specialDays = runCatching {
            db.collection("special_days").get().await()
                .toObjects(SpecialDayGreeting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())

        specialDays
            .filter { CoreOrgRepository.normalizeAsciiDigits(it.dateMonthDay).trim() == todayMmDd }
            .forEach { day ->
                AppNotificationHelper.showNotification(
                    context = ctx,
                    title = "আজকের বিশেষ দিন: ${day.title}",
                    body = day.greetingMessage.ifBlank { "${day.title} উপলক্ষে শিব সংঘ পরিবারের আন্তরিক শুভেচ্ছা!" },
                    category = "FESTIVAL",
                    dedupeKey = "sday_${day.id}_$dateKey"
                )
            }
    }

    companion object {
        private const val TAG = "ShivaSanghaBgWorker"
        private const val UNIQUE_WORK_NAME = "shiva_sangha_bg_sync"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<BackgroundNotificationWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}

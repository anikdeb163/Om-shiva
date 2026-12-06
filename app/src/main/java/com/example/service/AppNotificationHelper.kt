package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object AppNotificationHelper {
    const val CHANNEL_GENERAL = "om_shiva_general"
    const val CHANNEL_EMERGENCY = "om_shiva_emergency"
    const val CHANNEL_FESTIVAL = "om_shiva_festival"
    const val CHANNEL_MEETING = "om_shiva_meeting"

    private const val PREFS_NAME = "shiva_sangha_bg_notif_prefs"
    private const val KEY_SEEN_IDS = "seen_notification_keys"
    private const val MAX_SEEN_KEYS = 250

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(CHANNEL_GENERAL, "শিব সংঘ বিজ্ঞপ্তি", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_EMERGENCY, "জরুরি সতর্কতা ও আপডেট", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_FESTIVAL, "পূজা, জন্মদিন ও বিশেষ দিন", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_MEETING, "সভা ও কিস্তি রিমাইন্ডার", NotificationManager.IMPORTANCE_DEFAULT)
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun hasSeen(context: Context, key: String): Boolean {
        if (key.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN_IDS, emptySet()) ?: emptySet()
        return key in seen
    }

    fun markSeen(context: Context, key: String) {
        if (key.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty().toMutableList()
        if (!existing.contains(key)) {
            existing.add(key)
        }
        val trimmed = if (existing.size > MAX_SEEN_KEYS) {
            existing.takeLast(MAX_SEEN_KEYS).toSet()
        } else {
            existing.toSet()
        }
        prefs.edit().putStringSet(KEY_SEEN_IDS, trimmed).apply()
    }

    fun showNotification(
        context: Context,
        title: String,
        body: String,
        category: String = "GENERAL",
        dedupeKey: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        if (!dedupeKey.isNullOrBlank() && hasSeen(context, dedupeKey)) return

        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = when (category.uppercase()) {
            "EMERGENCY" -> CHANNEL_EMERGENCY
            "FESTIVAL" -> CHANNEL_FESTIVAL
            "MEETING" -> CHANNEL_MEETING
            else -> CHANNEL_GENERAL
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val requestCode = (dedupeKey?.hashCode() ?: System.currentTimeMillis().toInt())
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.om_shiva_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                if (channelId == CHANNEL_EMERGENCY) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()

        val notifId = ((dedupeKey?.hashCode() ?: System.currentTimeMillis().toInt()) and 0x7fffffff)
        manager.notify(notifId, notification)

        if (!dedupeKey.isNullOrBlank()) {
            markSeen(context, dedupeKey)
        }
    }
}

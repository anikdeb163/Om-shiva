package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class OmShivaMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        val uid = Firebase.auth.currentUser?.uid ?: return
        try {
            val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
            db.collection("users").document(uid)
                .update(mapOf("fcmToken" to token, "updatedAt" to FieldValue.serverTimestamp()))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to sync FCM token: ${e.message}")
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: ""
        val category = message.data["category"] ?: "GENERAL"
        showLocalNotification(title, body, category)
    }

    private fun showLocalNotification(title: String, body: String, category: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = when (category.uppercase()) {
            "EMERGENCY" -> CHANNEL_EMERGENCY
            "FESTIVAL" -> CHANNEL_FESTIVAL
            "MEETING" -> CHANNEL_MEETING
            else -> CHANNEL_GENERAL
        }
        ensureChannels(manager)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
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

        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }

    private fun ensureChannels(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = listOf(
                NotificationChannel(CHANNEL_GENERAL, "Om Shiva Notices", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_EMERGENCY, "Emergency Alerts", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_FESTIVAL, "Puja & Festival Reminders", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_MEETING, "Meeting Reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
    }

    companion object {
        private const val TAG = "OmShivaFCM"
        const val CHANNEL_GENERAL = "om_shiva_general"
        const val CHANNEL_EMERGENCY = "om_shiva_emergency"
        const val CHANNEL_FESTIVAL = "om_shiva_festival"
        const val CHANNEL_MEETING = "om_shiva_meeting"
    }
}

package com.example.service

import android.util.Log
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
        val dedupe = message.messageId ?: "${title.hashCode()}_${body.hashCode()}"
        AppNotificationHelper.showNotification(
            context = this,
            title = title,
            body = body,
            category = category,
            dedupeKey = "fcm_$dedupe"
        )
    }

    companion object {
        private const val TAG = "ShivaSanghaFCM"
    }
}


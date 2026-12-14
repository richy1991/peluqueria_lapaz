package com.legendclub.barberia.feature.client

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.legendclub.barberia.data.PushTokenRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LegendClubFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                PushTokenRepository.registerRefreshedToken(applicationContext, token)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (reason: Exception) {
                Log.w("LegendClubPush", "Could not sync the refreshed FCM token.", reason)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title = message.notification?.title
            ?: message.data["title"]
            ?: "Novedades de LEGEND CLUB"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return
        val notificationId = message.data["notification_id"].orEmpty()

        createAccountNotificationChannel(applicationContext)
        if (!notificationPermissionEnabled(applicationContext)) return

        displayPushNotification(applicationContext, title, body, notificationId)
    }
}

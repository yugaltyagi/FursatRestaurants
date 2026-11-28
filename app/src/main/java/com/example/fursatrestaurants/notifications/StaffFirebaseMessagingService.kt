package com.example.fursatrestaurants.notifications

import android.content.Intent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.fursatrestaurants.MainActivity
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class StaffFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val profile = FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                when (profile.get().await().getString("role")) {
                    UserRole.CUSTOMER.name -> {
                        if (NotificationManagerCompat.from(this@StaffFirebaseMessagingService).areNotificationsEnabled()) {
                            profile.update("customerOrderFcmTokens", FieldValue.arrayUnion(token)).await()
                        }
                    }
                    UserRole.STAFF.name, UserRole.ADMIN.name -> profile.update("orderAlertFcmTokens", FieldValue.arrayUnion(token)).await()
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val targetUid = message.data["recipientUid"] ?: message.data["staffUid"] ?: return
        if (FirebaseAuth.getInstance().currentUser?.uid != targetUid) return

        when (message.data["type"]) {
            TYPE_NEW_ORDER -> showStaffOrderAlert(message)
            TYPE_ORDER_STATUS -> showCustomerOrderUpdate(message)
        }
    }

    private fun showStaffOrderAlert(message: RemoteMessage) {
        val orderId = message.data["orderId"].orEmpty()
        val serviceIntent = Intent(this, IncomingOrderAlertService::class.java)
            .setAction(IncomingOrderAlertService.ACTION_START)
            .putExtra(IncomingOrderAlertService.EXTRA_ORDER_ID, orderId)
            .putExtra(IncomingOrderAlertService.EXTRA_RECIPIENT_ROLE, message.data["recipientRole"].orEmpty())
        ContextCompat.startForegroundService(this, serviceIntent)
    }

    private fun showCustomerOrderUpdate(message: RemoteMessage) {
        val orderId = message.data["orderId"] ?: return
        val status = runCatching { OrderStatus.valueOf(message.data["status"].orEmpty()) }.getOrNull() ?: return
        val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("fursat://order/$orderId"), this, MainActivity::class.java)
        val contentIntent = PendingIntent.getActivity(
            this,
            orderId.hashCode(),
            deepLink,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    CUSTOMER_ORDER_CHANNEL,
                    getString(R.string.customer_order_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        val notification = NotificationCompat.Builder(this, CUSTOMER_ORDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(getString(R.string.customer_order_update_title))
            .setContentText(getString(R.string.customer_order_update_body, orderId, status.label))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(orderId.hashCode(), notification) }
    }

    private companion object {
        const val TYPE_NEW_ORDER = "NEW_ORDER"
        const val TYPE_ORDER_STATUS = "ORDER_STATUS"
        const val CUSTOMER_ORDER_CHANNEL = "customer_order_updates"
    }
}

package com.example.fursatrestaurants.notifications

import android.content.Intent
import androidx.core.content.ContextCompat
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
                if (profile.get().await().getString("role") == UserRole.STAFF.name) {
                    profile.update("staffFcmTokens", FieldValue.arrayUnion(token)).await()
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != TYPE_NEW_ORDER) return
        val targetUid = message.data["staffUid"] ?: return
        if (FirebaseAuth.getInstance().currentUser?.uid != targetUid) return

        val orderId = message.data["orderId"].orEmpty()
        val serviceIntent = Intent(this, IncomingOrderAlertService::class.java)
            .setAction(IncomingOrderAlertService.ACTION_START)
            .putExtra(IncomingOrderAlertService.EXTRA_ORDER_ID, orderId)
        ContextCompat.startForegroundService(this, serviceIntent)
    }

    private companion object {
        const val TYPE_NEW_ORDER = "NEW_ORDER"
    }
}

package com.example.fursatrestaurants.notifications

import com.example.fursatrestaurants.data.repo.FirebaseGate
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

object StaffPushRegistration {
    suspend fun register(userId: String) {
        if (!FirebaseGate.ready) return
        val token = FirebaseMessaging.getInstance().token.await()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .update("staffFcmTokens", FieldValue.arrayUnion(token))
            .await()
    }
}

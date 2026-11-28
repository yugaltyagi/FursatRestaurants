package com.example.fursatrestaurants.notifications

import com.example.fursatrestaurants.data.repo.FirebaseGate
import com.example.fursatrestaurants.data.model.UserRole
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

object OrderAlertPushRegistration {
    suspend fun register(userId: String, role: UserRole) {
        if (!FirebaseGate.ready) return
        val token = FirebaseMessaging.getInstance().token.await()
        val field = when (role) {
            UserRole.CUSTOMER -> "customerOrderFcmTokens"
            UserRole.STAFF, UserRole.ADMIN -> "orderAlertFcmTokens"
        }
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .update(field, FieldValue.arrayUnion(token))
            .await()
    }

    suspend fun unregisterCustomer(userId: String) {
        if (!FirebaseGate.ready) return
        val token = FirebaseMessaging.getInstance().token.await()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .update("customerOrderFcmTokens", FieldValue.arrayRemove(token))
            .await()
    }
}

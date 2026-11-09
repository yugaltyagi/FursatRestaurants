package com.example.fursatrestaurants.data.repo

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

const val REMOTE_TIMEOUT_MS = 20_000L

/**
 * Firestore keeps offline writes pending indefinitely, so every remote call is bounded and
 * surfaces a [kotlinx.coroutines.TimeoutCancellationException] instead of an endless spinner.
 */
suspend fun <T> Task<T>.remote(timeoutMs: Long = REMOTE_TIMEOUT_MS): T = withTimeout(timeoutMs) { await() }

/**
 * Firebase starts only when a real google-services.json has been added and the
 * Google Services plugin has generated a google_app_id. Until then the app uses
 * the on-device sample menu, accounts, and orders.
 */
object FirebaseGate {
    @Volatile
    var ready: Boolean = false
        private set

    fun install(context: Context) {
        val appId = context.resources.getIdentifier("google_app_id", "string", context.packageName)
        if (appId == 0) return
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            ready = FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Throwable) {
            ready = false
        }
    }
}

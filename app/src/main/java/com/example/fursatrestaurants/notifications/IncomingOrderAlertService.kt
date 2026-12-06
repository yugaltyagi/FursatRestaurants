package com.example.fursatrestaurants.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.example.fursatrestaurants.FursatApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Handles explicit staff actions from an order notification. It does not run as a foreground service. */
class IncomingOrderAlertService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recipientRole: String = ""

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val orderId = intent?.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        recipientRole = intent?.getStringExtra(EXTRA_RECIPIENT_ROLE).orEmpty()
        when (intent?.action) {
            ACTION_ACCEPT -> respondToOrder(orderId, accepted = true, startId = startId)
            ACTION_REJECT -> respondToOrder(orderId, accepted = false, startId = startId)
            else -> stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun respondToOrder(orderId: String, accepted: Boolean, startId: Int) {
        if (orderId.isBlank()) {
            stopSelfResult(startId)
            return
        }
        serviceScope.launch {
            val result = (application as FursatApp).container.orders.respondToIncomingOrder(orderId, accepted)
            result.onSuccess {
                StaffOrderNotifications.clear(this@IncomingOrderAlertService, orderId)
            }.onFailure { error ->
                StaffOrderNotifications.show(
                    context = this@IncomingOrderAlertService,
                    orderId = orderId,
                    recipientRole = recipientRole,
                    error = error.message,
                )
            }
            stopSelfResult(startId)
        }
    }

    companion object {
        const val ACTION_ACCEPT = "com.example.fursatrestaurants.action.ACCEPT_ORDER"
        const val ACTION_REJECT = "com.example.fursatrestaurants.action.REJECT_ORDER"
        const val EXTRA_ORDER_ID = "orderId"
        const val EXTRA_RECIPIENT_ROLE = "recipientRole"

        fun clearOrder(context: Context, orderId: String) {
            StaffOrderNotifications.clear(context, orderId)
        }
    }
}

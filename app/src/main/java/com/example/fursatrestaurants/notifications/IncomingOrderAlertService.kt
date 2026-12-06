package com.example.fursatrestaurants.notifications

import android.app.Service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.FursatApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Loops incoming-order alarm audio and handles staff notification actions. */
class IncomingOrderAlertService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recipientRole: String = ""
    private val players = mutableMapOf<String, MediaPlayer>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val orderId = intent?.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        recipientRole = intent?.getStringExtra(EXTRA_RECIPIENT_ROLE).orEmpty()
        when (intent?.action) {
            ACTION_START_ALERT -> startLoop(orderId)
            ACTION_STOP_ALERT -> stopLoop(orderId)
            ACTION_ACCEPT -> respondToOrder(orderId, accepted = true, startId = startId)
            ACTION_REJECT -> respondToOrder(orderId, accepted = false, startId = startId)
            else -> stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        players.values.forEach { runCatching { it.stop(); it.release() } }
        players.clear()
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
        private const val ACTION_START_ALERT = "com.example.fursatrestaurants.action.START_ORDER_ALERT"
        private const val ACTION_STOP_ALERT = "com.example.fursatrestaurants.action.STOP_ORDER_ALERT"
        private const val ALERT_CHANNEL = "staff_order_alarm_service"
        private const val ALERT_NOTIFICATION_ID = 7319

        fun startAlert(context: Context, orderId: String) = androidx.core.content.ContextCompat.startForegroundService(
            context, Intent(context, IncomingOrderAlertService::class.java).setAction(ACTION_START_ALERT).putExtra(EXTRA_ORDER_ID, orderId))

        fun stopAlert(context: Context, orderId: String) = context.startService(
            Intent(context, IncomingOrderAlertService::class.java).setAction(ACTION_STOP_ALERT).putExtra(EXTRA_ORDER_ID, orderId))

        fun clearOrder(context: Context, orderId: String) {
            StaffOrderNotifications.clear(context, orderId)
        }
    }

    private fun startLoop(orderId: String) {
        if (orderId.isBlank() || players.containsKey(orderId)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL, getString(R.string.new_order_alert_channel), NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
        }
        val notification = androidx.core.app.NotificationCompat.Builder(this, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_mark_f).setContentTitle(getString(R.string.new_order_alert_title))
            .setContentText(getString(R.string.new_order_alert_order, orderId)).setOngoing(true).build()
        startForeground(ALERT_NOTIFICATION_ID, notification)
        val player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            setDataSource(this@IncomingOrderAlertService, Uri.parse("android.resource://$packageName/${R.raw.incoming_order}"))
            isLooping = true
            prepare()
            start()
        }
        players[orderId] = player
    }

    private fun stopLoop(orderId: String) {
        players.remove(orderId)?.let { runCatching { it.stop(); it.release() } }
        if (players.isEmpty()) { stopForeground(Service.STOP_FOREGROUND_REMOVE); stopSelf() }
    }
}

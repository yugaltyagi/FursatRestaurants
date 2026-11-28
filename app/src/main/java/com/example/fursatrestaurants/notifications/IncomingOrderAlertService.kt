package com.example.fursatrestaurants.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.MainActivity
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class IncomingOrderAlertService : Service() {
    private val pendingOrderIds = linkedSetOf<String>()
    private val orderListeners = mutableMapOf<String, ListenerRegistration>()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: MediaPlayer? = null
    private var recipientRole: String = ""

    private val preferences by lazy {
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        pendingOrderIds.addAll(preferences.getStringSet(PENDING_ORDERS_KEY, emptySet()).orEmpty())
        recipientRole = preferences.getString(RECIPIENT_ROLE_KEY, "").orEmpty()
        pendingOrderIds.forEach(::watchOrderUntilHandled)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val orderId = intent?.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        when (intent?.action) {
            ACTION_ACCEPT -> respondToOrder(orderId, accepted = true)
            ACTION_REJECT -> respondToOrder(orderId, accepted = false)
            ACTION_CLEAR -> clearPendingOrder(orderId)
            ACTION_START -> {
                recipientRole = intent?.getStringExtra(EXTRA_RECIPIENT_ROLE).orEmpty().ifBlank { recipientRole }
                preferences.edit().putString(RECIPIENT_ROLE_KEY, recipientRole).apply()
                if (orderId.isNotBlank()) {
                    pendingOrderIds.add(orderId)
                    persistPendingOrders()
                    watchOrderUntilHandled(orderId)
                }
                if (pendingOrderIds.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                showForegroundAlert()
                startAlarm()
            }
            else -> {
                if (pendingOrderIds.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                showForegroundAlert()
                startAlarm()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        player?.let { mediaPlayer ->
            if (mediaPlayer.isPlaying) mediaPlayer.stop()
            mediaPlayer.release()
        }
        player = null
        orderListeners.values.forEach { it.remove() }
        orderListeners.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun respondToOrder(orderId: String, accepted: Boolean) {
        if (orderId.isBlank()) return
        showForegroundAlert()
        startAlarm()
        serviceScope.launch {
            val result = (application as FursatApp).container.orders.respondToIncomingOrder(orderId, accepted)
            result.onSuccess {
                clearPendingOrder(orderId)
            }.onFailure {
                notificationManager().notify(NOTIFICATION_ID, buildNotification(orderId, it.message))
            }
        }
    }

    private fun clearPendingOrder(orderId: String) {
        pendingOrderIds.remove(orderId)
        orderListeners.remove(orderId)?.remove()
        persistPendingOrders()
        if (pendingOrderIds.isEmpty()) {
            stopSelf()
        } else {
            showForegroundAlert()
        }
    }

    private fun watchOrderUntilHandled(orderId: String) {
        if (orderId.isBlank() || orderListeners.containsKey(orderId)) return
        val listener = FirebaseFirestore.getInstance()
            .collection("orders")
            .document(orderId)
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot?.exists() == true &&
                    snapshot.getString("status")?.let { it != "RECEIVED" } == true
                ) {
                    clearPendingOrder(orderId)
                }
            }
        orderListeners[orderId] = listener
    }

    private fun persistPendingOrders() {
        preferences.edit()
            .putStringSet(PENDING_ORDERS_KEY, pendingOrderIds.toSet())
            .apply()
    }

    private fun showForegroundAlert() {
        val notification = buildNotification(pendingOrderIds.firstOrNull().orEmpty())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startAlarm() {
        if (player != null) return
        val alarmUri = Uri.parse("android.resource://$packageName/${R.raw.incoming_order}")
        runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(applicationContext, alarmUri)
                isLooping = true
                setVolume(1f, 1f)
                setOnPreparedListener { it.start() }
                setOnErrorListener { mediaPlayer, _, _ ->
                    mediaPlayer.release()
                    if (player === mediaPlayer) player = null
                    true
                }
                player = this
                prepareAsync()
            }
        }.onFailure {
            player?.release()
            player = null
        }
    }

    private fun buildNotification(orderId: String, error: String? = null): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val content = when {
            error != null -> error
            orderId.isBlank() -> getString(R.string.new_order_alert_body)
            else -> getString(R.string.new_order_alert_order, orderId)
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mark_f)
            .setContentTitle(getString(R.string.new_order_alert_title))
            .setContentText(content)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
        val isStaff = recipientRole == UserRole.STAFF.name ||
            (application as FursatApp).container.auth.current()?.role == UserRole.STAFF
        if (orderId.isNotBlank() && isStaff) {
            builder
                .addAction(R.drawable.ic_mark_f, getString(R.string.accept_order), responseIntent(orderId, ACTION_ACCEPT))
                .addAction(R.drawable.ic_mark_f, getString(R.string.reject_order), rejectionIntent(orderId))
        }
        return builder.build()
    }

    private fun responseIntent(orderId: String, action: String): PendingIntent {
        val requestCode = orderId.hashCode() * 31 + action.hashCode()
        val intent = Intent(this, IncomingOrderAlertService::class.java)
            .setAction(action)
            .setData(Uri.parse("fursat://staff-order/$action/$orderId"))
            .putExtra(EXTRA_ORDER_ID, orderId)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun rejectionIntent(orderId: String): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("fursat://staff-order/${Uri.encode(orderId)}?promptReject=true"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this,
            orderId.hashCode() * 31 + ACTION_REJECT.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notificationManager() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.new_order_alert_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.new_order_alert_channel_description)
            val sound = Uri.parse("android.resource://$packageName/${R.raw.incoming_order}")
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(sound, attributes)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 450, 180, 450, 250, 750)
        }
        notificationManager().createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "incoming_order_alarm_v2"
        private const val NOTIFICATION_ID = 4107
        private const val PREFERENCES_NAME = "staff_order_alerts"
        private const val PENDING_ORDERS_KEY = "pending_order_ids"
        private const val RECIPIENT_ROLE_KEY = "recipient_role"
        const val ACTION_START = "com.example.fursatrestaurants.action.START_ORDER_ALERT"
        const val ACTION_ACCEPT = "com.example.fursatrestaurants.action.ACCEPT_ORDER"
        const val ACTION_REJECT = "com.example.fursatrestaurants.action.REJECT_ORDER"
        const val ACTION_CLEAR = "com.example.fursatrestaurants.action.CLEAR_ORDER_ALERT"
        const val EXTRA_ORDER_ID = "orderId"
        const val EXTRA_RECIPIENT_ROLE = "recipientRole"

        fun clearOrder(context: Context, orderId: String) {
            val intent = Intent(context, IncomingOrderAlertService::class.java)
                .setAction(ACTION_CLEAR)
                .putExtra(EXTRA_ORDER_ID, orderId)
            context.startService(intent)
        }
    }
}

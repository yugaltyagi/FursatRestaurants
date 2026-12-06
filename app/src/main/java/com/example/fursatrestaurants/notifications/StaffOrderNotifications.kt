package com.example.fursatrestaurants.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.fursatrestaurants.MainActivity
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.UserRole

/** Shows new-order alerts using Android's notification sound, without a media playback foreground service. */
object StaffOrderNotifications {
    private const val CHANNEL_ID = "incoming_order_alarm_v2"

    fun show(context: Context, orderId: String, recipientRole: String, error: String? = null) {
        if (orderId.isBlank()) return
        createNotificationChannel(context)
        val notificationId = notificationId(orderId)
        val openApp = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val content = error ?: context.getString(R.string.new_order_alert_order, orderId)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mark_f)
            .setContentTitle(context.getString(R.string.new_order_alert_title))
            .setContentText(content)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)

        if (recipientRole == UserRole.STAFF.name || recipientRole == UserRole.ADMIN.name) {
            builder
                .addAction(
                    R.drawable.ic_mark_f,
                    context.getString(R.string.accept_order),
                    responseIntent(context, orderId, IncomingOrderAlertService.ACTION_ACCEPT, recipientRole),
                )
                .addAction(
                    R.drawable.ic_mark_f,
                    context.getString(R.string.reject_order),
                    rejectionIntent(context, orderId),
                )
        }
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, builder.build()) }
    }

    fun clear(context: Context, orderId: String) {
        if (orderId.isBlank()) return
        NotificationManagerCompat.from(context).cancel(notificationId(orderId))
    }

    private fun responseIntent(context: Context, orderId: String, action: String, recipientRole: String): PendingIntent {
        val requestCode = orderId.hashCode() * 31 + action.hashCode()
        val intent = Intent(context, IncomingOrderAlertService::class.java)
            .setAction(action)
            .setData(Uri.parse("fursat://staff-order/$action/$orderId"))
            .putExtra(IncomingOrderAlertService.EXTRA_ORDER_ID, orderId)
            .putExtra(IncomingOrderAlertService.EXTRA_RECIPIENT_ROLE, recipientRole)
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun rejectionIntent(context: Context, orderId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("fursat://staff-order/${Uri.encode(orderId)}?promptReject=true"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            orderId.hashCode() * 31 + IncomingOrderAlertService.ACTION_REJECT.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val sound = Uri.parse("android.resource://${context.packageName}/${R.raw.incoming_order}")
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.new_order_alert_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.new_order_alert_channel_description)
            setSound(sound, android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 450, 180, 450, 250, 750)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun notificationId(orderId: String): Int = orderId.hashCode().let { if (it == 0) 4107 else it }
}

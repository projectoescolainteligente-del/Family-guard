package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AlertEvent
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType

/**
 * Posts local system notifications for SOS emergencies and family safety alerts.
 * MUST only ever be invoked while the app is in Parent Mode.
 */
object ParentAlertNotifier {

    private const val CHANNEL_SOS = "family_guard_sos"
    private const val CHANNEL_ALERTS = "family_guard_alerts"

    fun hasPostNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val sosChannel = NotificationChannel(
            CHANNEL_SOS,
            "Emergências SOS",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alertas urgentes de pedido de ajuda SOS enviados pelos filhos."
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Alertas de Segurança",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisos de zonas seguras, bateria fraca, limite de ecrã e sincronização."
            enableVibration(true)
        }

        nm.createNotificationChannel(sosChannel)
        nm.createNotificationChannel(alertsChannel)
    }

    @SuppressLint("MissingPermission")
    fun notifyAlert(context: Context, alert: AlertEvent) {
        if (!hasPostNotificationsPermission(context)) return
        ensureChannels(context)

        val isSos = alert.alertType == AlertType.SOS.name || alert.severity == AlertSeverity.CRITICAL.name
        val channelId = if (isSos) CHANNEL_SOS else CHANNEL_ALERTS
        val priority = if (isSos) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(alert.title.ifBlank { if (isSos) "Alerta SOS" else "Alerta Family Guard" })
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setPriority(priority)
            .setCategory(if (isSos) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = (alert.id.hashCode() and 0x7fffffff).takeIf { it != 0 } ?: 1001
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}

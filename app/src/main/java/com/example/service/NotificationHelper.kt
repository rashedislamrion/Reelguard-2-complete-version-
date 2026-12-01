package com.example.service

import android.Manifest
import android.app.Notification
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
import com.example.domain.AppLanguage
import com.example.domain.LimitEngine
import com.example.ui.LocaleHelper

object NotificationHelper {

    const val CHANNEL_PROTECTION = "reelguard_protection_status"
    const val CHANNEL_ALERTS = "reelguard_budget_alerts"

    const val NOTIF_ID_FOREGROUND = 1001
    const val NOTIF_ID_BUDGET_ALERT = 1002
    const val NOTIF_ID_CHAT_EXPIRED = 1003

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val protectionChannel = NotificationChannel(
            CHANNEL_PROTECTION,
            context.getString(R.string.notif_channel_protection),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_protection_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notif_channel_alerts),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_alerts_desc)
        }

        nm.createNotificationChannel(protectionChannel)
        nm.createNotificationChannel(alertsChannel)
    }

    fun buildForegroundNotification(
        context: Context,
        language: AppLanguage,
        protectionEnabled: Boolean,
        limitMode: com.example.domain.LimitMode,
        reelsUsed: Int,
        reelLimit: Int,
        secondsUsed: Int,
        timeLimitSeconds: Int,
    ): Notification {
        ensureChannels(context)
        val localized = LocaleHelper.localizedContext(context, language)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (protectionEnabled) {
            localized.getString(R.string.notif_protection_active_title)
        } else {
            localized.getString(R.string.notif_protection_paused_title)
        }
        val body = if (protectionEnabled) {
            when (limitMode) {
                com.example.domain.LimitMode.REEL_COUNT -> localized.getString(R.string.notif_protection_active_body, reelsUsed, reelLimit)
                com.example.domain.LimitMode.TIME_ONLY -> {
                    val remainingMins = ((timeLimitSeconds - secondsUsed).coerceAtLeast(0) + 59) / 60
                    localized.getString(R.string.notif_body_time_only, remainingMins, timeLimitSeconds / 60)
                }
                com.example.domain.LimitMode.BOTH -> {
                    val remainingMins = ((timeLimitSeconds - secondsUsed).coerceAtLeast(0) + 59) / 60
                    localized.getString(R.string.notif_body_both, reelsUsed, reelLimit, remainingMins)
                }
            }
        } else {
            localized.getString(R.string.notif_protection_paused_body)
        }

        return NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showBudgetAlert(
        context: Context,
        language: AppLanguage,
        percent: Int,
        reelsUsed: Int,
        reelLimit: Int,
        remainingSeconds: Int,
    ) {
        if (!hasPostPermission(context)) return
        ensureChannels(context)
        val localized = LocaleHelper.localizedContext(context, language)
        val formattedTimeLeft = LimitEngine.formatDurationMmSs(remainingSeconds)

        val (title, body) = when (percent) {
            50 -> localized.getString(R.string.notif_alert_50_title) to
                localized.getString(R.string.notif_alert_50_body, reelsUsed, reelLimit, formattedTimeLeft)
            80 -> localized.getString(R.string.notif_alert_80_title) to
                localized.getString(R.string.notif_alert_80_body, (reelLimit - reelsUsed).coerceAtLeast(0), formattedTimeLeft)
            else -> localized.getString(R.string.notif_alert_100_title) to
                localized.getString(R.string.notif_alert_100_body)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()

        if (androidx.core.app.ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIF_ID_BUDGET_ALERT, notification)
            }
        }
    }

    fun showChatPassExpiredAlert(context: Context, language: AppLanguage) {
        if (!hasPostPermission(context)) return
        ensureChannels(context)
        val localized = LocaleHelper.localizedContext(context, language)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle(localized.getString(R.string.notif_chat_pass_expired_title))
            .setContentText(localized.getString(R.string.notif_chat_pass_expired_body))
            .setAutoCancel(true)
            .build()

        if (androidx.core.app.ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIF_ID_CHAT_EXPIRED, notification)
            }
        }
    }

    private fun hasPostPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}

package com.paisapulse.notification

import android.Manifest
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
import com.paisapulse.MainActivity
import com.paisapulse.R

object NotificationChannels {
    const val UPDATES = "spending_updates"
    const val ALERTS = "budget_alerts"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(UPDATES, context.getString(R.string.channel_updates_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_updates_desc)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(ALERTS, context.getString(R.string.channel_alerts_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_alerts_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
        )
    }
}

/** Posts budget notifications. Separate from parsing; never crashes if permission is denied. */
class AndroidBudgetNotifier(private val context: Context) : BudgetNotifier {

    fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    override fun notify(message: BudgetMessage, showAmountsOnLockScreen: Boolean): Boolean {
        if (!canPost()) return false
        NotificationChannels.ensure(context)
        val channel = if (message.channel == MessageChannel.ALERTS) NotificationChannels.ALERTS else NotificationChannels.UPDATES
        val contentIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(message.publicTitle)
            .setContentText(message.publicBody)
            .build()

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(message.title)
            .setContentText(message.body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(message.channel == MessageChannel.UPDATES)
            .setCategory(if (message.channel == MessageChannel.ALERTS) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (message.channel == MessageChannel.ALERTS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(if (showAmountsOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()

        return try {
            // One slot per channel: each update replaces the previous one instead of stacking.
            NotificationManagerCompat.from(context).notify(
                if (message.channel == MessageChannel.ALERTS) ID_ALERT else ID_UPDATE,
                notification,
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        private const val ID_UPDATE = 1001
        private const val ID_ALERT = 1002
    }
}

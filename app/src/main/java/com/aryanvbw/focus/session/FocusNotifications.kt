package com.aryanvbw.focus.session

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
import com.aryanvbw.focus.R
import com.aryanvbw.focus.ui.SplashActivity
import com.aryanvbw.focus.ui.theme.paletteContext
import com.aryanvbw.focus.ui.theme.themeColor

/**
 * One quiet, ongoing notification while a focus session runs. The system draws the
 * countdown (chronometer) and removes the notification at the end, so no service is needed.
 * A second, one-off notification says when protection stops during Focus Mode.
 */
object FocusNotifications {
    private const val CHANNEL = "focus_session"
    private const val ID = 4201
    private const val ALERT_CHANNEL = "protection_alerts"
    private const val ALERT_ID = 4202

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun showSession(context: Context, endAt: Long, minutes: Int) {
        if (!canPost(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setColor(context.paletteContext().themeColor(R.attr.fxBrand))
            .setContentTitle(context.getString(R.string.session_notification_title, minutes))
            .setContentText(context.getString(R.string.session_notification_text))
            .setWhen(endAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter((endAt - System.currentTimeMillis()).coerceAtLeast(1000L))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between canPost() and here; the session still runs.
        }
    }

    fun cancelSession(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }

    /** Protection stopped while Focus Mode is on; tapping opens Focus to turn it back on. */
    fun showProtectionStopped(context: Context) {
        if (!canPost(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(ALERT_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    ALERT_CHANNEL, context.getString(R.string.protection_stopped_channel), NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.protection_stopped_channel_description)
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setColor(context.paletteContext().themeColor(R.attr.fxBrand))
            .setContentTitle(context.getString(R.string.protection_stopped_title))
            .setContentText(context.getString(R.string.protection_stopped_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.protection_stopped_text)))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ALERT_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancelProtectionStopped(context: Context) {
        NotificationManagerCompat.from(context).cancel(ALERT_ID)
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.session_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.session_channel_description)
                setShowBadge(false)
            }
        )
    }
}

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
 * Focus's one notification: an alert when protection stops while Focus Mode is on.
 */
object FocusNotifications {
    private const val ALERT_CHANNEL = "protection_alerts"
    private const val ALERT_ID = 4202

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** Removes the countdown notification and channel that focus sessions used before. */
    fun removeSessionLeftovers(context: Context) {
        NotificationManagerCompat.from(context).cancel(4201)
        context.getSystemService(NotificationManager::class.java).deleteNotificationChannel("focus_session")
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

}

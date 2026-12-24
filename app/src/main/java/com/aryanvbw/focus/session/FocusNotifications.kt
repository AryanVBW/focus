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

/**
 * One quiet, ongoing notification while a focus session runs. The system draws the
 * countdown (chronometer) and removes the notification at the end, so no service is needed.
 */
object FocusNotifications {
    private const val CHANNEL = "focus_session"
    private const val ID = 4201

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
            .setColor(ContextCompat.getColor(context, R.color.iris_500))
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

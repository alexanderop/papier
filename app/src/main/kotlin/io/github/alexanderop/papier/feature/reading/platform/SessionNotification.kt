package io.github.alexanderop.papier.feature.reading.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import io.github.alexanderop.papier.MainActivity
import io.github.alexanderop.papier.R
import io.github.alexanderop.papier.app.elm.SessionNotice

/**
 * The running session on the lock screen and in the shade. The system draws the clock from the start time, so nothing
 * of the app has to stay awake while somebody reads.
 */
object SessionNotification {
    private const val CHANNEL = "session"
    private const val ID = 1

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, notice: SessionNotice) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reading session", NotificationManager.IMPORTANCE_LOW).apply { description = "The clock of a running session" })
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_SESSION).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_papier).setContentTitle(notice.title).setContentText(notice.text)
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STOPWATCH)
                .setShowWhen(notice.running).setUsesChronometer(notice.running).setWhen(notice.startedAt)
                .build(),
        )
    }

    fun hide(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}

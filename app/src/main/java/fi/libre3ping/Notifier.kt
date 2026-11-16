package fi.libre3ping

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import fi.libre3ping.llu.Reading
import java.time.Instant
import java.time.ZoneId

/** Ilmoituskanava ja ilmoituksen muodostus. Yksi ilmoitus kerrallaan. */
class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tuntilukema",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Tuorein verensokeriarvo valitun ilmoitusvälin mukaan"
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    fun showReading(reading: Reading, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) =
        show(NotificationText.forReading(reading, now, zone))

    fun showError(reason: String) = show(NotificationText.forError(reason))

    private fun show(content: NotificationContent) {
        if (!canNotify()) return
        ensureChannel()
        val tap = PendingIntent.getActivity(
            context,
            0,
            Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_glucose)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(tap)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_refresh),
                    "Hae nyt",
                    FetchNowReceiver.pendingIntent(context),
                ).build(),
            )
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setCategory(Notification.CATEGORY_STATUS)
        applyLockScreenVisibility(builder)
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun applyLockScreenVisibility(builder: Notification.Builder) {
        if (context.app.settings.showOnLockScreen) {
            builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        } else {
            builder.setVisibility(Notification.VISIBILITY_PRIVATE)
            builder.setPublicVersion(
                Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_glucose)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText("Avaa lukitus nähdäksesi lukeman")
                    .build(),
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "hourly_glucose"
        private const val NOTIFICATION_ID = 1
    }
}

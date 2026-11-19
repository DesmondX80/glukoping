package fi.glukoping

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import fi.glukoping.llu.Reading
import java.time.Instant
import java.time.ZoneId

/**
 * Kotinäytön widget, joka näyttää uusimman lukeman. Kun widget on näytöllä,
 * haun tulos (myös virhe) näytetään siinä eikä ilmoituksena. Kun viimeinen
 * widget poistetaan, ilmoitukset palaavat ja tallennettu lukema poistetaan.
 */
class GlucoseWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        // Widget korvaa ilmoituksen: vanha ilmoitus pois ja tuore arvo heti.
        context.getSystemService(NotificationManager::class.java).cancelAll()
        FetchWorker.enqueue(context, System.currentTimeMillis())
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids)
    }

    override fun onDisabled(context: Context) {
        // Pika-asetusruutu käyttää samaa lukemaa; se poistaa lukeman itse.
        if (!GlucoseTile.isAdded(context)) {
            context.app.credentials.lastReading = null
            context.app.settings.widgetError = null
        }
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(staleIntent(context))
        alarms.cancel(sensorIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) refresh(context) else super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_REFRESH = "fi.glukoping.WIDGET_REFRESH"
        private const val REQUEST_STALE = 0
        private const val REQUEST_SENSOR = 1

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, GlucoseWidget::class.java))

        /** Onko ainakin yksi widget näytöllä. */
        fun isActive(context: Context): Boolean = ids(context).isNotEmpty()

        fun showReading(context: Context, reading: Reading) {
            context.app.credentials.lastReading = reading
            context.app.settings.widgetError = null
            refresh(context)
            scheduleStaleRefresh(context, reading)
            scheduleSensorRefresh(context, reading)
        }

        fun showError(context: Context, reason: String) {
            context.app.settings.widgetError = reason
            refresh(context)
        }

        fun refresh(context: Context) {
            render(context, AppWidgetManager.getInstance(context), ids(context))
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val content = WidgetText.render(
                context.app.credentials.lastReading,
                context.app.settings.widgetError,
                Instant.now(),
                ZoneId.systemDefault(),
                fetching = context.app.settings.widgetFetching,
                rangeColor = context.app.settings.widgetRangeColor,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_glucose).apply {
                setTextViewText(R.id.widget_value, content.value)
                setTextViewText(R.id.widget_detail, content.detail)
                // Väri resurssina, jotta tumma teema ratkeaa launcherissa.
                setColorStateList(
                    R.id.widget_value,
                    "setTextColor",
                    when (content.level) {
                        GlucoseLevel.NORMAL -> R.color.widget_text_normal
                        GlucoseLevel.HIGH -> R.color.widget_text_warning
                        GlucoseLevel.CRITICAL -> R.color.widget_text_critical
                        null -> if (content.fresh) R.color.widget_text else R.color.widget_text_dim
                    },
                )
                setColorStateList(
                    R.id.widget_detail,
                    "setTextColor",
                    if (content.sensorEnded) R.color.widget_text_warning else R.color.widget_text_dim,
                )
                // Napautus hakee uuden lukeman (Hae nyt).
                setOnClickPendingIntent(R.id.widget_root, FetchNowReceiver.pendingIntent(context))
            }
            manager.updateAppWidget(ids, views)
        }

        /**
         * Piirtää widgetin uudelleen, kun lukema vanhenee, jotta arvo ei
         * näytä tuoreelta seuraavaan hakuun asti. Epätarkka hälytys riittää.
         */
        private fun scheduleStaleRefresh(context: Context, reading: Reading) {
            scheduleRefresh(context, reading.measuredAt.plus(NotificationText.FRESH_LIMIT), staleIntent(context))
        }

        /**
         * Piirtää widgetin uudelleen sensorin päättyessä, jotta vaihtokehotus
         * näkyy heti eikä vasta seuraavan haun jälkeen.
         */
        private fun scheduleSensorRefresh(context: Context, reading: Reading) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val end = reading.sensorEndsAt ?: return alarms.cancel(sensorIntent(context))
            scheduleRefresh(context, end, sensorIntent(context))
        }

        private fun scheduleRefresh(context: Context, at: Instant, intent: PendingIntent) {
            if (at.toEpochMilli() <= System.currentTimeMillis()) return
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC, at.toEpochMilli(), intent)
        }

        private fun staleIntent(context: Context): PendingIntent = refreshIntent(context, REQUEST_STALE)

        private fun sensorIntent(context: Context): PendingIntent = refreshIntent(context, REQUEST_SENSOR)

        private fun refreshIntent(context: Context, requestCode: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, GlucoseWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

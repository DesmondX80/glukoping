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
        context.getSystemService(AlarmManager::class.java).cancel(staleIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) refresh(context) else super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_REFRESH = "fi.glukoping.WIDGET_REFRESH"

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, GlucoseWidget::class.java))

        /** Onko ainakin yksi widget näytöllä. */
        fun isActive(context: Context): Boolean = ids(context).isNotEmpty()

        fun showReading(context: Context, reading: Reading) {
            context.app.credentials.lastReading = reading
            context.app.settings.widgetError = null
            refresh(context)
            scheduleStaleRefresh(context, reading)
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
            val at = reading.measuredAt.plus(NotificationText.FRESH_LIMIT).toEpochMilli()
            if (at <= System.currentTimeMillis()) return
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC, at, staleIntent(context))
        }

        private fun staleIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, GlucoseWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

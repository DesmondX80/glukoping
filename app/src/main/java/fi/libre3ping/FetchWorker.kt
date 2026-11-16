package fi.libre3ping

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import fi.libre3ping.llu.LluException
import fi.libre3ping.llu.Reading
import java.time.Instant
import java.time.ZoneId

/**
 * Hakee lukeman LluClientilla ja välittää tuloksen Notifierille, tai
 * GlucoseWidgetille, jos widget on näytöllä. Jokainen ilmoitusaika (oletus :00 ja :30)
 * tuottaa arvon, vanhentuneen lukeman tai virheilmoituksen.
 *
 * Työllä ei ole NetworkType.CONNECTED -rajoitetta, vaikka speksi sitä
 * ehdotti: rajoitteella työ ei käynnistyisi lainkaan ilman verkkoa, eikä
 * lentotilassa tulisi virheilmoitusta. Verkon odotus hoidetaan HourlyFetchissä.
 */
class FetchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        fetch()
    } finally {
        // "Haetaan…" pois myös silloin, kun haku kaatuu.
        if (applicationContext.app.settings.widgetFetching) {
            applicationContext.app.settings.widgetFetching = false
            GlucoseWidget.refresh(applicationContext)
            GlucoseTile.update(applicationContext)
        }
    }

    private suspend fun fetch(): Result {
        val app = applicationContext.app
        val notifier = Notifier(applicationContext)
        val scheduledAt = Instant.ofEpochMilli(inputData.getLong(KEY_SCHEDULED_AT, System.currentTimeMillis()))
        val manual = inputData.getBoolean(KEY_MANUAL, false)

        fun finish(result: String): Result {
            app.settings.recordFetch(System.currentTimeMillis(), result)
            return Result.success()
        }

        // Widgetin ollessa näytöllä ilmoituksia ei näytetä; tulos menee widgetiin.
        val widget = GlucoseWidget.isActive(applicationContext)
        // Pika-asetusruutu ei korvaa ilmoitusta, mutta saa saman tuloksen.
        val tile = GlucoseTile.isAdded(applicationContext)
        fun showReading(reading: Reading, now: Instant) {
            if (widget) {
                GlucoseWidget.showReading(applicationContext, reading)
            } else {
                notifier.showReading(reading, now)
                if (tile) {
                    app.credentials.lastReading = reading
                    app.settings.widgetError = null
                }
            }
            GlucoseTile.update(applicationContext)
        }
        fun showError(reason: String) {
            if (widget) GlucoseWidget.showError(applicationContext, reason) else notifier.showError(reason)
            if (tile) app.settings.widgetError = reason
            GlucoseTile.update(applicationContext)
        }

        val settings = app.settings
        // Hiljainen aika koskee ajastettuja ilmoituksia, ei widgetiä eikä käsin pyydettyä hakua.
        if (settings.quietHours.skipsFetch(
                scheduledAt.atZone(ZoneId.systemDefault()).toLocalTime(),
                enabled = settings.quietEnabled,
                widget = widget,
                manual = manual,
            )
        ) {
            return finish("Hiljainen aika, ei haettu")
        }

        val email = app.credentials.email
        val password = app.credentials.password
        if (email.isNullOrEmpty() || password.isNullOrEmpty()) {
            showError("Tunnukset puuttuvat, syötä ne asetuksista")
            return finish("Tunnukset puuttuvat")
        }

        app.settings.blockReason?.let { reason ->
            // Ei uusia kirjautumisyrityksiä (tilin lukitus), mutta tunti ei ohitu hiljaa.
            showError(reason)
            return finish("$reason (ei yritetty)")
        }

        val fetch = HourlyFetch(fetch = { app.llu.fetchLatest(email, password) })
        return when (val result = fetch.run(deadline = scheduledAt.plus(HourlyFetch.graceFor(settings.interval)))) {
            is FetchResult.Success -> {
                val now = Instant.now()
                showReading(result.reading, now)
                finish(if (NotificationText.isFresh(result.reading, now)) "Onnistui" else "Lukema vanha")
            }
            is FetchResult.Failure -> {
                if (result.blocking) app.settings.blockReason = result.reason
                (result.cause as? LluException.Parse)?.let {
                    // Vain rakenne: avaimet ja tyypit, ei arvoja.
                    Log.w(TAG, "Vastauksen rakenne: ${it.structure}")
                }
                showError(result.reason)
                finish(result.reason)
            }
        }
    }

    companion object {
        private const val TAG = "FetchWorker"
        private const val WORK_NAME = "hourly_fetch"
        const val KEY_SCHEDULED_AT = "scheduled_at"
        const val KEY_MANUAL = "manual"

        /**
         * Ajastettu haku korvaa käynnissä olevan. Käsin pyydetty haku (Hae nyt)
         * ei keskeytä käynnissä olevaa, jolloin toistuvat napautukset eivät
         * käynnistä rinnakkaisia hakuja eivätkä katkaise uudelleenyrityksiä.
         */
        fun enqueue(context: Context, scheduledAt: Long, manual: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<FetchWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(workDataOf(KEY_SCHEDULED_AT to scheduledAt, KEY_MANUAL to manual))
                .build()
            val policy = if (manual) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        }

        /** Hae nyt: ilmoituksen painike ja widgetin napautus. Ajastusketju ei muutu. */
        fun fetchNow(context: Context) {
            if (GlucoseWidget.isActive(context) || GlucoseTile.isAdded(context)) {
                context.app.settings.widgetFetching = true
                GlucoseWidget.refresh(context)
                GlucoseTile.update(context)
            }
            enqueue(context, System.currentTimeMillis(), manual = true)
        }
    }
}

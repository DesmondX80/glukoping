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

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val notifier = Notifier(applicationContext)
        val scheduledAt = Instant.ofEpochMilli(inputData.getLong(KEY_SCHEDULED_AT, System.currentTimeMillis()))

        fun finish(result: String): Result {
            app.settings.recordFetch(System.currentTimeMillis(), result)
            return Result.success()
        }

        // Widgetin ollessa näytöllä ilmoituksia ei näytetä; tulos menee widgetiin.
        val widget = GlucoseWidget.isActive(applicationContext)
        fun showReading(reading: Reading, now: Instant) =
            if (widget) GlucoseWidget.showReading(applicationContext, reading) else notifier.showReading(reading, now)
        fun showError(reason: String) =
            if (widget) GlucoseWidget.showError(applicationContext, reason) else notifier.showError(reason)

        val settings = app.settings
        // Hiljainen aika koskee ilmoituksia. Widget päivittyy silloinkin, koska se ei häiritse.
        if (!widget && settings.quietEnabled &&
            settings.quietHours.contains(scheduledAt.atZone(ZoneId.systemDefault()).toLocalTime())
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

        fun enqueue(context: Context, scheduledAt: Long) {
            val request = OneTimeWorkRequestBuilder<FetchWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(workDataOf(KEY_SCHEDULED_AT to scheduledAt))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

package fi.libre3ping

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import fi.libre3ping.llu.LluException

/** Hakee lukeman LluClientilla ja välittää tuloksen Notifierille. */
class FetchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val notifier = Notifier(applicationContext)
        val email = app.credentials.email
        val password = app.credentials.password
        if (email.isNullOrEmpty() || password.isNullOrEmpty()) {
            notifier.showError("Tunnukset puuttuvat, syötä ne asetuksista")
            app.settings.recordFetch(System.currentTimeMillis(), "Tunnukset puuttuvat")
            return Result.success()
        }
        try {
            val reading = app.llu.fetchLatest(email, password)
            notifier.showReading(reading)
            app.settings.recordFetch(System.currentTimeMillis(), "Onnistui")
        } catch (e: LluException) {
            notifier.showError(e.message.orEmpty())
            app.settings.recordFetch(System.currentTimeMillis(), e.message.orEmpty())
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "hourly_fetch"
        const val KEY_SCHEDULED_AT = "scheduled_at"

        fun enqueue(context: Context, scheduledAt: Long) {
            val request = OneTimeWorkRequestBuilder<FetchWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_SCHEDULED_AT to scheduledAt))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

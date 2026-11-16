package fi.libre3ping

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Tarkistaa 15 minuutin välein, että ajastusketju on kunnossa
 * ([ChainWatch]), ja asettaa hälytyksen tarvittaessa uudelleen.
 * Sama tarkistus ajetaan, kun sovellus avataan.
 */
class WatchdogWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        ensure(applicationContext)
        return Result.success()
    }

    companion object {
        private const val TAG = "WatchdogWorker"
        private const val WORK_NAME = "chain_watchdog"

        fun ensure(context: Context, now: Instant = Instant.now()) {
            val settings = context.app.settings
            val action = ChainWatch.check(
                now = now,
                enabled = settings.enabled,
                nextAlarmAt = settings.nextAlarmAt.takeIf { it > 0 }?.let(Instant::ofEpochMilli),
                alarmPending = HourlyScheduler.isAlarmPending(context),
            )
            if (action is ChainWatch.Action.Reschedule) {
                action.missedAt?.let { settings.recordMissed(it.toEpochMilli()) }
                Log.i(TAG, if (action.missedAt != null) "Ilmoitusaika jäi väliin, ketju palautettu" else "Ketju palautettu")
                HourlyScheduler.schedule(context, now)
            }
        }

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}

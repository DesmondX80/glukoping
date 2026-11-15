package fi.libre3ping

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Hälytyksen lauetessa ajastaa ensin seuraavan ja käynnistää vasta sitten haun. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduledAt = intent.getLongExtra(HourlyScheduler.EXTRA_SCHEDULED_AT, System.currentTimeMillis())
        // Ensin seuraava hälytys, jotta ketju ei katkea, vaikka haku kaatuisi.
        HourlyScheduler.schedule(context)
        FetchWorker.enqueue(context, scheduledAt)
    }
}

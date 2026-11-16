package fi.libre3ping

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Hae nyt -painike ilmoituksessa ja widgetin napautus. */
class FetchNowReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FetchWorker.fetchNow(context)
    }

    companion object {
        fun pendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, FetchNowReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

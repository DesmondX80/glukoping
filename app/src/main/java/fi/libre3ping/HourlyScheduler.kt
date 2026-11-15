package fi.libre3ping

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Laskee seuraavan ilmoitusajan (:00 tai :30) ja asettaa tarkan hälytyksen. */
object HourlyScheduler {
    const val EXTRA_SCHEDULED_AT = "scheduled_at"

    /** Ilmoitusväli. Ajat tasataan tasatunnista: :00 ja :30. */
    val INTERVAL: Duration = Duration.ofMinutes(30)

    /**
     * Seuraava ilmoitusaika laitteen aikavyöhykkeessä. ZonedDateTime.plus
     * lisää ajan aikajanalla, joten kesä- ja talviajan vaihto menee oikein.
     */
    fun nextSlot(now: ZonedDateTime): ZonedDateTime {
        var t = now.truncatedTo(ChronoUnit.HOURS)
        while (!t.isAfter(now)) t = t.plus(INTERVAL)
        return t
    }

    fun nextSlot(now: Instant, zone: ZoneId): Instant = nextSlot(now.atZone(zone)).toInstant()

    /** Asettaa hälytyksen seuraavalle ilmoitusajalle, tai peruu sen, jos pingi on pois. */
    fun schedule(context: Context, now: Instant = Instant.now()) {
        val settings = context.app.settings
        if (!settings.enabled) {
            cancel(context)
            return
        }
        val at = nextSlot(now, ZoneId.systemDefault())
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                at.toEpochMilli(),
                pendingIntent(context, at.toEpochMilli()),
            )
            settings.nextAlarmAt = at.toEpochMilli()
        } catch (e: SecurityException) {
            // Tarkkojen hälytysten lupa puuttuu; asetusnäkymä näyttää varoituksen.
            settings.nextAlarmAt = 0
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, 0))
        context.app.settings.nextAlarmAt = 0
    }

    fun canScheduleExact(context: Context): Boolean =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pendingIntent(context: Context, scheduledAt: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_SCHEDULED_AT, scheduledAt),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

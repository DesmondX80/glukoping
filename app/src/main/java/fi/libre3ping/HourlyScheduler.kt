package fi.libre3ping

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Laskee seuraavan ilmoitusajan käyttäjän valitulla välillä ja asettaa tarkan hälytyksen. */
object HourlyScheduler {
    const val EXTRA_SCHEDULED_AT = "scheduled_at"

    /** Oletusväli 30 min: ilmoitukset :00 ja :30. */
    const val DEFAULT_INTERVAL_MINUTES = 30
    const val MIN_INTERVAL_MINUTES = 1
    const val MAX_INTERVAL_MINUTES = 24 * 60

    /** Tekstikentän arvo minuutteina, tai null jos se ei ole sallitulla välillä. */
    fun parseInterval(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it in MIN_INTERVAL_MINUTES..MAX_INTERVAL_MINUTES }

    /**
     * Seuraava ilmoitusaika laitteen aikavyöhykkeessä. Ajat lasketaan
     * paikallisesta keskiyöstä [interval]in välein, ja jokainen vuorokausi
     * alkaa ilmoituksella klo 0.00. Väli lasketaan aikajanalla, joten 30 min
     * välillä ajat ovat :00 ja :30 myös kesä- ja talviajan vaihdon jälkeen.
     */
    fun nextSlot(now: ZonedDateTime, interval: Duration = Duration.ofMinutes(DEFAULT_INTERVAL_MINUTES.toLong())): ZonedDateTime {
        val zone = now.zone
        val midnight = now.toLocalDate().atStartOfDay(zone)
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
        val k = Duration.between(midnight, now).toMillis() / interval.toMillis() + 1
        val candidate = midnight.plus(interval.multipliedBy(k))
        return if (candidate.isBefore(nextMidnight)) candidate else nextMidnight
    }

    fun nextSlot(now: Instant, zone: ZoneId, interval: Duration): Instant =
        nextSlot(now.atZone(zone), interval).toInstant()

    /** Asettaa hälytyksen seuraavalle ilmoitusajalle, tai peruu sen, jos pingi on pois. */
    fun schedule(context: Context, now: Instant = Instant.now()) {
        val settings = context.app.settings
        if (!settings.enabled) {
            cancel(context)
            return
        }
        WatchdogWorker.enqueue(context)
        val at = nextSlot(now, ZoneId.systemDefault(), settings.interval)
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
        WatchdogWorker.cancel(context)
    }

    /** Onko hälytyksen PendingIntent järjestelmässä. Jos ei, hälytys ei ole asetettuna. */
    fun isAlarmPending(context: Context): Boolean =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) != null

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

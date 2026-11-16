package fi.libre3ping

import java.time.Duration
import java.time.Instant

/**
 * Ajastusketjun vahtikoira. Ketju on yksi kerrallaan uudelleen asetettava
 * hälytys, joten jos hälytys katoaa (pakotettu pysäytys, valmistajan
 * akunsäästö), ilmoitukset loppuisivat hiljaa. Puhdas päätösfunktio, jotta
 * sen voi testata ilman Androidia; kytkentä on [WatchdogWorker]issä.
 */
object ChainWatch {
    /**
     * Kuinka kauan erääntynyt hälytys saa vielä olla odottamassa, ennen kuin
     * se katsotaan väliin jääneeksi. Lepotila voi viivästää
     * setExactAndAllowWhileIdle-hälytystä useita minuutteja.
     */
    val MISSED_TOLERANCE: Duration = Duration.ofMinutes(10)

    sealed interface Action {
        /** Ketju kunnossa, tai pingi pois päältä. */
        data object Ok : Action

        /** Hälytys asetetaan uudelleen. [missedAt] on väliin jäänyt ilmoitusaika, jos sellainen oli. */
        data class Reschedule(val missedAt: Instant?) : Action
    }

    /**
     * @param nextAlarmAt tallennettu seuraava ilmoitusaika, null jos ei asetettu
     * @param alarmPending onko hälytyksen PendingIntent järjestelmässä. Jos ei,
     *   hälytys ei varmasti ole asetettuna. Jos on, hälytys voi silti puuttua.
     */
    fun check(now: Instant, enabled: Boolean, nextAlarmAt: Instant?, alarmPending: Boolean): Action {
        if (!enabled) return Action.Ok
        if (nextAlarmAt == null) return Action.Reschedule(missedAt = null)
        val due = !now.isBefore(nextAlarmAt)
        // Lauennut hälytys olisi jo asettanut seuraavan (AlarmReceiver), joten
        // erääntynyt aika tarkoittaa, ettei hälytys lauennut.
        if (due && (!alarmPending || now.isAfter(nextAlarmAt.plus(MISSED_TOLERANCE)))) {
            return Action.Reschedule(missedAt = nextAlarmAt)
        }
        if (!alarmPending) return Action.Reschedule(missedAt = null)
        return Action.Ok
    }
}

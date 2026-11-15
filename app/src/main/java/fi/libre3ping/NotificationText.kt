package fi.libre3ping

import fi.libre3ping.llu.Reading
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Ilmoituksen otsikko ja teksti. Puhdas funktio, jotta sen voi testata. */
data class NotificationContent(val title: String, val text: String)

object NotificationText {
    /** Tätä vanhempi lukema ei ole tuore. */
    val FRESH_LIMIT: Duration = Duration.ofMinutes(10)

    const val ERROR_TITLE = "Verensokerin haku epäonnistui"

    fun isFresh(reading: Reading, now: Instant): Boolean =
        Duration.between(reading.measuredAt, now) < FRESH_LIMIT

    fun forReading(reading: Reading, now: Instant, zone: ZoneId): NotificationContent {
        val value = "${Format.mmol(reading.mmol)} mmol/l"
        val time = Format.time(reading.measuredAt, zone)
        return if (isFresh(reading, now)) {
            val arrow = Format.trendArrow(reading.trendArrow)?.let { " $it" }.orEmpty()
            NotificationContent("$value$arrow", "Mitattu $time · ${Format.age(reading.measuredAt, now)}")
        } else {
            NotificationContent("Ei tuoretta lukemaa", "Viimeisin $value klo $time")
        }
    }

    fun forError(reason: String): NotificationContent = NotificationContent(ERROR_TITLE, reason)
}

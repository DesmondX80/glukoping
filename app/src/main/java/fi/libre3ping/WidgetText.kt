package fi.libre3ping

import fi.libre3ping.llu.Reading
import java.time.Instant
import java.time.ZoneId

/**
 * Widgetin sisältö. [fresh] = false piirretään himmennettynä ilman
 * trendinuolta, jotta vanhaa arvoa ei näytetä tuoreena.
 */
data class WidgetContent(val value: String, val detail: String, val fresh: Boolean)

/** Widgetin teksti. Puhdas funktio, jotta sen voi testata. */
object WidgetText {
    const val NO_VALUE = "–"
    const val FETCHING = "Haetaan…"

    /**
     * [error] on viimeisimmän haun virhe, tai null jos haku onnistui. Virheen
     * jälkeen näytetty lukema on edellisen haun, joten se ei ole tuore.
     * [fetching] = käsin pyydetty haku on käynnissä: arvo ja sen tuoreus
     * pysyvät ennallaan, mutta alarivi kertoo haun olevan kesken.
     */
    fun render(reading: Reading?, error: String?, now: Instant, zone: ZoneId, fetching: Boolean = false): WidgetContent {
        val content = content(reading, error, now, zone)
        return if (fetching) content.copy(detail = FETCHING) else content
    }

    private fun content(reading: Reading?, error: String?, now: Instant, zone: ZoneId): WidgetContent {
        if (reading == null) return WidgetContent(NO_VALUE, error ?: FETCHING, fresh = false)
        val value = Format.mmol(reading.mmol)
        val time = Format.time(reading.measuredAt, zone)
        return when {
            error != null -> WidgetContent(value, "$error · klo $time", fresh = false)
            NotificationText.isFresh(reading, now) -> {
                val arrow = Format.trendArrow(reading.trendArrow)?.let { " $it" }.orEmpty()
                WidgetContent("$value$arrow", "Mitattu $time", fresh = true)
            }
            else -> WidgetContent(value, "Ei tuore · klo $time", fresh = false)
        }
    }
}

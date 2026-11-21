package fi.glukoping

import fi.glukoping.llu.Reading
import java.time.Instant
import java.time.ZoneId

/**
 * Widgetin sisältö. [fresh] = false piirretään himmennettynä ilman
 * trendinuolta, jotta vanhaa arvoa ei näytetä tuoreena. [level] määrää
 * arvon värin; se voi olla muu kuin null vain tuoreelle lukemalle.
 * [sensorEnded] = alarivi kertoo sensorin vaihdosta ja piirretään varoitusvärillä.
 */
data class WidgetContent(
    val value: String,
    val detail: String,
    val fresh: Boolean,
    val level: GlucoseLevel? = null,
    val sensorEnded: Boolean = false,
)

/** Arvon väriluokka: vihreä, oranssi tai punainen. */
enum class GlucoseLevel { NORMAL, HIGH, CRITICAL }

/** Widgetin teksti. Puhdas funktio, jotta sen voi testata. */
object WidgetText {
    const val NO_VALUE = "–"
    const val FETCHING = "Haetaan…"
    const val SENSOR_ENDED = "Vaihda sensori"

    /**
     * Onko lukeman sensori oikeasti päättynyt hetkellä [now]. Laskennallinen
     * päättymisaika (aktivointi + 14 vrk) ei yksin riitä, koska sensori voi
     * toimia pidempään (esim. Libre 3 Plus 15 vrk). Siksi lisäksi vaaditaan,
     * että haku onnistui ([error] on null) mutta lukema ei ole tuore, eli
     * sensori on lakannut lähettämästä arvoja.
     */
    fun sensorEnded(reading: Reading?, error: String?, now: Instant): Boolean =
        reading != null && error == null &&
            reading.sensorEndsAt?.let { !now.isBefore(it) } == true &&
            !NotificationText.isFresh(reading, now)

    /**
     * Värirajat (mmol/l): alle [LOW] punainen, [LOW]–[HIGH] (ei mukaan) vihreä,
     * [HIGH]–[CRITICAL_HIGH] oranssi ja yli [CRITICAL_HIGH] punainen.
     */
    const val LOW = 4.0
    const val HIGH = 10.0
    const val CRITICAL_HIGH = 15.0

    /** Luokitellaan näytettävä (yhden desimaalin) arvo, jotta väri vastaa tekstiä. */
    fun level(mmol: Double): GlucoseLevel {
        val shown = Math.round(mmol * 10) / 10.0
        return when {
            shown < LOW || shown > CRITICAL_HIGH -> GlucoseLevel.CRITICAL
            shown >= HIGH -> GlucoseLevel.HIGH
            else -> GlucoseLevel.NORMAL
        }
    }

    /**
     * [error] on viimeisimmän haun virhe, tai null jos haku onnistui. Virheen
     * jälkeen näytetty lukema on edellisen haun, joten se ei ole tuore.
     * [fetching] = käsin pyydetty haku on käynnissä: arvo ja sen tuoreus
     * pysyvät ennallaan, mutta alarivi kertoo haun olevan kesken.
     * [rangeColor] = arvon väritys käytössä (AppSettings.widgetRangeColor).
     * Päättynyt sensori ([sensorEnded]) korvaa alarivin tilatekstin tekstillä
     * [SENSOR_ENDED]; mittausaika jää näkyviin.
     */
    fun render(
        reading: Reading?,
        error: String?,
        now: Instant,
        zone: ZoneId,
        fetching: Boolean = false,
        rangeColor: Boolean = false,
    ): WidgetContent {
        var content = content(reading, error, now, zone)
        if (rangeColor && content.fresh && reading != null) {
            content = content.copy(level = level(reading.mmol))
        }
        if (reading != null && sensorEnded(reading, error, now)) {
            val time = Format.time(reading.measuredAt, zone)
            content = content.copy(detail = "$SENSOR_ENDED · klo $time", sensorEnded = true)
        }
        return if (fetching) content.copy(detail = FETCHING, sensorEnded = false) else content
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

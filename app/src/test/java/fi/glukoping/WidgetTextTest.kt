package fi.glukoping

import fi.glukoping.llu.Reading
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WidgetTextTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val measured = Instant.parse("2026-11-15T12:59:00Z") // 14.59 Helsingissä

    private fun reading(trend: Int? = 3, mmol: Double = 6.4) = Reading(mmol, trend, measured)

    private fun level(mmol: Double, rangeColor: Boolean = true, now: Instant = measured.plusSeconds(60), error: String? = null) =
        WidgetText.render(reading(mmol = mmol), error, now, zone, rangeColor = rangeColor).level

    @Test
    fun freshReadingShowsArrowAndTime() {
        val c = WidgetText.render(reading(), null, measured.plusSeconds(60), zone)
        assertEquals(WidgetContent("6,4 →", "Mitattu 14.59", fresh = true), c)
    }

    @Test
    fun unknownTrendIsOmitted() {
        assertEquals("6,4", WidgetText.render(reading(trend = null), null, measured, zone).value)
    }

    @Test
    fun staleReadingIsMarkedAndHasNoArrow() {
        val c = WidgetText.render(reading(), null, measured.plusSeconds(10 * 60), zone)
        assertEquals(WidgetContent("6,4", "Ei tuore · klo 14.59", fresh = false), c)
    }

    @Test
    fun errorKeepsPreviousValueAsStale() {
        val c = WidgetText.render(reading(), "Ei verkkoyhteyttä", measured.plusSeconds(60), zone)
        assertEquals(WidgetContent("6,4", "Ei verkkoyhteyttä · klo 14.59", fresh = false), c)
    }

    @Test
    fun noReadingYet() {
        assertEquals(WidgetContent("–", "Haetaan…", fresh = false), WidgetText.render(null, null, measured, zone))
        assertEquals(
            WidgetContent("–", "Väärä sähköposti tai salasana", fresh = false),
            WidgetText.render(null, "Väärä sähköposti tai salasana", measured, zone),
        )
    }

    @Test
    fun fetchingKeepsValueAndFreshness() {
        val fresh = WidgetText.render(reading(), null, measured.plusSeconds(60), zone, fetching = true)
        assertEquals(WidgetContent("6,4 →", "Haetaan…", fresh = true), fresh)
        val stale = WidgetText.render(reading(), "Ei verkkoyhteyttä", measured.plusSeconds(60), zone, fetching = true)
        assertEquals(WidgetContent("6,4", "Haetaan…", fresh = false), stale)
    }

    @Test
    fun rangeColorLevels() {
        assertEquals(GlucoseLevel.CRITICAL, level(3.9))
        assertEquals(GlucoseLevel.NORMAL, level(4.0))
        assertEquals(GlucoseLevel.NORMAL, level(6.4))
        assertEquals(GlucoseLevel.NORMAL, level(9.9))
        assertEquals(GlucoseLevel.HIGH, level(10.0))
        assertEquals(GlucoseLevel.HIGH, level(15.0))
        assertEquals(GlucoseLevel.CRITICAL, level(15.1))
    }

    @Test
    fun levelFollowsShownRounding() {
        assertEquals(GlucoseLevel.HIGH, level(9.96)) // näytetään 10,0
        assertEquals(GlucoseLevel.NORMAL, level(3.96)) // näytetään 4,0
        assertEquals(GlucoseLevel.HIGH, level(15.04)) // näytetään 15,0
    }

    @Test
    fun rangeColorIsOffByDefaultAndWhenDisabled() {
        assertEquals(null, WidgetText.render(reading(mmol = 12.0), null, measured, zone).level)
        assertEquals(null, level(12.0, rangeColor = false))
    }

    @Test
    fun staleOrErrorValueIsNeverWarningColored() {
        assertEquals(null, level(12.0, now = measured.plusSeconds(10 * 60)))
        assertEquals(null, level(3.0, error = "Ei verkkoyhteyttä"))
    }

    @Test
    fun fetchingKeepsWarningColor() {
        val c = WidgetText.render(reading(mmol = 12.0), null, measured, zone, fetching = true, rangeColor = true)
        assertEquals(WidgetContent("12,0 →", "Haetaan…", fresh = true, level = GlucoseLevel.HIGH), c)
    }

    private val sensorEnd = measured.plusSeconds(30 * 60)
    private fun sensorReading() = Reading(6.4, 3, measured, sensorEnd)

    @Test
    fun sensorNotEndedShowsNormalDetail() {
        val c = WidgetText.render(sensorReading(), null, sensorEnd.minusSeconds(1), zone)
        assertEquals(WidgetContent("6,4", "Ei tuore · klo 14.59", fresh = false), c)
    }

    @Test
    fun endedSensorReplacesDetail() {
        val c = WidgetText.render(sensorReading(), null, sensorEnd, zone)
        assertEquals(WidgetContent("6,4", "Vaihda sensori · klo 14.59", fresh = false, sensorEnded = true), c)
    }

    @Test
    fun errorHidesSensorNotice() {
        val c = WidgetText.render(sensorReading(), "Ei verkkoyhteyttä", sensorEnd.plusSeconds(60), zone)
        assertEquals("Ei verkkoyhteyttä · klo 14.59", c.detail)
        assertEquals(false, c.sensorEnded)
    }

    @Test
    fun workingSensorPastLifetimeIsNotEnded() {
        // Sensori lähettää yhä arvoja laskennallisen päättymisajan jälkeen (esim. Libre 3 Plus).
        val fresh = Reading(6.4, 3, sensorEnd.plusSeconds(3600), sensorEnd)
        val c = WidgetText.render(fresh, null, sensorEnd.plusSeconds(3660), zone)
        assertEquals(WidgetContent("6,4 →", "Mitattu 16.29", fresh = true), c)
    }

    @Test
    fun sensorEndsWhenReadingsStopAfterLifetime() {
        val last = Reading(6.4, 3, sensorEnd.plusSeconds(3600), sensorEnd)
        val now = last.measuredAt.plus(NotificationText.FRESH_LIMIT)
        val c = WidgetText.render(last, null, now, zone)
        assertEquals(WidgetContent("6,4", "Vaihda sensori · klo 16.29", fresh = false, sensorEnded = true), c)
    }

    @Test
    fun fetchingHidesSensorNotice() {
        val c = WidgetText.render(sensorReading(), null, sensorEnd, zone, fetching = true)
        assertEquals(WidgetContent("6,4", "Haetaan…", fresh = false), c)
    }

    @Test
    fun unknownSensorEndNeverEnds() {
        assertEquals(false, WidgetText.render(reading(), null, measured.plusSeconds(86400L * 30), zone).sensorEnded)
    }
}

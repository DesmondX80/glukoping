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

    private fun outOfRange(mmol: Double, rangeColor: Boolean = true, now: Instant = measured.plusSeconds(60), error: String? = null) =
        WidgetText.render(reading(mmol = mmol), error, now, zone, rangeColor = rangeColor).outOfRange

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
    fun rangeColorMarksLowAndHighFreshValues() {
        assertEquals(true, outOfRange(3.9))
        assertEquals(true, outOfRange(10.1))
        assertEquals(false, outOfRange(4.0))
        assertEquals(false, outOfRange(10.0))
        assertEquals(false, outOfRange(6.4))
    }

    @Test
    fun rangeColorIsOffByDefaultAndWhenDisabled() {
        assertEquals(false, WidgetText.render(reading(mmol = 12.0), null, measured, zone).outOfRange)
        assertEquals(false, outOfRange(12.0, rangeColor = false))
    }

    @Test
    fun staleOrErrorValueIsNeverWarningColored() {
        assertEquals(false, outOfRange(12.0, now = measured.plusSeconds(10 * 60)))
        assertEquals(false, outOfRange(3.0, error = "Ei verkkoyhteyttä"))
    }

    @Test
    fun fetchingKeepsWarningColor() {
        val c = WidgetText.render(reading(mmol = 12.0), null, measured, zone, fetching = true, rangeColor = true)
        assertEquals(WidgetContent("12,0 →", "Haetaan…", fresh = true, outOfRange = true), c)
    }
}

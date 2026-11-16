package fi.libre3ping

import fi.libre3ping.llu.Reading
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WidgetTextTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val measured = Instant.parse("2026-11-15T12:59:00Z") // 14.59 Helsingissä

    private fun reading(trend: Int? = 3) = Reading(6.4, trend, measured)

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
}

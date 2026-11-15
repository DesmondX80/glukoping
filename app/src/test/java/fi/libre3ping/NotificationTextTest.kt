package fi.libre3ping

import fi.libre3ping.llu.Reading
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class NotificationTextTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val measured = Instant.parse("2026-11-15T12:59:00Z") // 14.59 Helsingissä

    private fun reading(mmol: Double = 6.4, trend: Int? = 3) = Reading(mmol, trend, measured)

    @Test
    fun freshReading() {
        val c = NotificationText.forReading(reading(), measured.plusSeconds(60), zone)
        assertEquals("6,4 mmol/l →", c.title)
        assertEquals("Mitattu 14.59 · 1 min sitten", c.text)
    }

    @Test
    fun decimalCommaAndRounding() {
        val c = NotificationText.forReading(reading(mmol = 10.0), measured, zone)
        assertEquals("10,0 mmol/l →", c.title)
        assertEquals("5,7 mmol/l →", NotificationText.forReading(reading(mmol = 5.66), measured, zone).title)
    }

    @Test
    fun trendArrows() {
        val titles = (1..5).map { NotificationText.forReading(reading(trend = it), measured, zone).title.last() }
        assertEquals(listOf('↓', '↘', '→', '↗', '↑'), titles)
    }

    @Test
    fun unknownTrendIsOmitted() {
        assertEquals("6,4 mmol/l", NotificationText.forReading(reading(trend = null), measured, zone).title)
    }

    @Test
    fun freshLimitIsTenMinutes() {
        val justFresh = NotificationText.forReading(reading(), measured.plusSeconds(9 * 60 + 59), zone)
        assertEquals("6,4 mmol/l →", justFresh.title)

        val stale = NotificationText.forReading(reading(), measured.plusSeconds(10 * 60), zone)
        assertEquals("Ei tuoretta lukemaa", stale.title)
        assertEquals("Viimeisin 6,4 mmol/l klo 14.59", stale.text)
    }

    @Test
    fun errorText() {
        val c = NotificationText.forError("Ei verkkoyhteyttä")
        assertEquals("Verensokerin haku epäonnistui", c.title)
        assertEquals("Ei verkkoyhteyttä", c.text)
    }
}

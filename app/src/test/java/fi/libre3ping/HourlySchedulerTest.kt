package fi.libre3ping

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class HourlySchedulerTest {
    private val helsinki = ZoneId.of("Europe/Helsinki")

    private fun next(local: String): ZonedDateTime =
        HourlyScheduler.nextTopOfHour(ZonedDateTime.of(java.time.LocalDateTime.parse(local), helsinki))

    @Test
    fun exactlyOnTheHourGoesToNextHour() {
        assertEquals(ZonedDateTime.parse("2026-11-15T15:00+02:00[Europe/Helsinki]"), next("2026-11-15T14:00:00"))
    }

    @Test
    fun oneSecondBeforeTheHour() {
        assertEquals(ZonedDateTime.parse("2026-11-15T15:00+02:00[Europe/Helsinki]"), next("2026-11-15T14:59:59"))
    }

    @Test
    fun dayChange() {
        assertEquals(ZonedDateTime.parse("2026-11-16T00:00+02:00[Europe/Helsinki]"), next("2026-11-15T23:30:00"))
        assertEquals(ZonedDateTime.parse("2027-01-01T00:00+02:00[Europe/Helsinki]"), next("2026-12-31T23:59:59"))
    }

    @Test
    fun springForwardSkipsMissingHour() {
        // 29.3.2026 kello siirtyy 03.00 -> 04.00.
        val n = next("2026-03-29T02:30:00")
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), n.toInstant())
        assertEquals(4, n.hour)
    }

    @Test
    fun fallBackRepeatsHour() {
        // 25.10.2026 kello siirtyy 04.00 -> 03.00, joten kello 3 tulee kahdesti.
        val firstThree = ZonedDateTime.ofStrict(
            java.time.LocalDateTime.parse("2026-10-25T03:30:00"),
            java.time.ZoneOffset.ofHours(3),
            helsinki,
        )
        val n = HourlyScheduler.nextTopOfHour(firstThree)
        assertEquals(Instant.parse("2026-10-25T01:00:00Z"), n.toInstant()) // 03.00 talviaikaa
        assertEquals(3, n.hour)
        assertEquals(Instant.parse("2026-10-25T02:00:00Z"), HourlyScheduler.nextTopOfHour(n).toInstant())
    }

    @Test
    fun instantOverload() {
        assertEquals(
            Instant.parse("2026-11-15T13:00:00Z"),
            HourlyScheduler.nextTopOfHour(Instant.parse("2026-11-15T12:59:59Z"), helsinki),
        )
    }
}

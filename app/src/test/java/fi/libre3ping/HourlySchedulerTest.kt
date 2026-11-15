package fi.libre3ping

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class HourlySchedulerTest {
    private val helsinki = ZoneId.of("Europe/Helsinki")

    private fun next(local: String): ZonedDateTime =
        HourlyScheduler.nextSlot(ZonedDateTime.of(LocalDateTime.parse(local), helsinki))

    private fun at(local: String): ZonedDateTime = ZonedDateTime.of(LocalDateTime.parse(local), helsinki)

    @Test
    fun onTheHourGoesToHalfPast() {
        assertEquals(at("2026-11-15T14:30:00"), next("2026-11-15T14:00:00"))
    }

    @Test
    fun onTheHalfHourGoesToNextHour() {
        assertEquals(at("2026-11-15T15:00:00"), next("2026-11-15T14:30:00"))
    }

    @Test
    fun oneSecondBeforeSlots() {
        assertEquals(at("2026-11-15T14:30:00"), next("2026-11-15T14:29:59"))
        assertEquals(at("2026-11-15T15:00:00"), next("2026-11-15T14:59:59"))
    }

    @Test
    fun afternoonExample() {
        assertEquals(at("2026-11-15T16:30:00"), next("2026-11-15T16:24:05"))
    }

    @Test
    fun dayChange() {
        assertEquals(at("2026-11-16T00:00:00"), next("2026-11-15T23:45:00"))
        assertEquals(at("2027-01-01T00:00:00"), next("2026-12-31T23:59:59"))
    }

    @Test
    fun springForwardSkipsMissingHour() {
        // 29.3.2026 kello siirtyy 03.00 -> 04.00.
        assertEquals(Instant.parse("2026-03-29T00:30:00Z"), next("2026-03-29T02:10:00").toInstant())
        val n = next("2026-03-29T02:45:00")
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), n.toInstant())
        assertEquals(4, n.hour)
    }

    @Test
    fun fallBackRepeatsHour() {
        // 25.10.2026 kello siirtyy 04.00 -> 03.00, joten kello 3 tulee kahdesti.
        val firstThree = ZonedDateTime.ofStrict(LocalDateTime.parse("2026-10-25T03:45:00"), ZoneOffset.ofHours(3), helsinki)
        val n = HourlyScheduler.nextSlot(firstThree)
        assertEquals(Instant.parse("2026-10-25T01:00:00Z"), n.toInstant()) // 03.00 talviaikaa
        assertEquals(Instant.parse("2026-10-25T01:30:00Z"), HourlyScheduler.nextSlot(n).toInstant())
    }

    @Test
    fun instantOverload() {
        assertEquals(
            Instant.parse("2026-11-15T13:00:00Z"),
            HourlyScheduler.nextSlot(Instant.parse("2026-11-15T12:59:59Z"), helsinki),
        )
    }
}

package fi.libre3ping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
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
            HourlyScheduler.nextSlot(Instant.parse("2026-11-15T12:59:59Z"), helsinki, Duration.ofMinutes(30)),
        )
    }

    private fun next(local: String, minutes: Long): ZonedDateTime =
        HourlyScheduler.nextSlot(at(local), Duration.ofMinutes(minutes))

    @Test
    fun oneMinuteInterval() {
        assertEquals(at("2026-11-15T14:08:00"), next("2026-11-15T14:07:00", 1))
        assertEquals(at("2026-11-15T14:08:00"), next("2026-11-15T14:07:59", 1))
    }

    @Test
    fun fiveMinuteIntervalAlignsToClock() {
        assertEquals(at("2026-11-15T14:10:00"), next("2026-11-15T14:07:12", 5))
        assertEquals(at("2026-11-15T15:00:00"), next("2026-11-15T14:55:00", 5))
    }

    @Test
    fun oddIntervalCountsFromMidnight() {
        // 7 min: 14.00 = 120 * 7 min keskiyöstä, seuraava 14.07.
        assertEquals(at("2026-11-15T14:07:00"), next("2026-11-15T14:00:00", 7))
        // 45 min: 0.00, 0.45, 1.30, ...
        assertEquals(at("2026-11-15T01:30:00"), next("2026-11-15T00:46:00", 45))
    }

    @Test
    fun dayAlwaysStartsAtMidnight() {
        // 7 min: viimeinen aika 23.55 (205 * 7), sitten keskiyö eikä 0.02.
        assertEquals(at("2026-11-16T00:00:00"), next("2026-11-15T23:55:00", 7))
        // Kerran vuorokaudessa: aina seuraava keskiyö.
        assertEquals(at("2026-11-16T00:00:00"), next("2026-11-15T00:00:00", 24 * 60))
    }

    @Test
    fun hourlyIntervalAcrossSpringForward() {
        // 29.3.2026 kello 03.00 -> 04.00: kello 3 jää pois.
        val n = next("2026-03-29T02:10:00", 60)
        assertEquals(4, n.hour)
        assertEquals(0, n.minute)
    }

    @Test
    fun parseInterval() {
        assertEquals(1, HourlyScheduler.parseInterval("1"))
        assertEquals(15, HourlyScheduler.parseInterval(" 15 "))
        assertEquals(1440, HourlyScheduler.parseInterval("1440"))
        assertNull(HourlyScheduler.parseInterval("0"))
        assertNull(HourlyScheduler.parseInterval("1441"))
        assertNull(HourlyScheduler.parseInterval("7,5"))
        assertNull(HourlyScheduler.parseInterval(""))
    }
}

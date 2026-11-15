package fi.libre3ping.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class NextAlarmProgressTest {
    private val next = Instant.parse("2026-11-15T19:30:00Z")
    private val interval = Duration.ofMinutes(30)

    @Test
    fun eightMinutesLeftOfThirty() {
        val p = NextAlarmProgress.of(next.minusSeconds(8 * 60), next, interval)
        assertEquals(8, p.minutesLeft)
        assertEquals(22f / 30f, p.elapsedFraction, 0.001f)
    }

    @Test
    fun partialMinuteRoundsUp() {
        assertEquals(1, NextAlarmProgress.of(next.minusSeconds(30), next, interval).minutesLeft)
        assertEquals(8, NextAlarmProgress.of(next.minusSeconds(7 * 60 + 1), next, interval).minutesLeft)
    }

    @Test
    fun justAfterSlotIsEmptyRing() {
        val p = NextAlarmProgress.of(next.minus(interval), next, interval)
        assertEquals(30, p.minutesLeft)
        assertEquals(0f, p.elapsedFraction, 0.001f)
    }

    @Test
    fun pastAlarmIsClamped() {
        val p = NextAlarmProgress.of(next.plusSeconds(90), next, interval)
        assertEquals(0, p.minutesLeft)
        assertEquals(1f, p.elapsedFraction, 0.001f)
    }

    @Test
    fun shortSlotBeforeMidnightStartsPartlyFilled() {
        // 7 min välillä 23.55 -> 0.00 on vain 5 min; rengas lasketaan silti 7 minuutista.
        val p = NextAlarmProgress.of(next.minusSeconds(5 * 60), next, Duration.ofMinutes(7))
        assertEquals(5, p.minutesLeft)
        assertEquals(2f / 7f, p.elapsedFraction, 0.001f)
    }
}

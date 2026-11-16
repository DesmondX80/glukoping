package fi.libre3ping

import fi.libre3ping.ChainWatch.Action
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ChainWatchTest {
    private val next = Instant.parse("2026-11-16T12:30:00Z")

    private fun check(now: String, nextAlarmAt: Instant? = next, pending: Boolean = true, enabled: Boolean = true) =
        ChainWatch.check(Instant.parse(now), enabled, nextAlarmAt, pending)

    @Test
    fun disabledIsAlwaysOk() {
        assertEquals(Action.Ok, check("2026-11-16T14:00:00Z", pending = false, enabled = false))
        assertEquals(Action.Ok, check("2026-11-16T14:00:00Z", nextAlarmAt = null, enabled = false))
    }

    @Test
    fun futureAlarmPendingIsOk() {
        assertEquals(Action.Ok, check("2026-11-16T12:20:00Z"))
    }

    @Test
    fun notScheduledIsRescheduledWithoutMiss() {
        assertEquals(Action.Reschedule(null), check("2026-11-16T12:20:00Z", nextAlarmAt = null))
    }

    @Test
    fun futureAlarmNotPendingIsRescheduledWithoutMiss() {
        // Esim. pakotettu pysäytys ennen ilmoitusaikaa.
        assertEquals(Action.Reschedule(null), check("2026-11-16T12:20:00Z", pending = false))
    }

    @Test
    fun dueAlarmStillPendingWithinToleranceIsOk() {
        // Lepotila voi viivästää hälytystä.
        assertEquals(Action.Ok, check("2026-11-16T12:30:00Z"))
        assertEquals(Action.Ok, check("2026-11-16T12:40:00Z"))
    }

    @Test
    fun dueAlarmPendingPastToleranceIsMissed() {
        assertEquals(Action.Reschedule(next), check("2026-11-16T12:40:01Z"))
    }

    @Test
    fun dueAlarmNotPendingIsMissedImmediately() {
        assertEquals(Action.Reschedule(next), check("2026-11-16T12:30:00Z", pending = false))
        assertEquals(Action.Reschedule(next), check("2026-11-16T15:00:00Z", pending = false))
    }
}

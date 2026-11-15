package fi.libre3ping

import fi.libre3ping.llu.LluException
import fi.libre3ping.llu.Reading
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration
import java.time.Instant

class HourlyFetchTest {
    private val hour = Instant.parse("2026-11-15T13:00:00Z")
    private val deadline = hour.plus(HourlyFetch.GRACE)
    private val reading = Reading(6.4, 3, hour)

    /** Valekello, jota sleep siirtää eteenpäin. */
    private var clock = hour
    private var calls = 0

    private fun fetchOf(vararg outcomes: () -> Reading) = HourlyFetch(
        fetch = { outcomes[minOf(calls++, outcomes.size - 1)]() },
        now = { clock },
        sleep = { clock = clock.plus(it) },
        retryInterval = Duration.ofSeconds(30),
    )

    private fun fail(e: LluException): () -> Reading = { throw e }
    private val network = fail(LluException.Network(IOException()))

    @Test
    fun success() = runTest {
        assertEquals(FetchResult.Success(reading), fetchOf({ reading }).run(deadline))
    }

    @Test
    fun networkRetriesUntilItWorks() = runTest {
        val r = fetchOf(network, network, { reading }).run(deadline)
        assertEquals(FetchResult.Success(reading), r)
        assertEquals(3, calls)
        assertEquals(hour.plusSeconds(60), clock)
    }

    @Test
    fun networkGivesUpAtDeadline() = runTest {
        val r = fetchOf(network).run(deadline) as FetchResult.Failure
        assertEquals("Ei verkkoyhteyttä", r.reason)
        assertFalse(r.blocking)
        assertFalse(clock.isAfter(deadline))
        assertEquals(21, calls) // 0 s, 30 s, …, 10 min (viimeinen tasan rajalla)
    }

    @Test
    fun serverErrorIsRetriedClientErrorIsNot() = runTest {
        assertEquals(FetchResult.Success(reading), fetchOf(fail(LluException.Http(503)), { reading }).run(deadline))
        calls = 0
        val r = fetchOf(fail(LluException.Http(404)), { reading }).run(deadline)
        assertTrue(r is FetchResult.Failure)
        assertEquals(1, calls)
    }

    @Test
    fun rateLimitWaitsRetryAfterWhenItFits() = runTest {
        val r = fetchOf(fail(LluException.RateLimited(120)), { reading }).run(deadline)
        assertEquals(FetchResult.Success(reading), r)
        assertEquals(hour.plusSeconds(120), clock)
    }

    @Test
    fun rateLimitBeyondDeadlineSkipsHourWithError() = runTest {
        val r = fetchOf(fail(LluException.RateLimited(900)), { reading }).run(deadline)
        assertTrue(r is FetchResult.Failure)
        assertEquals(1, calls)
        assertEquals(hour, clock)
    }

    @Test
    fun badCredentialsAndStepsBlock() = runTest {
        val bad = fetchOf(fail(LluException.InvalidCredentials())).run(deadline) as FetchResult.Failure
        assertTrue(bad.blocking)
        calls = 0
        val tou = fetchOf(fail(LluException.StepRequired("tou"))).run(deadline) as FetchResult.Failure
        assertTrue(tou.blocking)
        assertEquals(1, calls)
    }

    @Test
    fun otherErrorsAreImmediateAndNotBlocking() = runTest {
        for (e in listOf(
            LluException.VersionRejected(),
            LluException.NoConnections(),
            LluException.Unauthorized(),
            LluException.Parse("{}", "x"),
        )) {
            calls = 0
            val r = fetchOf(fail(e)).run(deadline) as FetchResult.Failure
            assertFalse(r.blocking)
            assertEquals(e.message, r.reason)
            assertEquals(1, calls)
        }
    }

    @Test
    fun graceIsCappedByInterval() {
        assertEquals(Duration.ofMinutes(10), HourlyFetch.graceFor(Duration.ofMinutes(30)))
        assertEquals(Duration.ofMinutes(3), HourlyFetch.graceFor(Duration.ofMinutes(3)))
    }
}

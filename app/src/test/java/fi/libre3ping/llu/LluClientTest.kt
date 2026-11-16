package fi.libre3ping.llu

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

class LluClientTest {
    private lateinit var server: MockWebServer
    private lateinit var session: InMemorySessionStore
    private lateinit var client: LluClient
    private var version = "4.16.0"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        session = InMemorySessionStore()
        client = LluClient(
            http = OkHttpClient(),
            session = session,
            apiVersion = { version },
            defaultBaseUrl = server.url("/").toString().trimEnd('/'),
            regionBaseUrl = { region -> server.url("/$region").toString().trimEnd('/') },
            onVersionUpgrade = { version = it },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun fixture(name: String): String =
        javaClass.getResource("/llu/$name")!!.readText()

    private fun ok(name: String) = MockResponse().setResponseCode(200).setBody(fixture(name))

    @Test
    fun loginThenFetchReturnsReadingAndSendsHeaders() = runTest {
        server.enqueue(ok("login_success.json"))
        server.enqueue(ok("connections.json"))

        val reading = client.fetchLatest("a@example.com", "pw")

        assertEquals(6.4, reading.mmol, 0.0001)
        assertEquals(3, reading.trendArrow)
        assertEquals(Instant.parse("2026-11-15T12:59:00Z"), reading.measuredAt)

        val login = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("POST", login.method)
        assertEquals("/llu/auth/login", login.path)
        assertEquals("llu.android", login.getHeader("product"))
        assertEquals("4.16.0", login.getHeader("version"))
        assertTrue(login.body.readUtf8().contains("\"email\":\"a@example.com\""))

        val conn = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("GET", conn.method)
        assertEquals("/llu/connections", conn.path)
        assertEquals("Bearer test-token-abc", conn.getHeader("authorization"))
        assertEquals(
            LluClient.sha256Hex("00000000-0000-0000-0000-000000000001"),
            conn.getHeader("account-id"),
        )
    }

    @Test
    fun regionRedirectStoresRegionAndLogsInAgain() = runTest {
        server.enqueue(ok("login_redirect.json"))
        server.enqueue(ok("login_success.json"))
        server.enqueue(ok("connections.json"))

        client.fetchLatest("a@example.com", "pw")

        assertEquals("/llu/auth/login", server.takeRequest().path)
        assertEquals("/eu/llu/auth/login", server.takeRequest().path)
        assertEquals("/eu/llu/connections", server.takeRequest().path)
        assertTrue(session.baseUrl!!.endsWith("/eu"))
    }

    @Test
    fun storedTokenIsReused() = runTest {
        session.token = "stored"
        session.accountIdHash = "hash"
        server.enqueue(ok("connections.json"))

        client.fetchLatest("a@example.com", "pw")

        assertEquals(1, server.requestCount)
        assertEquals("Bearer stored", server.takeRequest().getHeader("authorization"))
    }

    @Test
    fun unauthorizedTriggersOneReloginAndRetry() = runTest {
        session.token = "expired"
        session.accountIdHash = "hash"
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(ok("login_success.json"))
        server.enqueue(ok("connections.json"))

        val reading = client.fetchLatest("a@example.com", "pw")

        assertEquals(6.4, reading.mmol, 0.0001)
        assertEquals(3, server.requestCount)
        assertEquals("test-token-abc", session.token)
    }

    @Test
    fun secondUnauthorizedIsError() = runTest {
        session.token = "expired"
        session.accountIdHash = "hash"
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(ok("login_success.json"))
        server.enqueue(MockResponse().setResponseCode(401))

        expect<LluException.Unauthorized> { client.fetchLatest("a@example.com", "pw") }
        assertNull(session.token)
    }

    @Test
    fun rateLimitedReadsRetryAfter() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "120"))

        val e = expect<LluException.RateLimited> { client.fetchLatest("a@example.com", "pw") }
        assertEquals(120L, e.retryAfterSeconds)
    }

    @Test
    fun touStepIsReported() = runTest {
        server.enqueue(ok("login_tou.json"))

        val e = expect<LluException.StepRequired> { client.fetchLatest("a@example.com", "pw") }
        assertEquals("tou", e.step)
        assertNull(session.token)
    }

    @Test
    fun badCredentials() = runTest {
        server.enqueue(ok("login_bad_credentials.json"))
        expect<LluException.InvalidCredentials> { client.fetchLatest("a@example.com", "pw") }
    }

    @Test
    fun versionRejectedAdoptsMinimumVersionAndRetriesOnce() = runTest {
        server.enqueue(ok("version_rejected.json"))
        server.enqueue(ok("login_success.json"))
        server.enqueue(ok("connections.json"))

        val reading = client.fetchLatest("a@example.com", "pw")

        assertEquals(6.4, reading.mmol, 0.0001)
        assertEquals("4.17.0", version)
        assertEquals("4.16.0", server.takeRequest(1, TimeUnit.SECONDS)!!.getHeader("version"))
        assertEquals("4.17.0", server.takeRequest(1, TimeUnit.SECONDS)!!.getHeader("version"))
    }

    @Test
    fun versionRejectedTwiceFails() = runTest {
        server.enqueue(ok("version_rejected.json"))
        server.enqueue(ok("version_rejected.json"))
        val e = expect<LluException.VersionRejected> { client.fetchLatest("a@example.com", "pw") }
        assertEquals("4.17.0", e.minimumVersion)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun versionRejectedWithoutMinimumDoesNotRetry() = runTest {
        server.enqueue(ok("version_rejected_no_minimum.json"))
        val e = expect<LluException.VersionRejected> { client.fetchLatest("a@example.com", "pw") }
        assertNull(e.minimumVersion)
        assertEquals("4.16.0", version)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun versionRejectedWithNotNewerMinimumDoesNotRetry() = runTest {
        version = "4.17.0"
        server.enqueue(ok("version_rejected.json"))
        expect<LluException.VersionRejected> { client.fetchLatest("a@example.com", "pw") }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun noConnections() = runTest {
        server.enqueue(ok("login_success.json"))
        server.enqueue(ok("connections_empty.json"))
        expect<LluException.NoConnections> { client.fetchLatest("a@example.com", "pw") }
    }

    @Test
    fun unexpectedShapeIsParseErrorWithoutValues() = runTest {
        server.enqueue(ok("login_success.json"))
        server.enqueue(MockResponse().setBody("""{"status":0,"data":[{"glucose":{"v":6.4}}]}"""))

        val e = expect<LluException.Parse> { client.fetchLatest("a@example.com", "pw") }
        assertTrue(e.structure.contains("glucose"))
        assertTrue(!e.structure.contains("6.4"))
    }

    @Test
    fun gzipResponsesAreDecompressed() = runTest {
        server.enqueue(gzip("login_success.json"))
        server.enqueue(gzip("connections.json"))

        val reading = client.fetchLatest("a@example.com", "pw")

        assertEquals(6.4, reading.mmol, 0.0001)
        assertEquals("gzip", server.takeRequest().getHeader("accept-encoding"))
    }

    @Test
    fun nonJsonDescribesResponseWithoutBody() = runTest {
        server.enqueue(
            MockResponse().setHeader("content-type", "text/html; charset=utf-8").setBody("<html>salainen</html>"),
        )

        val e = expect<LluException.Parse> { client.fetchLatest("a@example.com", "pw") }
        assertTrue(e.structure, e.structure.contains("login HTTP 200 content-type=text/html"))
        assertTrue(!e.structure.contains("salainen"))
    }

    private fun gzip(name: String): MockResponse {
        val buffer = okio.Buffer()
        okio.GzipSink(buffer).use { sink ->
            val source = okio.Buffer().writeUtf8(fixture(name))
            sink.write(source, source.size)
        }
        return MockResponse().setHeader("content-encoding", "gzip").setBody(buffer)
    }

    @Test
    fun networkFailure() = runTest {
        server.shutdown()
        expect<LluException.Network> { client.fetchLatest("a@example.com", "pw") }
    }

    private inline fun <reified T : LluException> expect(block: () -> Unit): T {
        try {
            block()
        } catch (e: LluException) {
            if (e is T) return e
            fail("Odotettiin ${T::class.simpleName}, saatiin ${e::class.simpleName}")
        }
        fail("Odotettiin ${T::class.simpleName}, ei poikkeusta")
        throw AssertionError()
    }
}

package fi.glukoping.llu

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LluParserTest {
    private fun measurement(fields: String) = Json.parseToJsonElement(
        """{"status":0,"data":[{"glucoseMeasurement":{$fields}}]}""",
    )

    @Test
    fun accountIdHashKnownInput() {
        // echo -n "abc" | sha256sum
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            LluClient.sha256Hex("abc"),
        )
    }

    @Test
    fun timestampAmPmIsUtc() {
        assertEquals(Instant.parse("2026-11-15T00:05:09Z"), LluParser.parseUtcTimestamp("11/15/2026 12:05:09 AM"))
        assertEquals(Instant.parse("2026-01-02T13:00:00Z"), LluParser.parseUtcTimestamp("1/2/2026 1:00:00 PM"))
        assertNull(LluParser.parseUtcTimestamp("2026-01-02T13:00:00Z"))
    }

    @Test
    fun mgdlUnitsUseValueInMgPerDl() {
        val r = LluParser.parseConnections(
            measurement(""""FactoryTimestamp":"1/2/2026 1:00:00 PM","ValueInMgPerDl":180,"Value":180,"GlucoseUnits":1,"TrendArrow":5"""),
        )
        assertEquals(180 / LluParser.MGDL_PER_MMOL, r.mmol, 0.0001)
        assertEquals(5, r.trendArrow)
    }

    @Test
    fun unknownTrendIsNull() {
        val r = LluParser.parseConnections(
            measurement(""""FactoryTimestamp":"1/2/2026 1:00:00 PM","Value":5.0,"GlucoseUnits":0,"TrendArrow":0"""),
        )
        assertNull(r.trendArrow)
        assertEquals(5.0, r.mmol, 0.0001)
    }

    private fun withSensor(sensor: String) = Json.parseToJsonElement(
        """{"status":0,"data":[{"glucoseMeasurement":{"FactoryTimestamp":"1/2/2026 1:00:00 PM","Value":5.0,"GlucoseUnits":0},"sensor":$sensor}]}""",
    )

    @Test
    fun sensorEndIsActivationPlusLifetime() {
        val r = LluParser.parseConnections(withSensor("""{"sn":"X","a":1700000000,"w":60,"pt":4}"""))
        assertEquals(Instant.ofEpochSecond(1700000000).plus(LluParser.SENSOR_LIFETIME), r.sensorEndsAt)
        assertEquals(java.time.Duration.ofDays(14), LluParser.SENSOR_LIFETIME)
    }

    @Test
    fun missingOrInvalidSensorIsNull() {
        assertNull(LluParser.parseConnections(measurement(""""FactoryTimestamp":"1/2/2026 1:00:00 PM","Value":5.0""")).sensorEndsAt)
        assertNull(LluParser.parseConnections(withSensor("""{"a":0}""")).sensorEndsAt)
        assertNull(LluParser.parseConnections(withSensor("""{"a":"1700000000"}""")).sensorEndsAt)
        assertNull(LluParser.parseConnections(withSensor("null")).sensorEndsAt)
    }

    private fun versionRejected(body: String): LluException.VersionRejected = try {
        LluParser.checkStatus(Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject, isLogin = true)
        throw AssertionError("ei heittänyt")
    } catch (e: LluException.VersionRejected) {
        e
    }

    @Test
    fun versionRejectedCarriesValidMinimumVersion() {
        assertEquals("4.17.0", versionRejected("""{"status":920,"data":{"minimumVersion":"4.17.0"}}""").minimumVersion)
        assertNull(versionRejected("""{"status":920}""").minimumVersion)
        assertNull(versionRejected("""{"status":920,"data":{"minimumVersion":"uusin"}}""").minimumVersion)
        assertNull(versionRejected("""{"status":920,"data":{"minimumVersion":4.17}}""").minimumVersion)
    }

    @Test
    fun versionRejectedMessageNamesMinimumVersion() {
        assertEquals(
            "API-versio vanhentunut, vaaditaan 4.17.0. Vaihda se asetuksista",
            LluException.VersionRejected("4.17.0").message,
        )
    }

    @Test
    fun compareVersionsIsNumeric() {
        assertTrue(LluParser.compareVersions("4.10.0", "4.9.9") > 0)
        assertTrue(LluParser.compareVersions("4.16.0", "4.17.0") < 0)
        assertEquals(0, LluParser.compareVersions("4.17", "4.17.0"))
        assertTrue(LluParser.isVersion("4.17.0"))
        assertTrue(!LluParser.isVersion("4"))
        assertTrue(!LluParser.isVersion("4.17.0-beta"))
    }
}

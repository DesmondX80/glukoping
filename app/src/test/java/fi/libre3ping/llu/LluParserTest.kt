package fi.libre3ping.llu

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}

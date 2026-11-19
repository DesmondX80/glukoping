package fi.glukoping.llu

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed class LoginOutcome {
    data class Redirect(val region: String) : LoginOutcome()
    data class Success(val token: String, val userId: String) : LoginOutcome()
}

/**
 * Vastausten jäsennys. Kaikki kenttänimet ovat tässä tiedostossa, jotta ne
 * voidaan korjata yhdestä paikasta oikean vastauksen perusteella.
 *
 * Varmistettu oikeaa rajapintaa vastaan 2026-11-15 (vaihe 4): kirjautuminen,
 * data.authTicket.token, data.user.id, account-id-otsake, /llu/connections ja
 * glucoseMeasurement-kentät tuottivat saman arvon, nuolen ja mittausajan kuin
 * LibreLinkUp-sovellus. Virhepolkujen status-koodit (2, 4, 920) ovat edelleen
 * lähteiden varassa, koska niitä ei voi laukaista turvallisesti.
 */
object LluParser {
    // Rajapinnan status-koodit (epävirallinen, varmistettava).
    private const val STATUS_OK = 0
    private const val STATUS_BAD_CREDENTIALS = 2
    private const val STATUS_STEP = 4
    private const val STATUS_VERSION = 920

    private val STEP_TYPES = setOf("tou", "pp", "verifyEmail")

    /** mg/dl -> mmol/l. */
    const val MGDL_PER_MMOL = 18.016

    /** Libren GlucoseUnits: 0 = mmol/l, 1 = mg/dl (varmistettava). */
    private const val UNITS_MMOL = 0

    /**
     * Libre 3 -sensorin käyttöikä aktivoinnista (sensor.a, Unix-sekunteina).
     * Kenttä perustuu avoimiin lähteisiin. Libre 3 Plus kestää 15 vrk, mutta
     * tyyppiä (sensor.pt) ei ole varmistettu, joten käytetään lyhyempää.
     */
    val SENSOR_LIFETIME: Duration = Duration.ofDays(14)

    /** Tätä vanhempi aktivointiaika on virheellinen (2017-01-01). */
    private const val MIN_ACTIVATION_EPOCH = 1_483_228_800L

    private val TIMESTAMP_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.US)

    /** Heittää virheen, jos JSON-runko kertoo virheestä. */
    fun checkStatus(json: JsonObject, isLogin: Boolean) {
        val status = (json["status"] as? JsonPrimitive)?.intOrNull ?: return
        when (status) {
            STATUS_OK -> Unit
            STATUS_STEP -> {
                val step = json.obj("data")?.obj("step")?.str("type") ?: "tuntematon"
                throw LluException.StepRequired(step)
            }
            STATUS_BAD_CREDENTIALS ->
                if (isLogin) throw LluException.InvalidCredentials() else throw LluException.Unauthorized()
            STATUS_VERSION -> throw LluException.VersionRejected(
                json.obj("data")?.str("minimumVersion")?.trim()?.takeIf(::isVersion),
            )
            else -> throw LluException.Parse(structureOf(json), "status $status")
        }
    }

    private val VERSION_PATTERN = Regex("""^\d{1,4}(\.\d{1,4}){1,3}$""")

    /** Kelpaako merkkijono API-versioksi (esim. "4.17.0"). */
    fun isVersion(s: String): Boolean = VERSION_PATTERN.matches(s)

    /** Vertaa versioita numeroittain: "4.10.0" > "4.9.9". Puuttuva osa on 0. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    fun parseLogin(json: JsonElement): LoginOutcome {
        val data = (json as? JsonObject)?.obj("data")
            ?: throw LluException.Parse(structureOf(json), "data puuttuu")

        if ((data["redirect"] as? JsonPrimitive)?.booleanOrNull == true) {
            val region = data.str("region")
                ?: throw LluException.Parse(structureOf(json), "region puuttuu")
            return LoginOutcome.Redirect(region)
        }

        data.obj("step")?.str("type")?.let { if (it in STEP_TYPES) throw LluException.StepRequired(it) }

        val token = data.obj("authTicket")?.str("token")
        val userId = data.obj("user")?.str("id")
        if (token.isNullOrEmpty() || userId.isNullOrEmpty()) {
            throw LluException.Parse(structureOf(json), "token tai user.id puuttuu")
        }
        return LoginOutcome.Success(token, userId)
    }

    fun parseConnections(json: JsonElement): Reading {
        val root = json as? JsonObject ?: throw LluException.Parse(structureOf(json), "ei objekti")
        val data = root["data"] as? JsonArray
            ?: throw LluException.Parse(structureOf(json), "data ei ole lista")
        val first = data.firstOrNull() as? JsonObject ?: throw LluException.NoConnections()
        val m = first.obj("glucoseMeasurement")
            ?: throw LluException.Parse(structureOf(json), "glucoseMeasurement puuttuu")
        val reading = parseMeasurement(m) ?: throw LluException.Parse(structureOf(json), "lukeman kentät")
        return reading.copy(sensorEndsAt = sensorEndsAt(first))
    }

    /** Sensorin päättymisaika yhteyden sensor-objektista, tai null. Puuttuva tieto ei ole virhe. */
    private fun sensorEndsAt(connection: JsonObject): Instant? {
        val activated = connection.obj("sensor")?.num("a")?.toLong() ?: return null
        if (activated < MIN_ACTIVATION_EPOCH) return null
        return Instant.ofEpochSecond(activated).plus(SENSOR_LIFETIME)
    }

    private fun parseMeasurement(m: JsonObject): Reading? {
        val value = m.num("Value")
        val mgdl = m.num("ValueInMgPerDl")
        val units = (m["GlucoseUnits"] as? JsonPrimitive)?.intOrNull
        val mmol = when {
            value != null && units == UNITS_MMOL -> value
            mgdl != null -> mgdl / MGDL_PER_MMOL
            // Yksikkö tuntematon: mmol/l-arvot ovat käytännössä alle 35.
            value != null && units == null && value < 35.0 -> value
            value != null && units == null -> value / MGDL_PER_MMOL
            else -> return null
        }
        val trend = (m["TrendArrow"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..5 }
        val measuredAt = m.str("FactoryTimestamp")?.let(::parseUtcTimestamp) ?: return null
        return Reading(mmol, trend, measuredAt)
    }

    /** "M/d/yyyy h:mm:ss a" UTC:nä -> Instant, tai null. */
    fun parseUtcTimestamp(text: String): Instant? = try {
        LocalDateTime.parse(text.trim(), TIMESTAMP_FORMAT).toInstant(ZoneOffset.UTC)
    } catch (e: Exception) {
        null
    }

    /** Vastauksen rakenne ilman arvoja: avaimet ja tyypit. */
    fun structureOf(json: JsonElement, depth: Int = 0): String = when {
        depth > 6 -> "…"
        json is JsonObject -> json.entries.joinToString(",", "{", "}") { (k, v) -> "$k:${structureOf(v, depth + 1)}" }
        json is JsonArray -> if (json.isEmpty()) "[]" else "[${structureOf(json.first(), depth + 1)}×${json.size}]"
        json is JsonNull -> "null"
        json is JsonPrimitive && json.isString -> "str"
        json is JsonPrimitive && json.booleanOrNull != null -> "bool"
        else -> "num"
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.num(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}

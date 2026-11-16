package fi.libre3ping.llu

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest

/**
 * LibreLinkUp-rajapinnan asiakas. Rajapinta on epävirallinen; kenttänimet ja
 * vastausmuodot ovat [LluParser]issa ja ne tarkistetaan oikeaa vastausta vasten.
 */
class LluClient(
    private val http: OkHttpClient,
    private val session: LluSessionStore,
    private val apiVersion: () -> String = { DEFAULT_VERSION },
    private val defaultBaseUrl: String = DEFAULT_BASE_URL,
    private val regionBaseUrl: (String) -> String = ::regionUrl,
    /** Tallentaa uuden API-version, jotta [apiVersion] palauttaa sen jatkossa. */
    private val onVersionUpgrade: (String) -> Unit = {},
) {
    /**
     * Hakee tuoreimman lukeman. Kirjautuu, jos tokenia ei ole, ja kerran
     * uudelleen 401-vastauksella. Toinen 401 on [LluException.Unauthorized].
     *
     * Jos palvelin hylkää API-version ja kertoo nykyistä uudemman
     * vähimmäisversion, se otetaan käyttöön ([onVersionUpgrade]) ja haku
     * yritetään kerran uudelleen.
     */
    suspend fun fetchLatest(email: String, password: String): Reading = withContext(Dispatchers.IO) {
        try {
            fetchBlocking(email, password)
        } catch (e: LluException.VersionRejected) {
            val minimum = e.minimumVersion
            if (minimum == null || LluParser.compareVersions(minimum, apiVersion()) <= 0) throw e
            onVersionUpgrade(minimum)
            fetchBlocking(email, password)
        }
    }

    private fun fetchBlocking(email: String, password: String): Reading {
        if (session.token == null || session.accountIdHash == null) {
            loginBlocking(email, password)
        }
        return try {
            connectionsBlocking()
        } catch (e: UnauthorizedSignal) {
            session.token = null
            loginBlocking(email, password)
            try {
                connectionsBlocking()
            } catch (e2: UnauthorizedSignal) {
                session.token = null
                throw LluException.Unauthorized()
            }
        }
    }

    /** Kirjautuu ja tallentaa tokenin ja account-id-tiivisteen. */
    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        loginBlocking(email, password)
    }

    private fun base(): String = session.baseUrl ?: defaultBaseUrl

    private fun loginBlocking(email: String, password: String) {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }.toString().toRequestBody(JSON)

        // Alueohjaus: korkeintaan yksi uusi kirjautuminen alueen osoitteeseen.
        repeat(2) {
            val request = baseRequest("${base()}/llu/auth/login").post(body).build()
            val json = execute(request, isLogin = true)
            when (val outcome = LluParser.parseLogin(json)) {
                is LoginOutcome.Redirect -> {
                    session.baseUrl = regionBaseUrl(outcome.region)
                    session.token = null
                }
                is LoginOutcome.Success -> {
                    session.token = outcome.token
                    session.accountIdHash = sha256Hex(outcome.userId)
                    return
                }
            }
        }
        throw LluException.Parse("redirect-loop", "toistuva alueohjaus")
    }

    private fun connectionsBlocking(): Reading {
        val token = session.token ?: throw UnauthorizedSignal()
        val request = baseRequest("${base()}/llu/connections")
            .get()
            .header("authorization", "Bearer $token")
            .header("account-id", session.accountIdHash.orEmpty())
            .build()
        return LluParser.parseConnections(execute(request, isLogin = false))
    }

    private fun baseRequest(url: String): Request.Builder = Request.Builder()
        .url(url)
        .header("product", "llu.android")
        .header("version", apiVersion())
        .header("content-type", "application/json")
        // accept-encoding: gzip lisätään OkHttp:n toimesta. Jos otsake asetetaan
        // käsin, OkHttp ei pura vastausta ja runko on pakattuja tavuja.
        .header("cache-control", "no-cache")

    private fun execute(request: Request, isLogin: Boolean): JsonElement {
        val response: Response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw LluException.Network(e)
        }
        response.use { r ->
            when (r.code) {
                401 -> if (isLogin) throw LluException.InvalidCredentials() else throw UnauthorizedSignal()
                429 -> throw LluException.RateLimited(r.header("Retry-After")?.trim()?.toLongOrNull())
            }
            val text = try {
                r.body.string()
            } catch (e: IOException) {
                throw LluException.Network(e)
            }
            val json = try {
                Json.parseToJsonElement(text).takeIf { it is JsonObject || it is JsonArray }
            } catch (e: Exception) {
                null
            }
            if (json == null) {
                if (!r.isSuccessful) throw LluException.Http(r.code)
                val stage = if (isLogin) "login" else "connections"
                val type = r.header("content-type")?.substringBefore(';') ?: "?"
                val encoding = r.header("content-encoding") ?: "-"
                throw LluException.Parse(
                    "non-json $stage HTTP ${r.code} content-type=$type content-encoding=$encoding length=${text.length}",
                    "vastaus ei ole JSONia",
                )
            }
            if (json is JsonObject) LluParser.checkStatus(json, isLogin)
            if (!r.isSuccessful) throw LluException.Http(r.code)
            return json
        }
    }

    /** Sisäinen merkki 401:stä connections-kutsussa. */
    private class UnauthorizedSignal : Exception()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.libreview.io"
        const val DEFAULT_VERSION = "4.16.0"
        private val JSON = "application/json".toMediaType()

        /** Alueen osoite, esim. "eu" -> https://api-eu.libreview.io. Tarkistetaan vaiheessa 4. */
        fun regionUrl(region: String): String = "https://api-$region.libreview.io"

        fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}

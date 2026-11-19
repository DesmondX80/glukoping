package fi.glukoping.llu

import java.time.Instant

/** Tuorein glukoosilukema. */
data class Reading(
    /** Arvo mmol/l. */
    val mmol: Double,
    /** 1–5, tai null jos tuntematon. */
    val trendArrow: Int?,
    /** Mittausaika (FactoryTimestamp, UTC). */
    val measuredAt: Instant,
    /** Sensorin laskennallinen päättymisaika, tai null jos tuntematon. */
    val sensorEndsAt: Instant? = null,
)

/** Säilö LibreLinkUp-istunnolle. Toteutus salaa arvot (CredentialStore). */
interface LluSessionStore {
    var baseUrl: String?
    var token: String?
    var accountIdHash: String?
}

class InMemorySessionStore : LluSessionStore {
    override var baseUrl: String? = null
    override var token: String? = null
    override var accountIdHash: String? = null
}

/** Kaikki LibreLinkUp-virheet. Viestit eivät sisällä tunnuksia eivätkä arvoja. */
sealed class LluException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Network(cause: Throwable) : LluException("Ei verkkoyhteyttä", cause)
    class InvalidCredentials : LluException("Väärä sähköposti tai salasana")
    /** Vaihe tou, pp tai verifyEmail: käyttäjän toimittava LibreLinkUp-sovelluksessa. */
    class StepRequired(val step: String) : LluException("Avaa LibreLinkUp ja hyväksy ehdot ($step)")
    class RateLimited(val retryAfterSeconds: Long?) : LluException("Liikaa pyyntöjä, yritä myöhemmin")
    /** [minimumVersion] on palvelimen ilmoittama vähimmäisversio, jos se oli vastauksessa ja kelvollinen. */
    class VersionRejected(val minimumVersion: String? = null) : LluException(
        if (minimumVersion != null) {
            "API-versio vanhentunut, vaaditaan $minimumVersion. Vaihda se asetuksista"
        } else {
            "API-versio vanhentunut. Vaihda se asetuksista LibreLinkUp-sovelluksen versioon"
        },
    )
    class Unauthorized : LluException("Kirjautuminen hylättiin")
    class NoConnections : LluException("LibreLinkUp-yhteyttä ei löydy")
    /** [structure] kuvaa vastauksen rakenteen ilman arvoja, lokia varten. */
    class Parse(val structure: String, detail: String) : LluException("Rajapinnan vastaus on muuttunut: $detail")
    class Http(val code: Int) : LluException("Palvelinvirhe (HTTP $code)")
}

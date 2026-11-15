package fi.libre3ping

import fi.libre3ping.llu.LluException
import fi.libre3ping.llu.Reading
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

sealed class FetchResult {
    data class Success(val reading: Reading) : FetchResult()

    /**
     * [blocking]: kirjautumista ei yritetä uudelleen ennen kuin käyttäjä vaihtaa
     * tunnukset tai ajaa yhteystestin (väärät tunnukset, tou/pp/verifyEmail).
     */
    data class Failure(val reason: String, val blocking: Boolean, val cause: LluException?) : FetchResult()
}

/**
 * Yhden tunnin haku virhetaulukon mukaan. Verkko- ja palvelinvirheissä sekä
 * 429:ssä yritetään uudelleen [deadline]en asti (10 min yli tasan), sitten
 * palautetaan virhe. Aikaraja on lyhyempi, jos ilmoitusväli on alle 10 min. Muut virheet palautetaan heti.
 */
class HourlyFetch(
    private val fetch: suspend () -> Reading,
    private val now: () -> Instant = Instant::now,
    private val sleep: suspend (Duration) -> Unit = { delay(it.toMillis()) },
    private val retryInterval: Duration = Duration.ofSeconds(30),
) {
    suspend fun run(deadline: Instant): FetchResult {
        while (true) {
            val error = try {
                return FetchResult.Success(fetch())
            } catch (e: LluException) {
                e
            }
            val wait: Duration = when (error) {
                is LluException.Network -> retryInterval
                is LluException.Http -> if (error.code >= 500) retryInterval else return failure(error)
                is LluException.RateLimited -> Duration.ofSeconds(error.retryAfterSeconds ?: 60)
                is LluException.InvalidCredentials,
                is LluException.StepRequired,
                -> return FetchResult.Failure(error.message.orEmpty(), blocking = true, cause = error)
                else -> return failure(error)
            }
            if (now().plus(wait).isAfter(deadline)) return failure(error)
            sleep(wait)
        }
    }

    private fun failure(e: LluException) = FetchResult.Failure(e.message.orEmpty(), blocking = false, cause = e)

    companion object {
        /** Kuinka kauan ilmoitusajan jälkeen haku saa vielä yrittää. */
        val GRACE: Duration = Duration.ofMinutes(10)

        /** Aikaraja enintään väli, jotta yritykset eivät mene seuraavan ilmoitusajan päälle. */
        fun graceFor(interval: Duration): Duration = minOf(GRACE, interval)
    }
}

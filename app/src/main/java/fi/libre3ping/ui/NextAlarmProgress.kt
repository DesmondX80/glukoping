package fi.libre3ping.ui

import java.time.Duration
import java.time.Instant

/**
 * Tila-näkymän rengas: minuutit seuraavaan ilmoitukseen ja kuinka suuri osa
 * välistä on kulunut (0–1). Puhdas funktio, jotta sen voi testata.
 */
data class NextAlarmProgress(val minutesLeft: Long, val elapsedFraction: Float) {
    companion object {
        fun of(now: Instant, nextAt: Instant, interval: Duration): NextAlarmProgress {
            val left = Duration.between(now, nextAt).coerceAtLeast(Duration.ZERO)
            // Ylöspäin pyöristys: 30 s jäljellä näkyy "1 min", ei "0 min".
            val minutes = (left.seconds + 59) / 60
            val fraction = 1f - left.toMillis().toFloat() / interval.toMillis().coerceAtLeast(1)
            return NextAlarmProgress(minutes, fraction.coerceIn(0f, 1f))
        }
    }
}

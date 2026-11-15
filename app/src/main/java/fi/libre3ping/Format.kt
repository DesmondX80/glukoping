package fi.libre3ping

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Format {
    private val FI = Locale.forLanguageTag("fi-FI")
    private val TIME = DateTimeFormatter.ofPattern("H.mm", FI)

    /** 6.4 -> "6,4" */
    fun mmol(value: Double): String = String.format(FI, "%.1f", value)

    /** 1 ↓, 2 ↘, 3 →, 4 ↗, 5 ↑; muu -> null. */
    fun trendArrow(trend: Int?): String? = when (trend) {
        1 -> "↓"
        2 -> "↘"
        3 -> "→"
        4 -> "↗"
        5 -> "↑"
        else -> null
    }

    fun time(instant: Instant, zone: ZoneId): String = TIME.format(instant.atZone(zone))

    /** Lukeman ikä, esim. "1 min sitten". */
    fun age(measuredAt: Instant, now: Instant): String {
        val minutes = Duration.between(measuredAt, now).toMinutes().coerceAtLeast(0)
        return if (minutes < 60) "$minutes min sitten" else "${minutes / 60} h ${minutes % 60} min sitten"
    }
}

package fi.libre3ping

import java.time.LocalTime

/** Aikaväli, jolloin ilmoitusta ei näytetä. Voi ylittää keskiyön (esim. 22.00–7.00). */
data class QuietHours(val start: LocalTime, val end: LocalTime) {
    /** Alku mukaan, loppu ei. Sama alku ja loppu tarkoittaa tyhjää väliä. */
    fun contains(time: LocalTime): Boolean = when {
        start == end -> false
        start < end -> time >= start && time < end
        else -> time >= start || time < end
    }

    /**
     * Jätetäänkö haku tekemättä hiljaisen ajan vuoksi. Hiljainen aika koskee
     * vain ajastettuja ilmoituksia: widget ei häiritse, ja käsin pyydetty haku
     * on käyttäjän oma valinta.
     */
    fun skipsFetch(time: LocalTime, enabled: Boolean, widget: Boolean, manual: Boolean): Boolean =
        enabled && !widget && !manual && contains(time)

    companion object {
        private val PATTERN = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*$""")

        /** "22:00", "22.00" tai "7.30" -> LocalTime, muuten null. */
        fun parseTime(text: String): LocalTime? {
            val m = PATTERN.matchEntire(text) ?: return null
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
        }

        fun format(time: LocalTime): String = "%d.%02d".format(time.hour, time.minute)
    }
}

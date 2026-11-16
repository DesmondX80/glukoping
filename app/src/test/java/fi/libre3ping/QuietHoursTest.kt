package fi.libre3ping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class QuietHoursTest {
    private fun t(s: String) = LocalTime.parse(s)

    @Test
    fun overMidnight() {
        val q = QuietHours(t("22:00"), t("07:00"))
        assertTrue(q.contains(t("22:00")))
        assertTrue(q.contains(t("00:00")))
        assertTrue(q.contains(t("06:00")))
        assertFalse(q.contains(t("07:00")))
        assertFalse(q.contains(t("21:00")))
    }

    @Test
    fun sameDay() {
        val q = QuietHours(t("13:00"), t("15:00"))
        assertTrue(q.contains(t("13:00")))
        assertTrue(q.contains(t("14:00")))
        assertFalse(q.contains(t("15:00")))
        assertFalse(q.contains(t("12:00")))
    }

    @Test
    fun emptyWhenStartEqualsEnd() {
        assertFalse(QuietHours(t("08:00"), t("08:00")).contains(t("08:00")))
    }

    @Test
    fun parseAndFormat() {
        assertEquals(t("22:00"), QuietHours.parseTime("22:00"))
        assertEquals(t("07:30"), QuietHours.parseTime("7.30"))
        assertNull(QuietHours.parseTime("24:00"))
        assertNull(QuietHours.parseTime("klo 7"))
        assertEquals("7.05", QuietHours.format(t("07:05")))
    }

    @Test
    fun skipsOnlyScheduledNotificationFetch() {
        val q = QuietHours(t("22:00"), t("07:00"))
        assertTrue(q.skipsFetch(t("23:00"), enabled = true, widget = false, manual = false))
        assertFalse(q.skipsFetch(t("23:00"), enabled = false, widget = false, manual = false))
        assertFalse(q.skipsFetch(t("23:00"), enabled = true, widget = true, manual = false))
        assertFalse(q.skipsFetch(t("23:00"), enabled = true, widget = false, manual = true))
        assertFalse(q.skipsFetch(t("12:00"), enabled = true, widget = false, manual = false))
    }
}

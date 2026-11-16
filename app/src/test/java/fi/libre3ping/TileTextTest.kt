package fi.libre3ping

import org.junit.Assert.assertEquals
import org.junit.Test

class TileTextTest {
    private val fresh = WidgetContent("6,4 →", "Mitattu 14.59", fresh = true)
    private val stale = WidgetContent("6,4", "Ei tuore · klo 14.59", fresh = false)
    private val none = WidgetContent(WidgetText.NO_VALUE, "Haetaan…", fresh = false)

    @Test
    fun freshReadingIsActive() {
        assertEquals(TileContent("6,4 → mmol/l", "Mitattu 14.59", active = true), TileText.render(fresh, false, true))
    }

    @Test
    fun staleReadingIsInactive() {
        assertEquals(TileContent("6,4 mmol/l", "Ei tuore · klo 14.59", active = false), TileText.render(stale, false, true))
    }

    @Test
    fun noReadingShowsAppName() {
        assertEquals(TileContent("Libre3 Ping", "Haetaan…", active = false), TileText.render(none, false, true))
    }

    @Test
    fun lockedHidesValueWhenNotAllowed() {
        val c = TileText.render(fresh, locked = true, showOnLockScreen = false)
        assertEquals(TileContent("Libre3 Ping", "Avaa lukitus nähdäksesi lukeman", active = false), c)
    }

    @Test
    fun lockedShowsValueWhenAllowed() {
        assertEquals("6,4 → mmol/l", TileText.render(fresh, locked = true, showOnLockScreen = true).label)
    }

    @Test
    fun unlockedShowsValueEvenWhenHiddenOnLockScreen() {
        assertEquals("6,4 → mmol/l", TileText.render(fresh, locked = false, showOnLockScreen = false).label)
    }
}

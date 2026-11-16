package fi.libre3ping

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import java.time.Instant
import java.time.ZoneId

/**
 * Pika-asetusruutu, joka näyttää uusimman lukeman ja sen iän. Napautus
 * hakee uuden lukeman (Hae nyt). Toisin kuin widget, ruutu ei korvaa
 * ilmoituksia. Lukema tallennetaan salattuna vain, kun ruutu on lisätty.
 */
class GlucoseTile : TileService() {

    override fun onTileAdded() {
        app.settings.tileAdded = true
        FetchWorker.fetchNow(this)
    }

    override fun onTileRemoved() {
        app.settings.tileAdded = false
        if (!GlucoseWidget.isActive(this)) {
            app.credentials.lastReading = null
            app.settings.widgetError = null
        }
    }

    // Piirretään aina, kun paneeli avataan, jotta lukeman tuoreus on ajan tasalla.
    override fun onStartListening() = render()

    override fun onClick() {
        FetchWorker.fetchNow(this)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val content = TileText.render(
            WidgetText.render(
                app.credentials.lastReading,
                app.settings.widgetError,
                Instant.now(),
                ZoneId.systemDefault(),
                fetching = app.settings.widgetFetching,
            ),
            locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked,
            showOnLockScreen = app.settings.showOnLockScreen,
        )
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_glucose)
        tile.label = content.label
        tile.subtitle = content.subtitle
        tile.state = if (content.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    companion object {
        /** Onko ruutu lisätty pika-asetuksiin. */
        fun isAdded(context: Context): Boolean = context.app.settings.tileAdded

        /** Pyytää järjestelmää piirtämään ruudun uudelleen. */
        fun update(context: Context) {
            if (isAdded(context)) {
                requestListeningState(context, ComponentName(context, GlucoseTile::class.java))
            }
        }
    }
}

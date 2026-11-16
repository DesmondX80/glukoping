package fi.libre3ping

/** Pika-asetusruudun sisältö. [active] = false piirretään himmennettynä. */
data class TileContent(val label: String, val subtitle: String, val active: Boolean)

/**
 * Pika-asetusruudun teksti widgetin sisällöstä ([WidgetText]), joten
 * tuoreussääntö on sama: vanhaa arvoa ei koskaan näytetä tuoreena.
 * Puhdas funktio, jotta sen voi testata.
 */
object TileText {
    const val APP_NAME = "Libre3 Ping"

    /**
     * [locked] = laite on lukittu. Jos arvoa ei saa näyttää lukitusnäytöllä,
     * ruutu ei paljasta sitä ennen lukituksen avaamista.
     */
    fun render(widget: WidgetContent, locked: Boolean, showOnLockScreen: Boolean): TileContent = when {
        locked && !showOnLockScreen -> TileContent(APP_NAME, "Avaa lukitus nähdäksesi lukeman", active = false)
        widget.value == WidgetText.NO_VALUE -> TileContent(APP_NAME, widget.detail, active = false)
        else -> TileContent("${widget.value} mmol/l", widget.detail, active = widget.fresh)
    }
}

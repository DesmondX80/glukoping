package fi.glukoping

import android.content.Context
import fi.glukoping.llu.LluClient
import java.time.Duration
import java.time.LocalTime

/** Muut kuin salaiset asetukset ja tila. Ei glukoosiarvoja. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var apiVersion: String
        get() = prefs.getString("api_version", null)?.takeIf { it.isNotBlank() } ?: LluClient.DEFAULT_VERSION
        set(value) = prefs.edit().putString("api_version", value.trim()).apply()

    /** Tuntipingi päällä. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    /** Ilmoitusväli minuutteina (HourlyScheduler.MIN..MAX_INTERVAL_MINUTES). */
    var intervalMinutes: Int
        get() = prefs.getInt("interval_minutes", HourlyScheduler.DEFAULT_INTERVAL_MINUTES)
            .coerceIn(HourlyScheduler.MIN_INTERVAL_MINUTES, HourlyScheduler.MAX_INTERVAL_MINUTES)
        set(value) = prefs.edit().putInt("interval_minutes", value).apply()

    val interval: Duration
        get() = Duration.ofMinutes(intervalMinutes.toLong())

    /** Seuraavan hälytyksen aika (epoch ms), 0 jos ei asetettu. */
    var nextAlarmAt: Long
        get() = prefs.getLong("next_alarm_at", 0)
        set(value) = prefs.edit().putLong("next_alarm_at", value).apply()

    /** Viimeisimmän haun aika (epoch ms), 0 jos ei koskaan. */
    var lastFetchAt: Long
        get() = prefs.getLong("last_fetch_at", 0)
        set(value) = prefs.edit().putLong("last_fetch_at", value).apply()

    /** Viimeisimmän haun tulos sanallisesti, ilman arvoa. */
    var lastResult: String?
        get() = prefs.getString("last_result", null)
        set(value) = prefs.edit().putString("last_result", value).apply()

    /** Syy, jonka vuoksi kirjautumista ei yritetä (väärät tunnukset, ehdot). */
    var blockReason: String?
        get() = prefs.getString("block_reason", null)
        set(value) = prefs.edit().putString("block_reason", value).apply()

    /** Hiljainen aika päällä (oletus pois). */
    var quietEnabled: Boolean
        get() = prefs.getBoolean("quiet_enabled", false)
        set(value) = prefs.edit().putBoolean("quiet_enabled", value).apply()

    var quietHours: QuietHours
        get() = QuietHours(
            LocalTime.ofSecondOfDay(prefs.getInt("quiet_start", 22 * 3600).toLong()),
            LocalTime.ofSecondOfDay(prefs.getInt("quiet_end", 7 * 3600).toLong()),
        )
        set(value) = prefs.edit()
            .putInt("quiet_start", value.start.toSecondOfDay())
            .putInt("quiet_end", value.end.toSecondOfDay())
            .apply()

    /** Näytä arvo lukitusnäytöllä (oletus) vai piilota sisältö. */
    var showOnLockScreen: Boolean
        get() = prefs.getBoolean("show_on_lock_screen", true)
        set(value) = prefs.edit().putBoolean("show_on_lock_screen", value).apply()

    /** Widgetin ja pika-asetusruudun viimeisimmän haun virhe (sanallinen syy), null jos onnistui. */
    var widgetError: String?
        get() = prefs.getString("widget_error", null)
        set(value) = prefs.edit().putString("widget_error", value).apply()

    /** Widgetin tuore arvo varoitusvärillä, kun se on alle 4 tai yli 10 (oletus pois). */
    var widgetRangeColor: Boolean
        get() = prefs.getBoolean("widget_range_color", false)
        set(value) = prefs.edit().putBoolean("widget_range_color", value).apply()

    /** Viimeisin väliin jäänyt ilmoitusaika (epoch ms), 0 jos ei kuittaamatonta. */
    var missedSlotAt: Long
        get() = prefs.getLong("missed_slot_at", 0)
        set(value) = prefs.edit().putLong("missed_slot_at", value).apply()

    /** Väliin jääneiden ilmoitusaikojen määrä edellisen kuittauksen jälkeen. */
    var missedCount: Int
        get() = prefs.getInt("missed_count", 0)
        set(value) = prefs.edit().putInt("missed_count", value).apply()

    fun recordMissed(atMillis: Long) {
        prefs.edit().putLong("missed_slot_at", atMillis).putInt("missed_count", missedCount + 1).apply()
    }

    fun clearMissed() {
        prefs.edit().remove("missed_slot_at").remove("missed_count").apply()
    }

    /** Pika-asetusruutu lisätty (GlucoseTile.onTileAdded / onTileRemoved). */
    var tileAdded: Boolean
        get() = prefs.getBoolean("tile_added", false)
        set(value) = prefs.edit().putBoolean("tile_added", value).apply()

    /** Käsin pyydetty haku käynnissä; widget ja ruutu näyttävät "Haetaan…". */
    var widgetFetching: Boolean
        get() = prefs.getBoolean("widget_fetching", false)
        set(value) = prefs.edit().putBoolean("widget_fetching", value).apply()

    fun recordFetch(atMillis: Long, result: String) {
        prefs.edit().putLong("last_fetch_at", atMillis).putString("last_result", result).apply()
    }
}

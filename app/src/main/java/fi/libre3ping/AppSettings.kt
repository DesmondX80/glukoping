package fi.libre3ping

import android.content.Context
import fi.libre3ping.llu.LluClient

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

    fun recordFetch(atMillis: Long, result: String) {
        prefs.edit().putLong("last_fetch_at", atMillis).putString("last_result", result).apply()
    }
}

package fi.libre3ping

import android.content.Context
import fi.libre3ping.llu.LluClient

/** Muut kuin salaiset asetukset. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var apiVersion: String
        get() = prefs.getString("api_version", null)?.takeIf { it.isNotBlank() } ?: LluClient.DEFAULT_VERSION
        set(value) = prefs.edit().putString("api_version", value.trim()).apply()
}

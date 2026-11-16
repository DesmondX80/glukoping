package fi.libre3ping

import android.app.Application
import fi.libre3ping.llu.LluClient
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class Libre3PingApp : Application() {
    lateinit var credentials: CredentialStore
        private set
    lateinit var settings: AppSettings
        private set
    lateinit var llu: LluClient
        private set

    override fun onCreate() {
        super.onCreate()
        credentials = CredentialStore(this)
        settings = AppSettings(this)
        val http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
        llu = LluClient(
            http,
            credentials,
            apiVersion = { settings.apiVersion },
            onVersionUpgrade = { settings.apiVersion = it },
        )
    }
}

val android.content.Context.app: Libre3PingApp
    get() = applicationContext as Libre3PingApp

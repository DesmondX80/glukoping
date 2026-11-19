package fi.glukoping

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import fi.glukoping.llu.LluSessionStore
import fi.glukoping.llu.Reading
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tunnukset ja LibreLinkUp-istunto salattuna.
 *
 * EncryptedSharedPreferences (androidx.security:security-crypto) on vanhentunut.
 * Androidin API-dokumentaation suositus on käyttää tavallista SharedPreferencesia
 * ja Android Keystoren avainta javax.cryptolla, joten tämä tekee juuri sen:
 * AES-256-GCM-avain pysyy Keystoressa, ja jokainen arvo tallennetaan muodossa
 * Base64(IV || salakirjoitus). Avainta ei voi viedä laitteelta.
 */
class CredentialStore(context: Context) : LluSessionStore {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var email: String?
        get() = read(KEY_EMAIL)
        set(value) = write(KEY_EMAIL, value)

    var password: String?
        get() = read(KEY_PASSWORD)
        set(value) = write(KEY_PASSWORD, value)

    override var token: String?
        get() = read(KEY_TOKEN)
        set(value) = write(KEY_TOKEN, value)

    override var accountIdHash: String?
        get() = read(KEY_ACCOUNT_ID)
        set(value) = write(KEY_ACCOUNT_ID, value)

    override var baseUrl: String?
        get() = read(KEY_BASE_URL)
        set(value) = write(KEY_BASE_URL, value)

    /**
     * Uusin lukema widgetiä ja pika-asetusruutua varten, salattuna kuten
     * tunnukset. Tallessa vain yksi lukema ja vain niin kauan kuin widget on
     * näytöllä tai ruutu lisätty.
     */
    var lastReading: Reading?
        get() = read(KEY_LAST_READING)?.let(::decodeReading)
        set(value) = write(KEY_LAST_READING, value?.let(::encodeReading))

    val hasCredentials: Boolean
        get() = !email.isNullOrEmpty() && !password.isNullOrEmpty()

    /** Uudet tunnukset: vanha istunto ja alue unohdetaan. */
    fun setCredentials(newEmail: String, newPassword: String) {
        val changed = newEmail != email || newPassword != password
        email = newEmail
        password = newPassword
        if (changed) clearSession()
    }

    fun clearSession() {
        token = null
        accountIdHash = null
        baseUrl = null
    }

    private fun encodeReading(r: Reading): String =
        "${r.mmol};${r.trendArrow ?: ""};${r.measuredAt.toEpochMilli()};${r.sensorEndsAt?.toEpochMilli() ?: ""}"

    private fun decodeReading(s: String): Reading? {
        val parts = s.split(';')
        // Vanhemmissa versioissa kenttiä on kolme (ei sensorin päättymisaikaa).
        if (parts.size !in 3..4) return null
        val mmol = parts[0].toDoubleOrNull() ?: return null
        val measured = parts[2].toLongOrNull() ?: return null
        val sensorEnds = parts.getOrNull(3)?.toLongOrNull()?.let(Instant::ofEpochMilli)
        return Reading(mmol, parts[1].toIntOrNull(), Instant.ofEpochMilli(measured), sensorEnds)
    }

    private fun read(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, IV_LENGTH)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH), Charsets.UTF_8)
        } catch (e: Exception) {
            // Avain kadonnut tai data vioittunut: arvo on käyttökelvoton.
            prefs.edit().remove(key).apply()
            null
        }
    }

    private fun write(key: String, value: String?) {
        if (value == null) {
            prefs.edit().remove(key).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        check(iv.size == IV_LENGTH)
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(key, Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)).apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "credentials"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "glukoping_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128

        const val KEY_EMAIL = "email"
        const val KEY_PASSWORD = "password"
        const val KEY_TOKEN = "token"
        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_BASE_URL = "base_url"
        const val KEY_LAST_READING = "last_reading"
    }
}

package cz.plevka.photoprismcompanion.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "settings",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(): AppSettings = AppSettings(
        sourceTreeUri = prefs.getString(KEY_SOURCE, "") ?: "",
        host = prefs.getString(KEY_HOST, "192.168.1.211") ?: "192.168.1.211",
        port = prefs.getInt(KEY_PORT, 445),
        share = prefs.getString(KEY_SHARE, "media") ?: "media",
        inboxPath = prefs.getString(KEY_INBOX, "_incoming/roman-phone") ?: "_incoming/roman-phone",
        domain = prefs.getString(KEY_DOMAIN, "") ?: "",
        user = prefs.getString(KEY_USER, "rplevka") ?: "rplevka",
        password = prefs.getString(KEY_PASSWORD, "") ?: "",
        deviceName = prefs.getString(KEY_DEVICE, "roman-phone") ?: "roman-phone"
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_SOURCE, settings.sourceTreeUri)
            .putString(KEY_HOST, settings.host)
            .putInt(KEY_PORT, settings.port)
            .putString(KEY_SHARE, settings.share)
            .putString(KEY_INBOX, settings.inboxPath)
            .putString(KEY_DOMAIN, settings.domain)
            .putString(KEY_USER, settings.user)
            .putString(KEY_PASSWORD, settings.password)
            .putString(KEY_DEVICE, settings.deviceName)
            .apply()
    }

    private companion object {
        const val KEY_SOURCE = "source_tree_uri"
        const val KEY_HOST = "host"
        const val KEY_PORT = "port"
        const val KEY_SHARE = "share"
        const val KEY_INBOX = "inbox_path"
        const val KEY_DOMAIN = "domain"
        const val KEY_USER = "user"
        const val KEY_PASSWORD = "password"
        const val KEY_DEVICE = "device_name"
    }
}

package cz.plevka.prismcompanion.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

class SettingsStore(private val context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "settings",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(): AppSettings {
        val pairs = readPairs()
        val deviceId = resolveDeviceId()
        return AppSettings(
            pairs = pairs,
            host = prefs.getString(KEY_HOST, "192.168.1.211") ?: "192.168.1.211",
            port = prefs.getInt(KEY_PORT, 445),
            share = prefs.getString(KEY_SHARE, "media") ?: "media",
            inboxPath = prefs.getString(KEY_INBOX, null) ?: "_incoming/$deviceId",
            domain = prefs.getString(KEY_DOMAIN, "") ?: "",
            user = prefs.getString(KEY_USER, "rplevka") ?: "rplevka",
            password = prefs.getString(KEY_PASSWORD, "") ?: "",
            deviceId = deviceId,
            schedule = readSchedule()
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_PAIRS, writePairs(settings.pairs))
            .putString(KEY_SCHEDULE, writeSchedule(settings.schedule))
            .putString(KEY_HOST, settings.host)
            .putInt(KEY_PORT, settings.port)
            .putString(KEY_SHARE, settings.share)
            .putString(KEY_INBOX, settings.inboxPath)
            .putString(KEY_DOMAIN, settings.domain)
            .putString(KEY_USER, settings.user)
            .putString(KEY_PASSWORD, settings.password)
            .putString(KEY_DEVICE_ID, settings.deviceId)
            .apply()
    }

    private fun readPairs(): List<FolderPair> {
        val raw = prefs.getString(KEY_PAIRS, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val array = JSONArray(raw)
                val result = mutableListOf<FolderPair>()
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    result += FolderPair(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name", "Photos"),
                        sourceTreeUri = o.optString("source", ""),
                        targetSubdir = o.optString("target", ""),
                        enabled = o.optBoolean("enabled", true)
                    )
                }
                return result
            }
        }

        val legacySource = prefs.getString(KEY_SOURCE, "") ?: ""
        if (legacySource.isNotBlank()) {
            return listOf(
                FolderPair(
                    id = "default",
                    name = "Photos",
                    sourceTreeUri = legacySource,
                    targetSubdir = ""
                )
            )
        }
        return emptyList()
    }

    private fun resolveDeviceId(): String {
        val override = File(context.filesDir, "device_id")
        if (override.exists()) {
            val id = override.readText().trim()
            if (id.isNotBlank()) {
                prefs.edit().putString(KEY_DEVICE_ID, id).apply()
                override.delete()
                return id
            }
        }
        val stored = prefs.getString(KEY_DEVICE_ID, null)
        if (!stored.isNullOrBlank()) return stored
        val legacy = prefs.getString(KEY_DEVICE, "") ?: ""
        val id = legacy.ifBlank { generateDeviceId() }
        prefs.edit().putString(KEY_DEVICE_ID, id).apply()
        return id
    }

    private fun generateDeviceId(): String {
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: UUID.randomUUID().toString()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$androidId:${context.packageName}".toByteArray())
        val suffix = digest.take(8).joinToString("") {
            String.format(Locale.US, "%02x", it.toInt() and 0xff)
        }
        return "phone-$suffix"
    }

    private fun writePairs(pairs: List<FolderPair>): String {
        val array = JSONArray()
        for (pair in pairs) {
            array.put(
                JSONObject()
                    .put("id", pair.id)
                    .put("name", pair.name)
                    .put("source", pair.sourceTreeUri)
                    .put("target", pair.targetSubdir)
                    .put("enabled", pair.enabled)
            )
        }
        return array.toString()
    }

    private fun readSchedule(): ScheduleConfig {
        val raw = prefs.getString(KEY_SCHEDULE, null) ?: return ScheduleConfig()
        return runCatching {
            val o = JSONObject(raw)
            val daysArray = o.optJSONArray("days") ?: JSONArray()
            val days = mutableSetOf<Int>()
            for (i in 0 until daysArray.length()) days += daysArray.getInt(i)
            val timesArray = o.optJSONArray("times") ?: JSONArray()
            val times = mutableListOf<String>()
            for (i in 0 until timesArray.length()) times += timesArray.getString(i)
            ScheduleConfig(
                enabled = o.optBoolean("enabled", false),
                days = if (days.isEmpty()) (1..7).toSet() else days,
                times = if (times.isEmpty()) listOf("02:00") else times
            )
        }.getOrDefault(ScheduleConfig())
    }

    private fun writeSchedule(schedule: ScheduleConfig): String {
        val days = JSONArray()
        schedule.days.sorted().forEach { days.put(it) }
        val times = JSONArray()
        schedule.times.forEach { times.put(it) }
        return JSONObject()
            .put("enabled", schedule.enabled)
            .put("days", days)
            .put("times", times)
            .toString()
    }

    private companion object {
        const val KEY_PAIRS = "pairs_json"
        const val KEY_SCHEDULE = "schedule_json"
        const val KEY_SOURCE = "source_tree_uri"
        const val KEY_HOST = "host"
        const val KEY_PORT = "port"
        const val KEY_SHARE = "share"
        const val KEY_INBOX = "inbox_path"
        const val KEY_DOMAIN = "domain"
        const val KEY_USER = "user"
        const val KEY_PASSWORD = "password"
        const val KEY_DEVICE = "device_name"
        const val KEY_DEVICE_ID = "device_id"
    }
}

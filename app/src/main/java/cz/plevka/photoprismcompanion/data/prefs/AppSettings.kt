package cz.plevka.photoprismcompanion.data.prefs

import java.util.UUID

data class FolderPair(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sourceTreeUri: String,
    val targetSubdir: String = "",
    val enabled: Boolean = true
)

data class ScheduleConfig(
    val enabled: Boolean = false,
    val days: Set<Int> = (1..7).toSet(),
    val times: List<String> = listOf("02:00")
)

data class AppSettings(
    val pairs: List<FolderPair> = emptyList(),
    val host: String = "192.168.1.211",
    val port: Int = 445,
    val share: String = "media",
    val inboxPath: String = "_incoming/roman-phone",
    val domain: String = "",
    val user: String = "rplevka",
    val password: String = "",
    val deviceName: String = "roman-phone",
    val schedule: ScheduleConfig = ScheduleConfig()
)

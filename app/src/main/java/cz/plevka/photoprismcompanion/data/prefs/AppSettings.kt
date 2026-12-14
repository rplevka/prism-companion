package cz.plevka.photoprismcompanion.data.prefs

data class AppSettings(
    val sourceTreeUri: String = "",
    val host: String = "192.168.1.211",
    val port: Int = 445,
    val share: String = "media",
    val inboxPath: String = "_incoming/roman-phone",
    val domain: String = "",
    val user: String = "rplevka",
    val password: String = "",
    val deviceName: String = "roman-phone"
)

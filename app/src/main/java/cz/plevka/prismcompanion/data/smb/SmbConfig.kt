package cz.plevka.prismcompanion.data.smb

data class SmbConfig(
    val host: String,
    val port: Int = 445,
    val share: String,
    val basePath: String = "",
    val domain: String = "",
    val user: String,
    val password: String
)

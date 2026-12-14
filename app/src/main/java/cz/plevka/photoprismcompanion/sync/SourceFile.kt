package cz.plevka.photoprismcompanion.sync

import java.io.InputStream

data class SourceFile(
    val path: String,
    val relativePath: String,
    val size: Long,
    val mtime: Long,
    val mime: String,
    val open: () -> InputStream
)

interface MediaScanner {
    fun scan(): List<SourceFile>
}

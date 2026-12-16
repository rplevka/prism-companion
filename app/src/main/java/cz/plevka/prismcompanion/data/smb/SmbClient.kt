package cz.plevka.prismcompanion.data.smb

import java.io.InputStream

interface SmbClient {
    suspend fun test(): Result<Unit>
    suspend fun put(remotePath: String, open: () -> InputStream): Result<Unit>
    suspend fun get(remotePath: String, sink: (InputStream) -> Unit): Result<Unit>
    suspend fun move(from: String, to: String): Result<Unit>
    suspend fun mkdirs(path: String): Result<Unit>
    suspend fun close() {}
}

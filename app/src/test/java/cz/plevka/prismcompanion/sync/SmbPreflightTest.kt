package cz.plevka.prismcompanion.sync

import cz.plevka.prismcompanion.data.smb.SmbClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

private class FailingSmbClient(private val error: Throwable) : SmbClient {
    override suspend fun test(): Result<Unit> = Result.failure(error)
    override suspend fun put(remotePath: String, open: () -> InputStream): Result<Unit> =
        Result.failure(error)
    override suspend fun get(remotePath: String, sink: (InputStream) -> Unit): Result<Unit> =
        Result.failure(error)
    override suspend fun move(from: String, to: String): Result<Unit> = Result.failure(error)
    override suspend fun mkdirs(path: String): Result<Unit> = Result.failure(error)
}

class SmbPreflightTest {
    @Test
    fun failsFastWhenConnectionTestFails() = runTest {
        val smb = FailingSmbClient(IllegalStateException("STATUS_LOGON_FAILURE"))
        var thrown: Throwable? = null
        try {
            requireSmbReady(smb)
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown?.message?.contains("STATUS_LOGON_FAILURE") == true)
    }
}

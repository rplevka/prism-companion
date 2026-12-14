package cz.plevka.photoprismcompanion.sync

import cz.plevka.photoprismcompanion.data.ledger.LedgerRepository
import cz.plevka.photoprismcompanion.data.ledger.LedgerStore
import cz.plevka.photoprismcompanion.data.ledger.UploadHistory
import cz.plevka.photoprismcompanion.data.smb.SmbClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

private class MemoryLedgerStore : LedgerStore {
    val entries = mutableMapOf<String, UploadHistory>()
    override fun find(localPath: String): UploadHistory? = entries[localPath]
    override fun upsert(entry: UploadHistory) { entries[entry.localPath] = entry }
    override fun clear() = entries.clear()
}

private class FakeSmbClient : SmbClient {
    val puts = mutableListOf<String>()
    var failPut = false

    override suspend fun test(): Result<Unit> = Result.success(Unit)

    override suspend fun put(remotePath: String, open: () -> InputStream): Result<Unit> {
        puts += remotePath
        return if (failPut) Result.failure(IllegalStateException("boom")) else Result.success(Unit)
    }

    override suspend fun get(remotePath: String, sink: (InputStream) -> Unit): Result<Unit> =
        Result.success(Unit)

    override suspend fun move(from: String, to: String): Result<Unit> = Result.success(Unit)

    override suspend fun mkdirs(path: String): Result<Unit> = Result.success(Unit)
}

private fun file(path: String, size: Long = 10, mtime: Long = 1000): SourceFile =
    SourceFile(
        path = path,
        relativePath = path.substringAfterLast('/'),
        size = size,
        mtime = mtime,
        mime = "image/jpeg",
        open = { ByteArrayInputStream(ByteArray(1)) }
    )

class SyncEngineTest {
    private val store = MemoryLedgerStore()
    private val ledger = LedgerRepository(store)
    private val smb = FakeSmbClient()
    private val engine = SyncEngine(ledger, smb, "_incoming/x", "x")

    @Test
    fun skipsRemoteMissingButLedgerUploaded() = runTest {
        ledger.recordSuccess("x:a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")

        val result = engine.sync(listOf(file("/a.jpg")))

        assertEquals(1, result.skipped)
        assertEquals(0, result.uploaded)
        assertEquals(0, smb.puts.size)
    }

    @Test
    fun changedSizeUploadsAgain() = runTest {
        ledger.recordSuccess("x:a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")

        val result = engine.sync(listOf(file("/a.jpg", size = 11)))

        assertEquals(1, result.uploaded)
        assertEquals(0, result.skipped)
        assertEquals(listOf("_incoming/x/a.jpg"), smb.puts)
    }

    @Test
    fun changedMtimeUploadsAgain() = runTest {
        ledger.recordSuccess("x:a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")

        val result = engine.sync(listOf(file("/a.jpg", mtime = 2000)))

        assertEquals(1, result.uploaded)
        assertEquals(listOf("_incoming/x/a.jpg"), smb.puts)
    }

    @Test
    fun failedUploadIsRecordedAndRetried() = runTest {
        smb.failPut = true
        val first = engine.sync(listOf(file("/a.jpg")))
        assertEquals(1, first.failed)
        assertEquals(1, smb.puts.size)

        smb.failPut = false
        val second = engine.sync(listOf(file("/a.jpg")))
        assertEquals(1, second.uploaded)
        assertEquals(2, smb.puts.size)
    }
}

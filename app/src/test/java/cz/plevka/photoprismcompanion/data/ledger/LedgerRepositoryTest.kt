package cz.plevka.photoprismcompanion.data.ledger

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryLedgerStore : LedgerStore {
    private val entries = mutableMapOf<String, UploadHistory>()

    override fun find(localPath: String): UploadHistory? = entries[localPath]

    override fun upsert(entry: UploadHistory) {
        entries[entry.localPath] = entry
    }

    override fun clear() {
        entries.clear()
    }
}

class LedgerRepositoryTest {
    private val repo = LedgerRepository(InMemoryLedgerStore())

    @Test
    fun skipsExactMatch() {
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        assertTrue(repo.isUploaded("/a.jpg", 10, 1000))
    }

    @Test
    fun changedSizeIsNotUploaded() {
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        assertFalse(repo.isUploaded("/a.jpg", 11, 1000))
    }

    @Test
    fun changedMtimeIsNotUploaded() {
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        assertFalse(repo.isUploaded("/a.jpg", 10, 2000))
    }

    @Test
    fun failedEntryIsNotUploaded() {
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        repo.recordFailure("/a.jpg", 10, 1000, "network")
        assertFalse(repo.isUploaded("/a.jpg", 10, 1000))
    }

    @Test
    fun successReplacesFailure() {
        repo.recordFailure("/a.jpg", 10, 1000, "network")
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        assertTrue(repo.isUploaded("/a.jpg", 10, 1000))
    }

    @Test
    fun clearRemovesEverything() {
        repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
        repo.clearAll()
        assertFalse(repo.isUploaded("/a.jpg", 10, 1000))
    }
}

package cz.plevka.photoprismcompanion.data.ledger

interface LedgerStore {
    fun find(localPath: String): UploadHistory?
    fun upsert(entry: UploadHistory)
    fun clear()
}

class RoomLedgerStore(private val dao: UploadHistoryDao) : LedgerStore {
    override fun find(localPath: String): UploadHistory? = dao.find(localPath)
    override fun upsert(entry: UploadHistory) = dao.upsert(entry)
    override fun clear() = dao.clear()
}

class LedgerRepository(private val store: LedgerStore) {
    fun isUploaded(localPath: String, size: Long, mtime: Long): Boolean {
        val entry = store.find(localPath) ?: return false
        return entry.status == STATUS_UPLOADED &&
            entry.size == size &&
            entry.mtime == mtime
    }

    fun recordSuccess(
        localPath: String,
        size: Long,
        mtime: Long,
        remotePath: String,
        deviceName: String,
        sha1: String? = null,
        now: Long = System.currentTimeMillis()
    ) {
        store.upsert(
            UploadHistory(
                localPath = localPath,
                size = size,
                mtime = mtime,
                sha1 = sha1,
                remotePath = remotePath,
                deviceName = deviceName,
                uploadedAt = now,
                status = STATUS_UPLOADED,
                lastError = null
            )
        )
    }

    fun recordFailure(
        localPath: String,
        size: Long,
        mtime: Long,
        error: String
    ) {
        val existing = store.find(localPath)
        store.upsert(
            UploadHistory(
                localPath = localPath,
                size = size,
                mtime = mtime,
                sha1 = existing?.sha1,
                remotePath = existing?.remotePath ?: "",
                deviceName = existing?.deviceName ?: "",
                uploadedAt = existing?.uploadedAt ?: 0L,
                status = STATUS_FAILED,
                lastError = error
            )
        )
    }

    fun clearAll() = store.clear()
}

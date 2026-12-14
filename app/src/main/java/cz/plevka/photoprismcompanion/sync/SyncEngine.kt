package cz.plevka.photoprismcompanion.sync

import cz.plevka.photoprismcompanion.data.ledger.LedgerRepository
import cz.plevka.photoprismcompanion.data.smb.SmbClient

data class SyncResult(
    val uploaded: Int,
    val skipped: Int,
    val failed: Int
)

class SyncEngine(
    private val ledger: LedgerRepository,
    private val smb: SmbClient,
    private val inboxPath: String,
    private val deviceName: String
) {
    suspend fun sync(files: List<SourceFile>): SyncResult {
        var uploaded = 0
        var skipped = 0
        var failed = 0

        for (file in files) {
            val ledgerKey = "$deviceName:${file.relativePath.trimStart('/')}"
            if (ledger.isUploaded(ledgerKey, file.size, file.mtime)) {
                skipped++
                continue
            }

            val remotePath = "$inboxPath/${file.relativePath.trimStart('/')}"
            val result = smb.put(remotePath) { file.open() }
            if (result.isSuccess) {
                ledger.recordSuccess(
                    localPath = ledgerKey,
                    size = file.size,
                    mtime = file.mtime,
                    remotePath = remotePath,
                    deviceName = deviceName
                )
                uploaded++
            } else {
                ledger.recordFailure(
                    localPath = ledgerKey,
                    size = file.size,
                    mtime = file.mtime,
                    error = result.exceptionOrNull()?.message ?: "upload failed"
                )
                failed++
            }
        }

        return SyncResult(uploaded = uploaded, skipped = skipped, failed = failed)
    }
}

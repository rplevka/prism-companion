package cz.plevka.photoprismcompanion.sync

import cz.plevka.photoprismcompanion.data.ledger.LedgerRepository
import cz.plevka.photoprismcompanion.data.smb.SmbClient

data class SyncResult(
    val uploaded: Int,
    val skipped: Int,
    val failed: Int,
    val failedPairs: Int = 0
)

data class SyncProgress(
    val total: Int = 0,
    val processed: Int = 0,
    val uploaded: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val current: String = "",
    val phase: String = ""
)

class SyncEngine(
    private val ledger: LedgerRepository,
    private val smb: SmbClient,
    private val inboxPath: String,
    private val deviceName: String,
    private val ledgerScope: String = ""
) {
    suspend fun sync(
        files: List<SourceFile>,
        onProgress: suspend (SyncProgress) -> Unit = {}
    ): SyncResult {
        var uploaded = 0
        var skipped = 0
        var failed = 0

        files.forEachIndexed { index, file ->
            val ledgerKey = buildString {
                append(deviceName)
                append(':')
                if (ledgerScope.isNotEmpty()) {
                    append(ledgerScope)
                    append(':')
                }
                append(file.relativePath.trimStart('/'))
            }

            if (ledger.isUploaded(ledgerKey, file.size, file.mtime)) {
                skipped++
            } else {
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

            onProgress(
                SyncProgress(
                    total = files.size,
                    processed = index + 1,
                    uploaded = uploaded,
                    skipped = skipped,
                    failed = failed,
                    current = file.relativePath,
                    phase = "Uploading"
                )
            )
        }

        return SyncResult(uploaded = uploaded, skipped = skipped, failed = failed)
    }
}

package cz.plevka.prismcompanion.sync

import android.content.Context
import android.net.Uri
import cz.plevka.prismcompanion.data.ledger.LedgerBackup
import cz.plevka.prismcompanion.data.ledger.LedgerDatabase
import cz.plevka.prismcompanion.data.ledger.LedgerRepository
import cz.plevka.prismcompanion.data.ledger.RoomLedgerStore
import cz.plevka.prismcompanion.data.ledger.RUN_FAILED
import cz.plevka.prismcompanion.data.ledger.RUN_PARTIAL
import cz.plevka.prismcompanion.data.ledger.RUN_SUCCESS
import cz.plevka.prismcompanion.data.ledger.SyncRun
import cz.plevka.prismcompanion.data.prefs.AppSettings
import cz.plevka.prismcompanion.data.prefs.FolderPair
import cz.plevka.prismcompanion.data.smb.SmbClientImpl
import cz.plevka.prismcompanion.data.smb.SmbConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SyncRunner {
    suspend fun run(
        context: Context,
        settings: AppSettings,
        onProgress: suspend (SyncProgress) -> Unit = {}
    ): SyncResult {
        val activePairs = settings.pairs.filter { it.enabled && it.sourceTreeUri.isNotBlank() }
        require(activePairs.isNotEmpty()) { "Add at least one enabled folder pair" }

        onProgress(SyncProgress(phase = "Opening ledger"))
        var db = LedgerDatabase.get(context)
        val smb = SmbClientImpl(
            SmbConfig(
                host = settings.host,
                port = settings.port,
                share = settings.share,
                basePath = settings.inboxPath,
                domain = settings.domain,
                user = settings.user,
                password = settings.password
            )
        )
        try {
            onProgress(SyncProgress(phase = "Testing SMB connection"))
            requireSmbReady(smb)
            onProgress(SyncProgress(phase = "Restoring last sync state"))
            if (LedgerBackup.restoreIfEmpty(context, db, smb, settings.deviceId)) {
                db = LedgerDatabase.get(context)
            }
            onProgress(SyncProgress(phase = "Ledger ready"))
            val ledger = LedgerRepository(RoomLedgerStore(db.uploadHistoryDao()))
            val runDao = db.syncRunDao()

            val scans = mutableListOf<Pair<FolderPair, List<SourceFile>>>()
            for (pair in activePairs) {
                onProgress(SyncProgress(phase = "Scanning ${pair.name}"))
                val files = withContext(Dispatchers.IO) {
                    SafMediaScanner(context, Uri.parse(pair.sourceTreeUri)).scan()
                }
                onProgress(SyncProgress(phase = "Found ${files.size} files in ${pair.name}"))
                scans += pair to files
            }
            val total = scans.sumOf { it.second.size }
            onProgress(SyncProgress(phase = "Found $total files in ${scans.size} folder pair(s)"))
            var baseProcessed = 0
            var uploaded = 0
            var skipped = 0
            var failed = 0
            var failedPairs = 0

            for ((pair, files) in scans) {
                val startedAt = System.currentTimeMillis()
                val runId = runDao.insert(
                    SyncRun(
                        pairId = pair.id,
                        pairName = pair.name,
                        startedAt = startedAt,
                        total = files.size
                    )
                )
                var lastDbUpdate = 0L
                var lastProgress = SyncProgress(files.size, 0, 0, 0, 0, "")
                val base = baseProcessed

                try {
                    val inbox = joinPath(settings.inboxPath, pair.targetSubdir)
                    val scope = ledgerScopeFor(pair.targetSubdir)
                    val engine = SyncEngine(ledger, smb, inbox, settings.deviceId, scope)
                    val result = engine.sync(files) { progress ->
                        lastProgress = progress
                        val now = System.currentTimeMillis()
                        if (now - lastDbUpdate >= 500 || progress.processed == progress.total) {
                            lastDbUpdate = now
                            runDao.updateProgress(
                                id = runId,
                                processed = progress.processed,
                                uploaded = progress.uploaded,
                                skipped = progress.skipped,
                                failed = progress.failed,
                                total = progress.total
                            )
                        }
                        onProgress(
                            SyncProgress(
                                total = total,
                                processed = base + progress.processed,
                                uploaded = uploaded + progress.uploaded,
                                skipped = skipped + progress.skipped,
                                failed = failed + progress.failed,
                                current = progress.current,
                                phase = "Syncing ${pair.name}"
                            )
                        )
                    }

                    val status = if (result.failed > 0) RUN_PARTIAL else RUN_SUCCESS
                    runDao.finish(
                        id = runId,
                        finishedAt = System.currentTimeMillis(),
                        status = status,
                        processed = files.size,
                        uploaded = result.uploaded,
                        skipped = result.skipped,
                        failed = result.failed,
                        total = files.size,
                        error = null
                    )
                    uploaded += result.uploaded
                    skipped += result.skipped
                    failed += result.failed
                } catch (t: Throwable) {
                    failedPairs++
                    runDao.finish(
                        id = runId,
                        finishedAt = System.currentTimeMillis(),
                        status = RUN_FAILED,
                        processed = lastProgress.processed,
                        uploaded = lastProgress.uploaded,
                        skipped = lastProgress.skipped,
                        failed = lastProgress.failed,
                        total = files.size,
                        error = t.message ?: t::class.java.simpleName
                    )
                }
                baseProcessed += files.size
            }

            onProgress(SyncProgress(phase = "Backing up ledger"))
            LedgerBackup.backup(context, db, smb, settings.deviceId)
            runDao.prune(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
            onProgress(SyncProgress(phase = "Done"))
            return SyncResult(uploaded, skipped, failed, failedPairs)
        } finally {
            smb.close()
        }
    }

    private fun joinPath(base: String, sub: String): String {
        val trimmed = sub.trim('/')
        return if (trimmed.isEmpty()) base.trimEnd('/') else "${base.trimEnd('/')}/$trimmed"
    }
}

package cz.plevka.photoprismcompanion.sync

import android.content.Context
import android.net.Uri
import cz.plevka.photoprismcompanion.data.ledger.LedgerBackup
import cz.plevka.photoprismcompanion.data.ledger.LedgerDatabase
import cz.plevka.photoprismcompanion.data.ledger.LedgerRepository
import cz.plevka.photoprismcompanion.data.ledger.RoomLedgerStore
import cz.plevka.photoprismcompanion.data.prefs.AppSettings
import cz.plevka.photoprismcompanion.data.smb.SmbClientImpl
import cz.plevka.photoprismcompanion.data.smb.SmbConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SyncRunner {
    suspend fun run(
        context: Context,
        settings: AppSettings,
        onProgress: (SyncProgress) -> Unit = {}
    ): SyncResult {
        val activePairs = settings.pairs.filter { it.enabled && it.sourceTreeUri.isNotBlank() }
        require(activePairs.isNotEmpty()) { "Add at least one enabled folder pair" }

        var db = LedgerDatabase.create(context)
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
        if (LedgerBackup.restoreIfEmpty(context, db, smb, settings.deviceName)) {
            db = LedgerDatabase.create(context)
        }
        val ledger = LedgerRepository(RoomLedgerStore(db.uploadHistoryDao()))

        val scans = activePairs.map { pair ->
            val files = withContext(Dispatchers.IO) {
                SafMediaScanner(context, Uri.parse(pair.sourceTreeUri)).scan()
            }
            pair to files
        }
        val total = scans.sumOf { it.second.size }
        var baseProcessed = 0
        var uploaded = 0
        var skipped = 0
        var failed = 0

        for ((pair, files) in scans) {
            val inbox = joinPath(settings.inboxPath, pair.targetSubdir)
            val scope = if (pair.id == "default") "" else pair.id
            val engine = SyncEngine(ledger, smb, inbox, settings.deviceName, scope)
            val base = baseProcessed
            val result = engine.sync(files) { progress ->
                onProgress(
                    SyncProgress(
                        total = total,
                        processed = base + progress.processed,
                        uploaded = uploaded + progress.uploaded,
                        skipped = skipped + progress.skipped,
                        failed = failed + progress.failed,
                        current = progress.current
                    )
                )
            }
            uploaded += result.uploaded
            skipped += result.skipped
            failed += result.failed
            baseProcessed += files.size
        }

        LedgerBackup.backup(context, db, smb, settings.deviceName)
        return SyncResult(uploaded = uploaded, skipped = skipped, failed = failed)
    }

    private fun joinPath(base: String, sub: String): String {
        val trimmed = sub.trim('/')
        return if (trimmed.isEmpty()) base.trimEnd('/') else "${base.trimEnd('/')}/$trimmed"
    }
}

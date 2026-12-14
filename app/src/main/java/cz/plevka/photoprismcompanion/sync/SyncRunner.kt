package cz.plevka.photoprismcompanion.sync

import android.content.Context
import android.net.Uri
import cz.plevka.photoprismcompanion.data.ledger.LedgerDatabase
import cz.plevka.photoprismcompanion.data.ledger.LedgerRepository
import cz.plevka.photoprismcompanion.data.ledger.RoomLedgerStore
import cz.plevka.photoprismcompanion.data.prefs.AppSettings
import cz.plevka.photoprismcompanion.data.smb.SmbClientImpl
import cz.plevka.photoprismcompanion.data.smb.SmbConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SyncRunner {
    suspend fun run(context: Context, settings: AppSettings): SyncResult {
        require(settings.sourceTreeUri.isNotBlank()) { "Choose a source folder first" }
        val db = LedgerDatabase.create(context)
        val ledger = LedgerRepository(RoomLedgerStore(db.uploadHistoryDao()))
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
        val scanner = SafMediaScanner(context, Uri.parse(settings.sourceTreeUri))
        val files = withContext(Dispatchers.IO) { scanner.scan() }
        return SyncEngine(ledger, smb, settings.inboxPath, settings.deviceName).sync(files)
    }
}

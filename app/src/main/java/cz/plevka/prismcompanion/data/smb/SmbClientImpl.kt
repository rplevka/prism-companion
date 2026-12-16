package cz.plevka.prismcompanion.data.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.InputStream

class SmbClientImpl(private val config: SmbConfig) : SmbClient {
    private val lock = Any()
    private var client: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null

    override suspend fun test(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withShare { share ->
                share.list("")
            }
            Unit
        }
    }

    override suspend fun put(
        remotePath: String,
        open: () -> InputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withShare { share ->
                ensureParent(share, remotePath)
                val tmpPath = "$remotePath.tmp"
                share.openFile(
                    tmpPath,
                    setOf(AccessMask.GENERIC_WRITE),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                ).use { remote ->
                    remote.outputStream.use { output ->
                        open().use { input -> input.copyTo(output) }
                    }
                    remote.rename(remotePath, true)
                }
            }
            Unit
        }
    }

    override suspend fun get(
        remotePath: String,
        sink: (InputStream) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withShare { share ->
                share.openFile(
                    remotePath,
                    setOf(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                ).use { remote ->
                    remote.inputStream.use(sink)
                }
            }
            Unit
        }
    }

    override suspend fun move(from: String, to: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                withShare { share ->
                    ensureParent(share, to)
                    share.openFile(
                        from,
                        setOf(AccessMask.DELETE, AccessMask.GENERIC_READ),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                    ).use { remote ->
                        remote.rename(to, true)
                    }
                }
                Unit
            }
        }

    override suspend fun mkdirs(path: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                withShare { share -> ensureDirs(share, path) }
                Unit
            }
        }

    override suspend fun close() {
        withContext(NonCancellable + Dispatchers.IO) {
            synchronized(lock) { closeLocked() }
        }
    }

    private fun ensureParent(share: DiskShare, path: String) {
        val parent = path.substringBeforeLast('/', "")
        if (parent.isNotEmpty()) ensureDirs(share, parent)
    }

    private fun ensureDirs(share: DiskShare, path: String) {
        var current = ""
        for (part in path.split('/')) {
            if (part.isEmpty()) continue
            current = if (current.isEmpty()) part else "$current/$part"
            if (!share.folderExists(current)) share.mkdir(current)
        }
    }

    private fun <T> withShare(block: (DiskShare) -> T): T = synchronized(lock) {
        val current = openShareLocked()
        try {
            block(current)
        } catch (t: Throwable) {
            closeLocked()
            throw t
        }
    }

    private fun openShareLocked(): DiskShare {
        val existing = share
        if (existing != null && connection?.isConnected == true) return existing
        closeLocked()

        val newClient = SMBClient()
        val newConnection = newClient.connect(config.host, config.port)
        var newSession: Session? = null
        try {
            val auth = AuthenticationContext(
                config.user,
                config.password.toCharArray(),
                config.domain.ifBlank { null }
            )
            newSession = newConnection.authenticate(auth)
            val newShare = newSession.connectShare(config.share) as DiskShare
            client = newClient
            connection = newConnection
            session = newSession
            share = newShare
            return newShare
        } catch (t: Throwable) {
            runCatching { newSession?.close() }
            runCatching { newConnection.close() }
            runCatching { newClient.close() }
            throw t
        }
    }

    private fun closeLocked() {
        runCatching { share?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { client?.close() }
        share = null
        session = null
        connection = null
        client = null
    }
}

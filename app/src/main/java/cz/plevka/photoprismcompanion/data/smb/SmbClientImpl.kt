package cz.plevka.photoprismcompanion.data.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

class SmbClientImpl(private val config: SmbConfig) : SmbClient {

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

    private fun <T> withShare(block: (DiskShare) -> T): T {
        val client = SMBClient()
        val connection = client.connect(config.host, config.port)
        try {
            val auth = AuthenticationContext(
                config.user,
                config.password.toCharArray(),
                config.domain.ifBlank { null }
            )
            val session = connection.authenticate(auth)
            val share = session.connectShare(config.share) as DiskShare
            try {
                return block(share)
            } finally {
                share.close()
            }
        } finally {
            connection.close()
        }
    }
}

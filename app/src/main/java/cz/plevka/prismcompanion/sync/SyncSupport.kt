package cz.plevka.prismcompanion.sync

import cz.plevka.prismcompanion.data.smb.SmbClient

internal fun ledgerScopeFor(targetSubdir: String): String = targetSubdir.trim('/')

internal suspend fun requireSmbReady(smb: SmbClient) {
    val result = smb.test()
    val cause = result.exceptionOrNull() ?: return
    throw IllegalStateException(
        "SMB connection failed: ${cause.message ?: cause::class.java.simpleName}",
        cause
    )
}

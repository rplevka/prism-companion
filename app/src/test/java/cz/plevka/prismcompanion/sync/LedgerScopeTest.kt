package cz.plevka.prismcompanion.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerScopeTest {
    @Test
    fun blankTargetUsesUnscopedLedger() {
        assertEquals("", ledgerScopeFor(""))
    }

    @Test
    fun targetSubdirBecomesScope() {
        assertEquals("Camera", ledgerScopeFor("Camera"))
    }

    @Test
    fun targetSlashesAreTrimmed() {
        assertEquals("Camera", ledgerScopeFor("/Camera/"))
    }
}

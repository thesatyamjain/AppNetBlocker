package com.appnet.blocker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaUpdaterTest {

    @Test
    fun isNewerVersion_handlesSemverAndPrefix() {
        assertTrue(OtaUpdater.isNewerVersion("v0.2.0", "0.1.1"))
        assertTrue(OtaUpdater.isNewerVersion("v0.1.10", "0.1.9"))
        assertFalse(OtaUpdater.isNewerVersion("v0.1.1", "0.1.1"))
        assertFalse(OtaUpdater.isNewerVersion("v0.1.0", "0.2.0"))
        assertFalse(OtaUpdater.isNewerVersion("invalid", "0.1.0"))
    }
}

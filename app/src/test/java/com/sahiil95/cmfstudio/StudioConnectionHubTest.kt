package com.sahiil95.cmfstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioConnectionHubTest {

    @Test
    fun modeDefaultsToDirectWhenUnsetOrUnknown() {
        assertEquals(ConnectionMode.DIRECT, ConnectionMode.fromPref(null))
        assertEquals(ConnectionMode.DIRECT, ConnectionMode.fromPref("unknown"))
        assertEquals(ConnectionMode.DIRECT, ConnectionMode.fromPref("direct"))
        assertEquals(ConnectionMode.SIDE_BY_SIDE, ConnectionMode.fromPref("side_by_side"))
    }

    @Test
    fun directBleRunsOnlyInDirectMode() {
        assertTrue(StudioConnectionHub.shouldRunDirectBle(ConnectionMode.DIRECT))
        assertFalse(StudioConnectionHub.shouldRunDirectBle(ConnectionMode.SIDE_BY_SIDE))
    }

    @Test
    fun fmcDefersOnlyDuringExclusiveTransfer() {
        assertTrue(StudioConnectionHub.shouldDeferFmcChannel(true))
        assertFalse(StudioConnectionHub.shouldDeferFmcChannel(false))
    }

    @Test
    fun macSuffixIsMaskedSafely() {
        assertNull(StudioConnectionHub.maskMacSuffix(null))
        assertNull(StudioConnectionHub.maskMacSuffix("   "))
        assertEquals("··:EE:FF", StudioConnectionHub.maskMacSuffix("aa:bb:cc:dd:ee:ff"))
    }
}

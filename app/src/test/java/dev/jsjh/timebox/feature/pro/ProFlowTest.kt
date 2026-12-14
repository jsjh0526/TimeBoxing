package dev.jsjh.timebox.feature.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProFlowTest {
    @Test fun guestPaywallWaitsForLoginAndMigrationAndConsumesOnlyOnce() {
        val flow = ProFlow()
        flow.openPro("widget_locked", false)
        assertEquals("widget_locked", flow.beginLogin())
        flow.finishLoginIfReady(false)
        assertNull(flow.paywallEntry)
        assertTrue(flow.blocking)
        flow.finishLoginIfReady(true)
        assertEquals("widget_locked", flow.paywallEntry)
        flow.closePaywall()
        flow.finishLoginIfReady(true)
        assertFalse(flow.blocking)
    }

    @Test fun cancelledLoginCannotOpenThePaywallOnAnUnrelatedLogin() {
        val flow = ProFlow()
        flow.openPro(PRO_SETTINGS_ENTRY, false)
        flow.beginLogin()
        flow.cancelLogin()
        flow.finishLoginIfReady(true)
        assertNull(flow.paywallEntry)
    }
}

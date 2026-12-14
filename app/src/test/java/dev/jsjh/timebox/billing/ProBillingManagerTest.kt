package dev.jsjh.timebox.billing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProBillingManagerTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun thrownLookupPreservesCachedEntitlementAndVerificationTime() = runBlocking {
        val verifiedAt = System.currentTimeMillis() - 60_000L
        ProEntitlementStore.save(context, ProEntitlement.ActiveSubscription("monthly", true, "owned"), verifiedAt)
        val before = ProEntitlementStore.read(context)
        val expiresAt = ProEntitlementStore.subscriptionExpiryMillis(context)
        val manager = ProBillingManager(context) { throw IllegalStateException("Play lookup failed") }

        assertFalse(manager.refreshEntitlements())

        assertEquals(before, ProEntitlementStore.read(context))
        assertEquals(expiresAt, ProEntitlementStore.subscriptionExpiryMillis(context))
        assertEquals(before, manager.uiState.value.entitlement)
        assertTrue(manager.uiState.value.purchaseCheckFinished)
        assertFalse(manager.uiState.value.isCheckingPurchases)
        assertFalse(manager.uiState.value.purchasesVerified)
    }

    @Test fun thrownInitialLookupFinishesCheckForFreeUsers() = runBlocking {
        val manager = ProBillingManager(context) { throw IllegalStateException("Play lookup failed") }
        assertFalse(manager.uiState.value.purchaseCheckFinished)

        assertFalse(manager.refreshEntitlements())

        assertEquals(ProEntitlement.Free, manager.uiState.value.entitlement)
        assertTrue(manager.uiState.value.purchaseCheckFinished)
        assertFalse(manager.uiState.value.isCheckingPurchases)
        assertFalse(manager.uiState.value.purchasesVerified)
    }
}

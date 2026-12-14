package dev.jsjh.timebox.billing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.jsjh.timebox.auth.ActiveUserStore
import dev.jsjh.timebox.widget.WidgetAccessStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class ProEntitlementStoreTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun unknownSubscriptionHasSevenDayTtlAndLifetimeRejectsFutureVerification() {
        val verified = 100_000L
        ProEntitlementStore.save(context, ProEntitlement.ActiveSubscription(null, true, "token"), verified)
        assertTrue(ProEntitlementStore.isCachedProValid(context, verified + TimeUnit.DAYS.toMillis(7)))
        assertFalse(ProEntitlementStore.isCachedProValid(context, verified + TimeUnit.DAYS.toMillis(7) + 1_000L))
        ProEntitlementStore.save(context, ProEntitlement.Lifetime("token", false), verified)
        assertTrue(ProEntitlementStore.isCachedProValid(context, verified + TimeUnit.DAYS.toMillis(8)))
        assertFalse(ProEntitlementStore.isCachedProValid(context, verified - 1))
    }

    @Test fun activeOwnershipRequiresLoginButIsNotBoundToOneAppAccount() {
        ActiveUserStore.saveGuest(context)
        assertFalse(WidgetAccessStore.isUnlocked(context))
        ProEntitlementStore.save(context, ProEntitlement.Lifetime("token", false))
        assertFalse(WidgetAccessStore.isUnlocked(context))
        ActiveUserStore.saveLoggedIn(context, "account-a")
        assertTrue(WidgetAccessStore.isUnlocked(context))
        ActiveUserStore.saveLoggedIn(context, "account-b")
        assertTrue(WidgetAccessStore.isUnlocked(context))
        ActiveUserStore.clear(context)
        assertFalse(WidgetAccessStore.isUnlocked(context))
    }

    @Test fun planLookupAndCompletionAreTokenSpecific() {
        ProEntitlementStore.recordPlan(context, "first-token", "monthly")
        assertEquals("monthly", ProEntitlementStore.knownPlan(context, "first-token"))
        assertNull(ProEntitlementStore.knownPlan(context, "another-token"))
        assertTrue(ProEntitlementStore.markCompletionOnce(context, "first-token"))
        assertFalse(ProEntitlementStore.markCompletionOnce(context, "first-token"))
        assertTrue(ProEntitlementStore.markCompletionOnce(context, "another-token"))
        assertEquals(64, billingHash("example-app-account").length)
    }

    @Test fun trialUsesTheOriginalStartAndFallsBackToThePlanAtSevenDays() {
        val start = 100_000L
        val end = start + TimeUnit.DAYS.toMillis(7)
        listOf("monthly", "annual").forEach { plan ->
            val subscription = ProEntitlement.ActiveSubscription(plan, true, "trial-$plan")
            assertTrue(ProEntitlementStore.markCompletionOnce(context, subscription.purchaseToken, start))
            assertFalse(ProEntitlementStore.markCompletionOnce(context, subscription.purchaseToken, start + 1_000L))
            ProEntitlementStore.save(context, subscription, start)

            assertEquals(plan, ProEntitlementStore.analyticsStatus(context, subscription, start - 1L))
            assertEquals("trial", ProEntitlementStore.analyticsStatus(context, subscription, start))
            assertEquals("trial", ProEntitlementStore.analyticsStatus(context, ProEntitlementStore.read(context), end - 1L))
            assertEquals(plan, ProEntitlementStore.analyticsStatus(context, subscription, end))
            assertEquals(plan, ProEntitlementStore.analyticsStatus(context, subscription, end + 1L))
        }
    }

    @Test fun aDifferentTokenOrPaidPurchaseNeverInheritsATrial() {
        val start = 100_000L
        val trial = ProEntitlement.ActiveSubscription("monthly", true, "trial-token")
        assertTrue(ProEntitlementStore.markCompletionOnce(context, trial.purchaseToken, start))
        ProEntitlementStore.save(context, trial, start)

        listOf("monthly", "annual").forEach { plan ->
            val paid = ProEntitlement.ActiveSubscription(plan, true, "paid-$plan")
            assertTrue(ProEntitlementStore.markCompletionOnce(context, paid.purchaseToken))
            assertEquals(plan, ProEntitlementStore.analyticsStatus(context, paid, start + 1L))
        }
        assertEquals("free", ProEntitlementStore.analyticsStatus(context, ProEntitlement.Free, start + 1L))
        assertEquals("lifetime", ProEntitlementStore.analyticsStatus(context, ProEntitlement.Lifetime("life", false), start + 1L))
    }

    @Test fun guestRewardTransfersOnceAndDoesNotReplaceLongerAccountAccess() {
        ActiveUserStore.saveGuest(context)
        val guestExpiry = WidgetAccessStore.extendByReward(context)
        ActiveUserStore.saveLoggedIn(context, "account-a")
        val longer = WidgetAccessStore.extendByReward(context).let { WidgetAccessStore.extendByReward(context) }
        assertTrue(longer > guestExpiry)
        WidgetAccessStore.migrateGuestAccessTo(context, "account-a")
        assertEquals(longer, WidgetAccessStore.unlockedUntilMillis(context))
        ActiveUserStore.saveGuest(context)
        assertEquals(0L, WidgetAccessStore.unlockedUntilMillis(context))
        ActiveUserStore.saveLoggedIn(context, "account-b")
        WidgetAccessStore.migrateGuestAccessTo(context, "account-b")
        assertFalse(WidgetAccessStore.isUnlocked(context))
    }
}

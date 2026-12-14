package dev.jsjh.timebox.billing

import dev.jsjh.timebox.billing.ProEntitlement.ActiveSubscription
import dev.jsjh.timebox.billing.ProEntitlement.Free
import dev.jsjh.timebox.billing.ProEntitlement.Lifetime
import dev.jsjh.timebox.billing.ProEntitlement.Pending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProEntitlementTest {
    private val subscription = PlayPurchase(ProPlan.MONTHLY.productId, "subscription-token", PlayPurchaseState.PURCHASED, autoRenewing = true)
    private val lifetime = PlayPurchase(ProPlan.LIFETIME.productId, "lifetime-token", PlayPurchaseState.PURCHASED)
    private val active = ActiveSubscription("monthly", true, subscription.token)

    @Test fun `one or both failed lookups cannot clear ownership`() {
        listOf(PurchaseLookup(emptyList(), null), PurchaseLookup(null, emptyList()), PurchaseLookup(null, null)).forEach {
            assertNull(reconcileEntitlement(it, active) { "monthly" })
            assertNull(reconcileEntitlement(it, Lifetime(lifetime.token, true)) { "monthly" })
        }
        assertEquals(Free, reconcileEntitlement(PurchaseLookup(emptyList(), emptyList()), active) { "monthly" })
    }

    @Test fun `a successful partial lookup can upgrade but cannot erase an unchecked lifetime`() {
        assertNull(reconcileEntitlement(PurchaseLookup(listOf(subscription), null), Lifetime(lifetime.token, true)) { "monthly" })
        assertEquals(active, reconcileEntitlement(PurchaseLookup(listOf(subscription), null), Free) { "monthly" })
        assertEquals(Lifetime(lifetime.token, false), reconcileEntitlement(PurchaseLookup(null, listOf(lifetime)), active) { "monthly" })
        assertEquals(Lifetime(lifetime.token, true), reconcileEntitlement(PurchaseLookup(null, listOf(lifetime)), Lifetime(lifetime.token, true)) { null })
    }

    @Test fun `lifetime warning requires ongoing renewal and pending does not override an active subscription`() {
        val pendingLifetime = lifetime.copy(state = PlayPurchaseState.PENDING)
        assertEquals(active, reconcileEntitlement(PurchaseLookup(listOf(subscription), listOf(pendingLifetime)), Free) { "monthly" })
        assertEquals(Pending(lifetime.productId), reconcileEntitlement(PurchaseLookup(emptyList(), listOf(pendingLifetime)), Free) { null })
        assertEquals(Lifetime(lifetime.token, true), reconcileEntitlement(PurchaseLookup(listOf(subscription), listOf(lifetime)), active) { "monthly" })
        assertEquals(Lifetime(lifetime.token, false), reconcileEntitlement(PurchaseLookup(listOf(subscription.copy(autoRenewing = false)), listOf(lifetime)), active) { "monthly" })
    }

    @Test fun `a successful callback fills a failed lookup without claiming complete verification`() {
        val result = PurchaseLookup(emptyList(), null).includingCallback(listOf(lifetime))
        assertFalse(result.complete)
        assertEquals(Lifetime(lifetime.token, false), reconcileEntitlement(result, Free) { null })
        val pending = lifetime.copy(state = PlayPurchaseState.PENDING)
        assertEquals(listOf(lifetime), PurchaseLookup(emptyList(), listOf(lifetime)).includingCallback(listOf(pending)).oneTime)
    }

    @Test fun `only a locally verified monthly token permits switching to annual`() {
        val unknown = reconcileEntitlement(PurchaseLookup(listOf(subscription), emptyList()), Free) { null }!!
        assertEquals(ActiveSubscription(null, true, subscription.token), unknown)
        assertFalse(unknown.canBuy(ProPlan.ANNUAL))
        assertFalse(unknown.canBuy(ProPlan.MONTHLY))
        assertTrue(unknown.canBuy(ProPlan.LIFETIME))
        assertTrue(active.canBuy(ProPlan.ANNUAL))
        assertFalse(active.copy(purchaseToken = "").canBuy(ProPlan.ANNUAL))
        assertFalse(active.copy(basePlanId = "annual").canBuy(ProPlan.ANNUAL))
        assertFalse(Lifetime(lifetime.token, false).canBuy(ProPlan.LIFETIME))
    }

    @Test fun `only completed purchase with a reliable request can be attributed`() {
        val annual = ProPlanOffer(ProPlan.ANNUAL, "19.90 USD", 19_900_000L, "USD")
        assertNull(completionEvent(subscription.copy(state = PlayPurchaseState.PENDING), annual, false))
        assertNull(completionEvent(subscription, null, false))
        assertNull(completionEvent(lifetime, annual, false))
        assertEquals(CompletionEvent.PLAN_CHANGED, completionEvent(subscription, annual, true))
        assertEquals(CompletionEvent.TRIAL, completionEvent(subscription, annual.copy(hasFreeTrial = true), false))
        assertEquals(CompletionEvent.PAID, completionEvent(subscription, annual, false))
    }

    @Test fun `discount uses recurring same currency amounts and hides zero and negative discounts`() {
        val monthly = ProPlanOffer(ProPlan.MONTHLY, "2,900", 2_900_000_000L, "KRW", true)
        val annual = ProPlanOffer(ProPlan.ANNUAL, "19,900", 19_900_000_000L, "KRW", true)
        assertEquals(43, annualDiscount(monthly, annual))
        assertNull(annualDiscount(monthly, annual.copy(priceCurrencyCode = "USD")))
        assertNull(annualDiscount(monthly, annual.copy(priceAmountMicros = 0)))
        assertNull(annualDiscount(monthly, annual.copy(priceAmountMicros = 34_800_000_000L)))
    }
}

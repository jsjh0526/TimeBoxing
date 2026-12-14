package dev.jsjh.timebox.billing

import dev.jsjh.timebox.billing.BillingProductConfig.BASE_PLAN_ANNUAL
import dev.jsjh.timebox.billing.BillingProductConfig.BASE_PLAN_MONTHLY
import dev.jsjh.timebox.billing.BillingProductConfig.LIFETIME_PRODUCT_ID
import dev.jsjh.timebox.billing.BillingProductConfig.SUBSCRIPTION_PRODUCT_ID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

sealed interface ProEntitlement {
    data object Free : ProEntitlement
    data class Pending(val productId: String) : ProEntitlement
    data class ActiveSubscription(
        val basePlanId: String?, val isAutoRenewing: Boolean, val purchaseToken: String
    ) : ProEntitlement
    data class Lifetime(val purchaseToken: String, val hasActiveSubscriptionWarning: Boolean) : ProEntitlement

    val isPro: Boolean get() = this is ActiveSubscription || this is Lifetime
}

enum class ProPlan(val analyticsName: String, internal val basePlanId: String?, internal val productId: String) {
    MONTHLY("monthly", BASE_PLAN_MONTHLY, SUBSCRIPTION_PRODUCT_ID),
    ANNUAL("annual", BASE_PLAN_ANNUAL, SUBSCRIPTION_PRODUCT_ID),
    LIFETIME("lifetime", null, LIFETIME_PRODUCT_ID)
}

data class ProPlanOffer(
    val plan: ProPlan,
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val priceCurrencyCode: String,
    val hasFreeTrial: Boolean = false,
    val discountPercent: Int? = null
)

enum class BillingNotice { UNAVAILABLE, CANCELLED, FAILED, WINDOW_NOT_READY, RESTORED, NOTHING_TO_RESTORE }

data class BillingUiState(
    val entitlement: ProEntitlement = ProEntitlement.Free,
    val subscriptionCacheExpiresAt: Long = 0,
    val offers: List<ProPlanOffer> = emptyList(),
    val isLoadingProducts: Boolean = false,
    val isCheckingPurchases: Boolean = false,
    val purchaseCheckFinished: Boolean = false,
    val isPurchasing: Boolean = false,
    val pendingProductId: String? = null,
    val purchasesVerified: Boolean = false,
    val notice: BillingNotice? = null,
    val lifetimeSwitchNotice: Boolean = false
)

internal enum class PlayPurchaseState { PENDING, PURCHASED }
internal data class PlayPurchase(
    val productId: String,
    val token: String,
    val state: PlayPurchaseState,
    val acknowledged: Boolean = false,
    val autoRenewing: Boolean = false,
    val accountHash: String? = null
)

internal data class PurchaseLookup(
    val subscriptions: List<PlayPurchase>?,
    val oneTime: List<PlayPurchase>?,
    val complete: Boolean = subscriptions != null && oneTime != null
) {
    val purchases: List<PlayPurchase> get() = subscriptions.orEmpty() + oneTime.orEmpty()
}

internal fun PurchaseLookup.includingCallback(confirmed: List<PlayPurchase>): PurchaseLookup {
    if (confirmed.isEmpty()) return this
    fun merge(queried: List<PlayPurchase>?, plan: ProPlan): List<PlayPurchase>? {
        val callback = confirmed.filter { it.productId == plan.productId }
        return if (callback.isEmpty()) queried else (callback + queried.orEmpty())
            .sortedByDescending { it.state == PlayPurchaseState.PURCHASED }.distinctBy { it.token }
    }
    return PurchaseLookup(merge(subscriptions, ProPlan.MONTHLY), merge(oneTime, ProPlan.LIFETIME), complete)
}

internal fun reconcileEntitlement(
    lookup: PurchaseLookup,
    current: ProEntitlement,
    knownPlan: (String) -> String?
): ProEntitlement? {
    val lifetime = lookup.oneTime?.firstOrNull { it.state == PlayPurchaseState.PURCHASED }
    val subscription = lookup.subscriptions?.firstOrNull { it.state == PlayPurchaseState.PURCHASED }
    if (lifetime != null) {
        val warning = subscription?.autoRenewing ?: (lookup.subscriptions == null &&
            (current as? ProEntitlement.Lifetime)?.hasActiveSubscriptionWarning == true)
        return ProEntitlement.Lifetime(lifetime.token, warning)
    }
    if (subscription != null) {
        if (lookup.oneTime == null && current is ProEntitlement.Lifetime) return null
        return ProEntitlement.ActiveSubscription(knownPlan(subscription.token), subscription.autoRenewing, subscription.token)
    }
    if (!lookup.complete && current.isPro) return null
    val pending = lookup.purchases.firstOrNull { it.state == PlayPurchaseState.PENDING }
    return when {
        pending != null -> ProEntitlement.Pending(pending.productId)
        lookup.complete -> ProEntitlement.Free
        else -> null
    }
}

internal fun ProEntitlement.canBuy(plan: ProPlan): Boolean = when (this) {
    ProEntitlement.Free -> true
    is ProEntitlement.Pending, is ProEntitlement.Lifetime -> false
    is ProEntitlement.ActiveSubscription -> plan == ProPlan.LIFETIME ||
        (plan == ProPlan.ANNUAL && basePlanId == BASE_PLAN_MONTHLY && purchaseToken.isNotBlank())
}

internal fun ProEntitlement.analyticsName(): String = when (this) {
    is ProEntitlement.Lifetime -> "lifetime"
    is ProEntitlement.ActiveSubscription -> basePlanId ?: "subscribed"
    else -> "free"
}

internal val subscriptionCacheMillis = TimeUnit.DAYS.toMillis(7)

internal fun isCachedEntitlementValid(entitlement: ProEntitlement, verifiedAt: Long, now: Long): Boolean =
    entitlement.isPro && verifiedAt > 0 && verifiedAt <= now &&
        (entitlement is ProEntitlement.Lifetime || now - verifiedAt <= subscriptionCacheMillis)

internal fun annualDiscount(monthly: ProPlanOffer?, annual: ProPlanOffer?): Int? {
    if (monthly == null || annual == null || monthly.priceCurrencyCode != annual.priceCurrencyCode ||
        monthly.priceAmountMicros <= 0L || annual.priceAmountMicros <= 0L) return null
    val monthlyYear = monthly.priceAmountMicros * 12.0
    return ((1.0 - annual.priceAmountMicros / monthlyYear) * 100).roundToInt().takeIf { it > 0 }
}

internal enum class CompletionEvent { PAID, TRIAL, PLAN_CHANGED }

internal fun completionEvent(purchase: PlayPurchase, offer: ProPlanOffer?, switching: Boolean): CompletionEvent? {
    if (purchase.state != PlayPurchaseState.PURCHASED || offer == null || purchase.productId != offer.plan.productId) return null
    return when {
        switching -> CompletionEvent.PLAN_CHANGED
        offer.hasFreeTrial -> CompletionEvent.TRIAL
        offer.priceAmountMicros > 0 && offer.priceCurrencyCode.isNotBlank() -> CompletionEvent.PAID
        else -> null
    }
}

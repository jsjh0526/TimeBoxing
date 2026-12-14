package dev.jsjh.timebox.billing

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.android.billingclient.api.BillingClient.BillingResponseCode
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.auth.ActiveUserStore
import dev.jsjh.timebox.ui.isReadyForExternalUi
import dev.jsjh.timebox.widget.TodoWidgetUpdater
import dev.jsjh.timebox.widget.WidgetAccessStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ProBillingManager internal constructor(
    private val context: Context,
    private val queryPurchases: (suspend () -> PurchaseLookup)? = null
) {
    private data class Attempt(
        val offer: ProPlanOffer,
        val entry: String,
        val accountHash: String,
        val oldSubscriptionToken: String?,
        val existingProductTokens: Set<String>,
        val ownerActivity: java.lang.ref.WeakReference<Activity>,
        val pendingToken: String? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gateway by lazy {
        PlayBillingGateway(context) { code, purchases -> scope.launch { handleUpdate(code, purchases) } }
    }
    private val operations = Mutex()
    private val acknowledgements = mutableSetOf<String>()
    private var playOffers = emptyList<PlayOffer>()
    private var attempt: Attempt? = null
    private var lastRefreshAt: Long? = null
    private var lastRefreshSuccessful = false
    private val _uiState = MutableStateFlow(BillingUiState(
        entitlement = if (ProEntitlementStore.isCachedProValid(context)) ProEntitlementStore.read(context) else ProEntitlement.Free,
        subscriptionCacheExpiresAt = ProEntitlementStore.subscriptionExpiryMillis(context)
    ))
    val uiState = _uiState.asStateFlow()

    suspend fun refreshEntitlements(force: Boolean = false, restoring: Boolean = false): Boolean =
        withContext(Dispatchers.Main.immediate) {
            operations.withLock {
                val recent = lastRefreshAt?.let { SystemClock.elapsedRealtime() - it < 2_000L } == true
                if (!force && recent) return@withLock lastRefreshSuccessful
                refreshLocked(restoring)
            }
        }

    private suspend fun refreshLocked(restoring: Boolean = false, callbackPurchases: List<PlayPurchase> = emptyList()): Boolean {
        _uiState.update { it.copy(isCheckingPurchases = true) }
        try {
            val result = runCatching { queryPurchases?.invoke() ?: gateway.purchases() }
                .getOrElse { failure ->
                    if (failure is CancellationException || failure !is Exception) throw failure
                    Log.w("ProBilling", "Purchase lookup failed: ${failure.javaClass.simpleName}")
                    PurchaseLookup(null, null)
                }.includingCallback(callbackPurchases)
            lastRefreshAt = SystemClock.elapsedRealtime()
            // Only a previously bound pending token may complete from a background query.
            attempt?.pendingToken?.let { token ->
                result.purchases.firstOrNull { it.token == token && it.state == PlayPurchaseState.PURCHASED }
                    ?.let { completeAttempt(it) }
            }
            val before = _uiState.value.entitlement
            val cached = ProEntitlementStore.read(context)
            val next = reconcileEntitlement(result, cached) { ProEntitlementStore.knownPlan(context, it) }
            if (next != null) ProEntitlementStore.save(context, next)
            val resolved = next ?: before.takeIf { !it.isPro || ProEntitlementStore.isCachedProValid(context) }
                ?: ProEntitlement.Free
            val pending = result.purchases.firstOrNull { it.state == PlayPurchaseState.PENDING }?.productId
            if (result.complete && attempt?.pendingToken != null && result.purchases.none { it.token == attempt?.pendingToken }) {
                attempt = null
            }
            _uiState.update {
                it.copy(
                    entitlement = resolved,
                    subscriptionCacheExpiresAt = ProEntitlementStore.subscriptionExpiryMillis(context),
                    pendingProductId = if (result.complete) pending else pending ?: it.pendingProductId,
                    purchasesVerified = result.complete,
                    isPurchasing = attempt != null && attempt?.pendingToken == null && it.isPurchasing,
                    offers = displayOffers(resolved)
                )
            }
            if (next != null && (cached.isPro || next.isPro)) WidgetAccessStore.scheduleExpiryRefresh(context)
            if (before != resolved || (next?.isPro == true && !cached.isPro)) TodoWidgetUpdater.requestUpdate(context)
            if (restoring) {
                val restored = _uiState.value.entitlement
                val confirmed = next?.isPro == true
                _uiState.update { it.copy(notice = when {
                    confirmed -> BillingNotice.RESTORED
                    !result.complete -> BillingNotice.UNAVAILABLE
                    restored is ProEntitlement.Pending -> null
                    else -> BillingNotice.NOTHING_TO_RESTORE
                }) }
                TimeBoxAnalytics.purchaseRestored(confirmed, restored.analyticsName())
            }
            val acknowledged = acknowledgePurchases(result.purchases)
            lastRefreshSuccessful = result.complete && acknowledged
            return lastRefreshSuccessful
        } finally {
            _uiState.update { it.copy(isCheckingPurchases = false, purchaseCheckFinished = true) }
        }
    }

    suspend fun loadProducts() = withContext(Dispatchers.Main.immediate) {
        if (_uiState.value.isLoadingProducts) return@withContext
        _uiState.update { it.copy(isLoadingProducts = true, notice = null) }
        try {
            playOffers = gateway.offers()
            _uiState.update { it.copy(offers = displayOffers(it.entitlement)) }
        } finally {
            _uiState.update { it.copy(isLoadingProducts = false) }
        }
    }

    private fun selectedOffers(entitlement: ProEntitlement): List<PlayOffer> = ProPlan.entries.mapNotNull { plan ->
        val available = playOffers.filter { it.display.plan == plan }
        available.firstOrNull { it.display.hasFreeTrial && entitlement == ProEntitlement.Free }
            ?: available.firstOrNull { !it.display.hasFreeTrial }
    }

    private fun displayOffers(entitlement: ProEntitlement): List<ProPlanOffer> {
        val offers = selectedOffers(entitlement).map { it.display }
        val discount = annualDiscount(offers.firstOrNull { it.plan == ProPlan.MONTHLY }, offers.firstOrNull { it.plan == ProPlan.ANNUAL })
        return offers.map { if (it.plan == ProPlan.ANNUAL) it.copy(discountPercent = discount) else it }
    }

    fun launchPurchase(activity: Activity, plan: ProPlan, entry: String, userId: String) {
        if (userId == "guest" || ActiveUserStore.readUserId(context) != userId || !activity.isReadyForExternalUi()) {
            _uiState.update { it.copy(notice = BillingNotice.WINDOW_NOT_READY) }
            return
        }
        val state = _uiState.value
        if (state.isPurchasing || state.isCheckingPurchases || state.pendingProductId != null) return
        if (!state.purchasesVerified || !state.entitlement.canBuy(plan)) return
        if (state.entitlement.isPro && !ProEntitlementStore.isEffectivePro(context)) {
            scope.launch { refreshEntitlements(force = true) }
            return
        }
        val offer = selectedOffers(state.entitlement).firstOrNull { it.display.plan == plan } ?: return
        val current = state.entitlement as? ProEntitlement.ActiveSubscription
        val accountHash = billingHash(userId)
        val started = Attempt(offer.display, entry, accountHash,
            current?.purchaseToken?.takeIf { plan == ProPlan.ANNUAL }, setOfNotNull(current?.purchaseToken),
            java.lang.ref.WeakReference(activity))
        attempt = started
        _uiState.update { it.copy(isPurchasing = true, notice = null) }
        TimeBoxAnalytics.purchaseStarted(entry, plan.analyticsName, plan.productId)
        val code = runCatching { gateway.launch(activity, offer, accountHash, started.oldSubscriptionToken) }
            .getOrDefault(BillingResponseCode.ERROR)
        if (code == BillingResponseCode.OK) {
            scope.launch {
                delay(10 * 60_000L)
                operations.withLock {
                    if (attempt === started) {
                        attempt = null
                        _uiState.update { it.copy(isPurchasing = false) }
                        refreshLocked()
                    }
                }
            }
        } else {
            scope.launch { handleUpdate(code, emptyList()) }
        }
    }

    private suspend fun handleUpdate(code: Int, purchases: List<PlayPurchase>) = operations.withLock {
        val request = attempt
        if (code != BillingResponseCode.OK) {
            attempt = null
            if (request != null) {
                val cancelled = code == BillingResponseCode.USER_CANCELED
                TimeBoxAnalytics.purchaseOutcome(request.entry, request.offer.plan.analyticsName, code, cancelled)
                _uiState.update { it.copy(isPurchasing = false, notice = if (cancelled) BillingNotice.CANCELLED else BillingNotice.FAILED) }
            }
            if (code == BillingResponseCode.ITEM_ALREADY_OWNED) refreshLocked()
            return@withLock
        }
        for (purchase in purchases) {
            val matching = request != null && purchase.productId == request.offer.plan.productId &&
                purchase.accountHash == request.accountHash &&
                (if (request.pendingToken != null) purchase.token == request.pendingToken else
                    purchase.token !in request.existingProductTokens)
            if (matching) {
                if (purchase.state == PlayPurchaseState.PENDING) {
                    attempt = request?.copy(pendingToken = purchase.token)
                    _uiState.update { it.copy(isPurchasing = false, pendingProductId = purchase.productId) }
                } else completeAttempt(purchase)
            }
        }
        if (purchases.isEmpty() && attempt === request && request?.pendingToken == null && _uiState.value.isPurchasing) {
            attempt = null
            _uiState.update { it.copy(isPurchasing = false) }
        }
        refreshLocked(callbackPurchases = purchases)
    }

    private suspend fun completeAttempt(purchase: PlayPurchase) {
        val request = attempt ?: return
        if (request.pendingToken != null && request.pendingToken != purchase.token) return
        if (billingHash(ActiveUserStore.readUserId(context)) != request.accountHash) {
            attempt = null
            return
        }
        val offer = request.offer
        val event = completionEvent(purchase, offer, request.oldSubscriptionToken != null) ?: return
        attempt = null
        offer.plan.basePlanId?.let { ProEntitlementStore.recordPlan(context, purchase.token, it) }
        val price = offer.priceAmountMicros / 1_000_000.0
        val trialStartedAt = System.currentTimeMillis().takeIf { event == CompletionEvent.TRIAL }
        if (withContext(Dispatchers.IO) { ProEntitlementStore.markCompletionOnce(context, purchase.token, trialStartedAt) }) {
            when (event) {
                CompletionEvent.PAID -> TimeBoxAnalytics.proPurchaseCompleted(request.entry, offer.plan.analyticsName, price, offer.priceCurrencyCode)
                CompletionEvent.TRIAL -> TimeBoxAnalytics.proTrialStarted(request.entry, offer.plan.analyticsName, price, offer.priceCurrencyCode)
                CompletionEvent.PLAN_CHANGED -> TimeBoxAnalytics.proPlanChanged(request.entry, price, offer.priceCurrencyCode)
            }
        }
        val switchingToLifetime = offer.plan == ProPlan.LIFETIME && request.existingProductTokens.isNotEmpty()
        _uiState.update { it.copy(isPurchasing = false, pendingProductId = null, lifetimeSwitchNotice = switchingToLifetime || it.lifetimeSwitchNotice) }
    }

    private suspend fun acknowledgePurchases(purchases: List<PlayPurchase>): Boolean = coroutineScope {
        purchases.distinctBy { it.token }.filter { it.state == PlayPurchaseState.PURCHASED && !it.acknowledged }
            .map { purchase -> async {
                if (!acknowledgements.add(purchase.token)) return@async true
                try { gateway.acknowledge(purchase.token) } finally { acknowledgements.remove(purchase.token) }
            } }.map { it.await() }.all { it }
    }

    fun hasExternalPurchase(activity: Activity): Boolean =
        _uiState.value.isPurchasing && attempt?.ownerActivity?.get() === activity

    fun dismissLifetimeSwitchNotice() { _uiState.update { it.copy(lifetimeSwitchNotice = false) } }

    companion object {
        @Volatile private var instance: ProBillingManager? = null
        fun get(context: Context): ProBillingManager = instance ?: synchronized(this) {
            instance ?: ProBillingManager(context.applicationContext).also { instance = it }
        }
    }
}

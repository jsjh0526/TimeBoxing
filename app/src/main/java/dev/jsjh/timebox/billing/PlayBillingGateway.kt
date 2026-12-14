package dev.jsjh.timebox.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal class PlayBillingGateway(context: Context, onUpdate: (Int, List<PlayPurchase>) -> Unit) {
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> onUpdate(result.responseCode, purchases.orEmpty().supported()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build())
        .build()
    private val connection = Mutex()

    private suspend fun connect(): Boolean = connection.withLock {
        if (client.isReady) return@withLock true
        for (wait in listOf(0L, 1_000L, 2_000L, 4_000L)) {
            if (wait > 0) delay(wait)
            if (client.isReady) return@withLock true
            val result = withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine { continuation ->
                    client.startConnection(object : BillingClientStateListener {
                        override fun onBillingSetupFinished(result: BillingResult) {
                            if (continuation.isActive) continuation.resume(result.responseCode)
                        }

                        override fun onBillingServiceDisconnected() = Unit
                    })
                }
            }
            if (result == BillingResponseCode.OK) return@withLock true
            if (result == BillingResponseCode.BILLING_UNAVAILABLE || result == BillingResponseCode.FEATURE_NOT_SUPPORTED) break
        }
        false
    }

    suspend fun purchases(): PurchaseLookup {
        if (!connect()) return PurchaseLookup(null, null)
        return coroutineScope {
            val subscriptions = async { queryPurchases(ProductType.SUBS) }
            val oneTime = async { queryPurchases(ProductType.INAPP) }
            PurchaseLookup(subscriptions.await(), oneTime.await())
        }
    }

    private suspend fun queryPurchases(type: String): List<PlayPurchase>? = withTimeoutOrNull(5_000L) {
        suspendCancellableCoroutine { continuation ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { result, purchases ->
                val productId = if (type == ProductType.SUBS) ProPlan.MONTHLY.productId else ProPlan.LIFETIME.productId
                if (continuation.isActive) continuation.resume(
                    if (result.responseCode == BillingResponseCode.OK) purchases.supported().filter { it.productId == productId }
                    else null
                )
            }
        }
    }

    suspend fun offers(): List<PlayOffer> {
        if (!connect()) return emptyList()
        return coroutineScope {
            val subscriptions = async { queryProduct(ProductType.SUBS, ProPlan.MONTHLY.productId) }
            val lifetime = async { queryProduct(ProductType.INAPP, ProPlan.LIFETIME.productId) }
            val product = subscriptions.await()
            val recurring = listOf(ProPlan.MONTHLY, ProPlan.ANNUAL).flatMap { plan ->
                if (product == null) return@flatMap emptyList()
                product.subscriptionOfferDetails.orEmpty().mapNotNull { details ->
                    if (details.basePlanId != plan.basePlanId ||
                        (details.offerId != null && details.offerId != BillingProductConfig.OFFER_FREE_TRIAL_7D)) return@mapNotNull null
                    val phases = details.pricingPhases.pricingPhaseList
                    val price = phases.lastOrNull()?.takeIf { it.recurrenceMode == ProductDetails.RecurrenceMode.INFINITE_RECURRING }
                        ?: return@mapNotNull null
                    val isTrial = details.offerId == BillingProductConfig.OFFER_FREE_TRIAL_7D
                    if (isTrial && phases.firstOrNull()?.let { it.priceAmountMicros == 0L && it.billingPeriod == "P7D" } != true) return@mapNotNull null
                    PlayOffer(ProPlanOffer(plan, price.formattedPrice, price.priceAmountMicros, price.priceCurrencyCode, isTrial), product, details.offerToken)
                }
            }
            val oneTime = lifetime.await()
            val oneTimeOffer = oneTime?.oneTimePurchaseOfferDetailsList.orEmpty().firstOrNull {
                it.offerId == null && it.offerToken != null && it.priceAmountMicros > 0 &&
                    it.rentalDetails == null && it.preorderDetails == null
            }
            if (oneTime != null && oneTimeOffer != null) {
                recurring + PlayOffer(ProPlanOffer(ProPlan.LIFETIME, oneTimeOffer.formattedPrice,
                    oneTimeOffer.priceAmountMicros, oneTimeOffer.priceCurrencyCode), oneTime, checkNotNull(oneTimeOffer.offerToken))
            } else recurring
        }
    }

    private suspend fun queryProduct(type: String, id: String): ProductDetails? = withTimeoutOrNull(5_000L) {
        suspendCancellableCoroutine { continuation ->
            val product = QueryProductDetailsParams.Product.newBuilder().setProductType(type).setProductId(id).build()
            client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { result, details ->
                if (continuation.isActive) continuation.resume(
                    details.productDetailsList.firstOrNull { it.productId == id }.takeIf { result.responseCode == BillingResponseCode.OK }
                )
            }
        }
    }

    fun launch(activity: Activity, offer: PlayOffer, accountHash: String, oldToken: String?): Int {
        if (!client.isReady) return BillingResponseCode.SERVICE_DISCONNECTED
        val details = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(offer.product).setOfferToken(offer.offerToken)
        val flow = BillingFlowParams.newBuilder().setObfuscatedAccountId(accountHash)
        if (oldToken != null) {
            details.setSubscriptionProductReplacementParams(
                BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(BillingProductConfig.SUBSCRIPTION_PRODUCT_ID)
                    .setReplacementMode(BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode.WITHOUT_PRORATION)
                    .build()
            )
            flow.setSubscriptionUpdateParams(BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(oldToken).build())
        }
        return client.launchBillingFlow(activity, flow.setProductDetailsParamsList(listOf(details.build())).build()).responseCode
    }

    suspend fun acknowledge(token: String): Boolean = withTimeoutOrNull(5_000L) {
        suspendCancellableCoroutine { continuation ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()) { result ->
                if (continuation.isActive) continuation.resume(result.responseCode == BillingResponseCode.OK)
            }
        }
    } == true
}

internal data class PlayOffer(val display: ProPlanOffer, val product: ProductDetails, val offerToken: String)

private fun List<Purchase>.supported(): List<PlayPurchase> = flatMap { purchase ->
    val state = when (purchase.purchaseState) {
        Purchase.PurchaseState.PURCHASED -> PlayPurchaseState.PURCHASED
        Purchase.PurchaseState.PENDING -> PlayPurchaseState.PENDING
        else -> return@flatMap emptyList()
    }
    if (purchase.purchaseToken.isBlank()) return@flatMap emptyList()
    purchase.products.distinct().filter {
        it == BillingProductConfig.SUBSCRIPTION_PRODUCT_ID || it == BillingProductConfig.LIFETIME_PRODUCT_ID
    }.map { id ->
        PlayPurchase(id, purchase.purchaseToken, state, purchase.isAcknowledged, purchase.isAutoRenewing,
            purchase.accountIdentifiers?.obfuscatedAccountId)
    }
}

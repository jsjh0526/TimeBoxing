package dev.jsjh.timebox.billing

import android.content.Context
import dev.jsjh.timebox.auth.ActiveUserStore
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object ProEntitlementStore {
    private const val NAME = "pro_entitlement_cache"
    private val trialDurationMillis = TimeUnit.DAYS.toMillis(7)

    fun isEffectivePro(context: Context): Boolean =
        ActiveUserStore.readUserId(context) != "guest" && isCachedProValid(context)

    internal fun isCachedProValid(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean =
        isCachedEntitlementValid(read(context), prefs(context).getLong("last_verified_at", 0), nowMillis)

    internal fun subscriptionExpiryMillis(context: Context): Long =
        if (read(context) is ProEntitlement.ActiveSubscription && isCachedProValid(context)) {
            prefs(context).getLong("last_verified_at", 0L) + subscriptionCacheMillis + 1L
        } else 0L

    internal fun read(context: Context): ProEntitlement = with(prefs(context)) {
        val tokenHash = getString("verified_token_hash", null).orEmpty()
        when (val type = getString("entitlement_type", "free")) {
            "lifetime" -> ProEntitlement.Lifetime("", getBoolean("subscription_warning", false))
            "monthly", "annual", "sub_unknown" -> ProEntitlement.ActiveSubscription(
                type.takeUnless { it == "sub_unknown" || tokenHash.isEmpty() },
                getBoolean("auto_renewing", false),
                "" // Only a live Play lookup supplies the token needed for replacement.
            )
            else -> ProEntitlement.Free
        }
    }

    internal fun save(context: Context, entitlement: ProEntitlement, nowMillis: Long = System.currentTimeMillis()) {
        val subscription = entitlement as? ProEntitlement.ActiveSubscription
        val lifetime = entitlement as? ProEntitlement.Lifetime
        prefs(context).edit()
            .putString("entitlement_type", if (subscription != null) subscription.basePlanId ?: "sub_unknown" else entitlement.analyticsName())
            .putString("verified_token_hash", subscription?.purchaseToken?.let(::billingHash))
            .putBoolean("auto_renewing", subscription?.isAutoRenewing == true)
            .putBoolean("subscription_warning", lifetime?.hasActiveSubscriptionWarning == true)
            .putLong("last_verified_at", if (entitlement.isPro) nowMillis else 0)
            .apply()
    }

    internal fun knownPlan(context: Context, token: String): String? = with(prefs(context)) {
        if (getString("known_token_hash", null) != billingHash(token)) return null
        getString("known_base_plan", null)
    }

    internal fun recordPlan(context: Context, token: String, basePlanId: String) {
        prefs(context).edit().putString("known_token_hash", billingHash(token))
            .putString("known_base_plan", basePlanId).apply()
    }

    internal fun trialEndsAt(
        context: Context, entitlement: ProEntitlement, nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val subscription = entitlement as? ProEntitlement.ActiveSubscription ?: return null
        val prefs = prefs(context)
        // Offline entitlement snapshots omit the raw token but retain its verified hash.
        val hash = subscription.purchaseToken.takeIf { it.isNotBlank() }?.let(::billingHash)
            ?: prefs.getString("verified_token_hash", null)?.takeIf { it.isNotBlank() }
            ?: return null
        val startedAt = prefs.getLong("trial_started_at_$hash", 0L)
        if (startedAt <= 0L || startedAt > nowMillis || nowMillis - startedAt >= trialDurationMillis) return null
        return startedAt + trialDurationMillis
    }

    internal fun analyticsStatus(context: Context, entitlement: ProEntitlement, nowMillis: Long = System.currentTimeMillis()): String =
        if (trialEndsAt(context, entitlement, nowMillis) != null) "trial" else entitlement.analyticsName()

    @Synchronized
    internal fun markCompletionOnce(context: Context, token: String, trialStartedAt: Long? = null): Boolean {
        val prefs = prefs(context)
        val hash = billingHash(token)
        val prior = prefs.getStringSet("logged_purchase_tokens", emptySet()).orEmpty()
        if (hash in prior) return false
        val edit = prefs.edit().putStringSet("logged_purchase_tokens", prior + hash)
        if (trialStartedAt != null) edit.putLong("trial_started_at_$hash", trialStartedAt)
        return edit.commit()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
}

internal fun billingHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

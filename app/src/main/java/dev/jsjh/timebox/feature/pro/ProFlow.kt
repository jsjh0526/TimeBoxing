package dev.jsjh.timebox.feature.pro

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import dev.jsjh.timebox.R
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.auth.AuthRepository
import dev.jsjh.timebox.auth.AuthState
import dev.jsjh.timebox.billing.BillingProductConfig
import dev.jsjh.timebox.billing.BillingUiState
import dev.jsjh.timebox.billing.ProBillingManager
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.feature.settings.PRIVACY_URL
import dev.jsjh.timebox.feature.settings.TERMS_URL
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal const val PRO_SETTINGS_ENTRY = "settings_card"
internal const val PRO_ANNOUNCEMENT_ENTRY = "announcement"
private const val WIDGET_ENTRY = "widget_locked"

@Stable
internal class ProFlow {
    var paywallEntry by mutableStateOf<String?>(null)
        private set
    var pendingLoginEntry by mutableStateOf<String?>(null)
        private set
    var loginPromptEntry by mutableStateOf<String?>(null)
        private set
    var widgetLocked by mutableStateOf(false)
        private set

    val blocking: Boolean get() = paywallEntry != null || loginPromptEntry != null || pendingLoginEntry != null || widgetLocked

    fun openPro(entry: String, loggedIn: Boolean) {
        widgetLocked = false
        if (loggedIn) paywallEntry = entry else loginPromptEntry = entry
    }

    fun openLockedWidget() { if (paywallEntry == null && loginPromptEntry == null) widgetLocked = true }
    fun closeLockedWidget() { widgetLocked = false }
    fun closePaywall() { paywallEntry = null }
    fun closeLoginPrompt() { loginPromptEntry = null }
    fun beginLogin(): String? {
        val entry = loginPromptEntry ?: return null
        pendingLoginEntry = entry
        loginPromptEntry = null
        return entry
    }
    fun cancelLogin() { pendingLoginEntry = null }
    fun finishLoginIfReady(ready: Boolean) {
        if (!ready) return
        val entry = pendingLoginEntry ?: return
        pendingLoginEntry = null
        paywallEntry = entry
    }

    companion object {
        val saver = Saver<ProFlow, ArrayList<String>>(
            save = { arrayListOf(it.paywallEntry.orEmpty(), it.pendingLoginEntry.orEmpty(), it.loginPromptEntry.orEmpty(), it.widgetLocked.toString()) },
            restore = { fields -> ProFlow().apply {
                paywallEntry = fields[0].ifEmpty { null }
                pendingLoginEntry = fields[1].ifEmpty { null }
                loginPromptEntry = fields[2].ifEmpty { null }
                widgetLocked = fields[3] == "true"
            } }
        )
    }
}

@Composable
internal fun rememberProFlow(): ProFlow = rememberSaveable(saver = ProFlow.saver) { ProFlow() }

@Composable
internal fun ProFlow.Overlays(
    billing: ProBillingManager,
    billingState: BillingUiState,
    loggedInUserId: String?,
    effectivePro: Boolean,
    checkingPro: Boolean
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val manage = { runCatching { uriHandler.openUri(BillingProductConfig.PLAY_SUBSCRIPTION_MANAGE_URL) }; Unit }
    val entry = paywallEntry
    suspend fun reload() = coroutineScope {
        launch { billing.refreshEntitlements(force = true) }
        launch { billing.loadProducts() }
    }
    LaunchedEffect(entry) {
        if (entry != null) {
            TimeBoxAnalytics.paywallViewed(entry)
            reload()
        }
    }
    LaunchedEffect(effectivePro) { if (effectivePro) closeLockedWidget() }
    when {
        loginPromptEntry != null -> AlertDialog(
            onDismissRequest = ::closeLoginPrompt,
            title = { Text(stringResource(R.string.pro_title)) },
            text = { Text(stringResource(R.string.pro_login_required)) },
            confirmButton = { TextButton(onClick = {
                val origin = beginLogin()
                if (origin != null) scope.launch {
                    try { AuthRepository.signInWithGoogle(activity ?: context, origin) } finally {
                        if (AuthRepository.authState.value !is AuthState.LoggedIn) cancelLogin()
                    }
                }
            }) { Text(stringResource(R.string.settings_sign_in_google)) } },
            dismissButton = { TextButton(onClick = ::closeLoginPrompt) { Text(stringResource(R.string.pro_close)) } }
        )
        entry != null && loggedInUserId != null -> ProPaywallSheet(
            state = billingState,
            onDismiss = ::closePaywall,
            onSelect = { TimeBoxAnalytics.paywallPlanSelected(entry, it.analyticsName) },
            onPurchase = { plan -> activity?.let { billing.launchPurchase(it, plan, entry, loggedInUserId) } },
            onRestore = { scope.launch { billing.refreshEntitlements(force = true, restoring = true) } },
            onRetry = { scope.launch { reload() } },
            onManage = manage,
            onTerms = { runCatching { uriHandler.openUri(TERMS_URL) } },
            onPrivacy = { runCatching { uriHandler.openUri(PRIVACY_URL) } }
        )
        widgetLocked && !effectivePro && !checkingPro -> WidgetLockedSheet(
            onPro = { ready ->
                TimeBoxAnalytics.widgetLockedAction("pro", ready)
                openPro(WIDGET_ENTRY, loggedInUserId != null)
            },
            onDismiss = ::closeLockedWidget
        )
    }
    if (billingState.lifetimeSwitchNotice && billingState.entitlement is ProEntitlement.Lifetime && effectivePro) {
        CancelOldSubscriptionDialog(onDismiss = {
            closePaywall()
            billing.dismissLifetimeSwitchNotice()
        }, onManage = {
            closePaywall()
            billing.dismissLifetimeSwitchNotice()
            manage()
        })
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

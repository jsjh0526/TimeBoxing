package dev.jsjh.timebox.feature.pro

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import dev.jsjh.timebox.R
import dev.jsjh.timebox.billing.BillingNotice
import dev.jsjh.timebox.billing.BillingUiState
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.billing.ProPlan
import dev.jsjh.timebox.billing.ProPlanOffer
import dev.jsjh.timebox.billing.canBuy

private val SurfaceColor = Color(0xFF1E1E1E)
private val Muted = Color(0xFFB0B5C0)
private val Shape = RoundedCornerShape(8.dp)

@Composable
internal fun ProPaywallSheet(
    state: BillingUiState,
    onDismiss: () -> Unit,
    onSelect: (ProPlan) -> Unit,
    onPurchase: (ProPlan) -> Unit,
    onRestore: () -> Unit,
    onRetry: () -> Unit,
    onManage: () -> Unit,
    onTerms: () -> Unit,
    onPrivacy: () -> Unit
) {
    val subscription = state.entitlement as? ProEntitlement.ActiveSubscription
    val available = state.offers.filter { state.entitlement.canBuy(it.plan) }
    var selection by rememberSaveable { mutableStateOf(ProPlan.ANNUAL.name) }
    val selected = available.firstOrNull { it.plan.name == selection }
        ?: available.firstOrNull { it.plan == ProPlan.ANNUAL }
        ?: available.firstOrNull()
    val changeToAnnual = subscription?.basePlanId == ProPlan.MONTHLY.basePlanId && selected?.plan == ProPlan.ANNUAL
    val busy = state.isCheckingPurchases || state.isPurchasing || state.isLoadingProducts
    BackHandler(onBack = onDismiss)
    Surface(Modifier.fillMaxSize(), color = Color(0xFF121212), contentColor = Color.White) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pro_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.pro_close)) }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp).testTag("pro_paywall"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.pro_headline), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.pro_subtitle), color = Muted)
                    listOf(R.string.pro_benefit_ads, R.string.pro_benefit_widgets, R.string.pro_benefit_support).forEach {
                        Text("\u2713  ${stringResource(it)}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProPlan.entries.forEach { plan ->
                            val offer = state.offers.firstOrNull { it.plan == plan }
                            val allowed = available.any { it.plan == plan }
                            val isSelected = selected?.plan == plan
                            val title = when (plan) {
                                ProPlan.MONTHLY -> stringResource(R.string.pro_monthly)
                                ProPlan.ANNUAL -> offer?.discountPercent?.let { stringResource(R.string.pro_annual_discount, it) }
                                    ?: stringResource(R.string.pro_annual)
                                ProPlan.LIFETIME -> stringResource(R.string.pro_lifetime)
                            }
                            val detail = when {
                                plan.basePlanId != null && plan.basePlanId == subscription?.basePlanId -> stringResource(R.string.pro_current_plan)
                                isSelected && changeToAnnual -> stringResource(R.string.pro_annual_next_charge)
                                offer?.hasFreeTrial == true && allowed -> stringResource(R.string.pro_trial_hint)
                                plan == ProPlan.LIFETIME && offer != null -> stringResource(R.string.pro_lifetime_hint)
                                offer == null && !state.isLoadingProducts -> stringResource(R.string.pro_plan_unavailable)
                                else -> null
                            }
                            Card(
                                Modifier.fillMaxWidth().testTag("pro_plan_${plan.analyticsName}").selectable(isSelected, enabled = allowed && !busy, role = Role.RadioButton) {
                                    selection = plan.name
                                    onSelect(plan)
                                }, shape = Shape,
                                colors = CardDefaults.cardColors(containerColor = SurfaceColor, contentColor = Color.White),
                                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF373737))
                            ) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(isSelected, onClick = null, enabled = allowed)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(title, fontWeight = FontWeight.SemiBold)
                                        offer?.let { Text(offerPrice(it)) }
                                        detail?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                                    }
                                }
                            }
                        }
                    }
                    if (state.pendingProductId != null) Text(stringResource(R.string.pro_pending), color = Muted)
                    state.notice?.let { Text(stringResource(it.textResource()), color = Muted) }
                    if ((!state.purchasesVerified || state.offers.size < ProPlan.entries.size) && !busy) {
                        if (!state.purchasesVerified && state.notice == null) Text(stringResource(R.string.pro_billing_unavailable), color = Muted)
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.pro_retry)) }
                    }
                    if (subscription != null) {
                        TextButton(onClick = onManage) { Text(stringResource(R.string.pro_manage)) }
                    }
                    val fallbackPrice = stringResource(R.string.pro_plan_unavailable)
                    val monthly = state.offers.firstOrNull { it.plan == ProPlan.MONTHLY }?.let { bidiPrice(it.formattedPrice) } ?: fallbackPrice
                    val annual = state.offers.firstOrNull { it.plan == ProPlan.ANNUAL }?.let { bidiPrice(it.formattedPrice) } ?: fallbackPrice
                    if (selected != null) {
                        val terms = when {
                            changeToAnnual -> stringResource(R.string.pro_switch_terms, annual)
                            selected.plan == ProPlan.LIFETIME -> stringResource(R.string.pro_lifetime_terms)
                            selected.hasFreeTrial -> stringResource(R.string.pro_trial_terms, offerPrice(selected))
                            else -> stringResource(R.string.pro_paid_terms, offerPrice(selected))
                        }
                        Text(terms, color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("pro_purchase_terms"))
                    }
                    Button(
                        onClick = { selected?.let { onPurchase(it.plan) } },
                        enabled = selected != null && state.purchasesVerified && state.pendingProductId == null && !busy,
                        shape = Shape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pro_purchase")
                    ) {
                        Text(stringResource(when {
                            changeToAnnual -> R.string.pro_change_to_annual
                            selected?.hasFreeTrial == true -> R.string.pro_start_trial
                            else -> R.string.pro_start
                        }), textAlign = TextAlign.Center)
                    }
                    if (state.offers.any { it.plan != ProPlan.LIFETIME } && (subscription == null || changeToAnnual)) {
                        Text(stringResource(R.string.pro_renewal_details, monthly, annual), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onRestore, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("pro_restore")) {
                        Text(stringResource(R.string.pro_restore))
                    }
                    TextButton(onClick = onTerms, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_terms)) }
                    TextButton(onClick = onPrivacy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_privacy)) }
                }
            }
    }
}

@Composable
private fun bidiPrice(price: String): String = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl).unicodeWrap(price)

@Composable
private fun offerPrice(offer: ProPlanOffer): String = when (offer.plan) {
    ProPlan.MONTHLY -> stringResource(R.string.pro_monthly_price, bidiPrice(offer.formattedPrice))
    ProPlan.ANNUAL -> stringResource(R.string.pro_annual_price, bidiPrice(offer.formattedPrice))
    ProPlan.LIFETIME -> bidiPrice(offer.formattedPrice)
}

@Composable
internal fun CancelOldSubscriptionDialog(onDismiss: () -> Unit, onManage: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.pro_lifetime_active)) },
        text = { Text(stringResource(R.string.pro_cancel_old_subscription)) },
        confirmButton = { TextButton(onClick = onManage) { Text(stringResource(R.string.pro_manage)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.pro_close)) } })
}

internal fun BillingNotice.textResource() = when (this) {
    BillingNotice.UNAVAILABLE -> R.string.pro_billing_unavailable
    BillingNotice.CANCELLED -> R.string.pro_billing_cancelled
    BillingNotice.FAILED -> R.string.pro_billing_failed
    BillingNotice.WINDOW_NOT_READY -> R.string.pro_window_not_ready
    BillingNotice.RESTORED -> R.string.pro_billing_restored
    BillingNotice.NOTHING_TO_RESTORE -> R.string.pro_billing_nothing
}

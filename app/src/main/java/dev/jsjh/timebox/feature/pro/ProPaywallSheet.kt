package dev.jsjh.timebox.feature.pro

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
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
import java.text.NumberFormat
import java.util.Currency

private val SelectedTint = ProColors.Accent.copy(alpha = 0.12f).compositeOver(ProColors.Card)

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
    val fallbackPrice = stringResource(R.string.pro_plan_unavailable)
    val monthly = state.offers.firstOrNull { it.plan == ProPlan.MONTHLY }?.let { bidiPrice(it.formattedPrice) } ?: fallbackPrice
    val annual = state.offers.firstOrNull { it.plan == ProPlan.ANNUAL }?.let { bidiPrice(it.formattedPrice) } ?: fallbackPrice
    val monthlyOffer = state.offers.firstOrNull { it.plan == ProPlan.MONTHLY }
    BackHandler(onBack = onDismiss)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
    Surface(Modifier.fillMaxWidth().widthIn(max = 480.dp), shape = ProPopupShape, color = ProColors.Background, contentColor = Color.White, border = BorderStroke(0.7.dp, ProColors.Accent.copy(alpha = 0.3f))) {
        Column(Modifier.background(ProColors.PopupGlow)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.pro_close), tint = ProColors.TextSecondary) }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp).testTag("pro_paywall"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProHero()
                ProBenefits()
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = ProColors.Accent, trackColor = ProColors.Border)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProPlan.entries.forEach { plan ->
                        val offer = state.offers.firstOrNull { it.plan == plan }
                        val allowed = available.any { it.plan == plan }
                        val isSelected = selected?.plan == plan
                        val title = when (plan) {
                            ProPlan.MONTHLY -> stringResource(R.string.pro_monthly)
                            ProPlan.ANNUAL -> stringResource(R.string.pro_annual)
                            ProPlan.LIFETIME -> stringResource(R.string.pro_lifetime)
                        }
                        val discount = if (plan == ProPlan.ANNUAL) offer?.discountPercent else null
                        val originalYearly = if (discount != null && monthlyOffer != null) {
                            formatMicros(monthlyOffer.priceAmountMicros * 12, monthlyOffer.priceCurrencyCode)
                        } else null
                        val trialChip = if (offer?.hasFreeTrial == true && allowed) stringResource(R.string.pro_trial_hint) else null
                        val detail = when {
                            plan.basePlanId != null && plan.basePlanId == subscription?.basePlanId -> stringResource(R.string.pro_current_plan)
                            isSelected && changeToAnnual -> stringResource(R.string.pro_annual_next_charge)
                            plan == ProPlan.LIFETIME && offer != null -> stringResource(R.string.pro_lifetime_hint)
                            offer == null && !state.isLoadingProducts -> stringResource(R.string.pro_plan_unavailable)
                            else -> null
                        }
                        PlanCard(
                            title = title,
                            price = offer?.let { offerPrice(it, originalYearly) },
                            detail = detail,
                            discount = discount?.let { stringResource(R.string.pro_annual_discount, it) },
                            trialChip = trialChip,
                            selected = isSelected,
                            allowed = allowed,
                            modifier = Modifier.testTag("pro_plan_${plan.analyticsName}")
                                .selectable(isSelected, enabled = allowed && !busy, role = Role.RadioButton) {
                                    selection = plan.name
                                    onSelect(plan)
                                }
                        )
                    }
                }
                if (state.pendingProductId != null) Text(stringResource(R.string.pro_pending), color = ProColors.TextSecondary)
                state.notice?.let { Text(stringResource(it.textResource()), color = ProColors.TextSecondary) }
                if ((!state.purchasesVerified || state.offers.size < ProPlan.entries.size) && !busy) {
                    if (!state.purchasesVerified && state.notice == null) Text(stringResource(R.string.pro_billing_unavailable), color = ProColors.TextSecondary)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.pro_retry), color = ProColors.Accent) }
                }
                if (subscription != null) {
                    TextButton(onClick = onManage) { Text(stringResource(R.string.pro_manage), color = ProColors.Accent) }
                }
                Spacer(Modifier.height(4.dp))
                if (state.offers.any { it.plan != ProPlan.LIFETIME } && (subscription == null || changeToAnnual)) {
                    Text(stringResource(R.string.pro_renewal_details, monthly, annual), color = ProColors.TextTertiary, style = MaterialTheme.typography.bodySmall)
                }
                if (state.offers.any { it.plan == ProPlan.LIFETIME } && selected?.plan != ProPlan.LIFETIME) {
                    Text(stringResource(R.string.pro_lifetime_terms), color = ProColors.TextTertiary, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    LegalLink(stringResource(R.string.settings_terms), onTerms)
                    Text("·", color = ProColors.TextTertiary, style = MaterialTheme.typography.bodySmall)
                    LegalLink(stringResource(R.string.settings_privacy), onPrivacy)
                }
            }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(ProColors.Border))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selected != null) {
                    val terms = when {
                        changeToAnnual -> stringResource(R.string.pro_switch_terms, annual)
                        selected.plan == ProPlan.LIFETIME -> stringResource(R.string.pro_lifetime_terms)
                        selected.hasFreeTrial -> stringResource(R.string.pro_trial_terms, offerPrice(selected))
                        else -> stringResource(R.string.pro_paid_terms, offerPrice(selected))
                    }
                    Text(terms, color = ProColors.TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pro_purchase_terms"))
                }
                ProPrimaryButton(
                    label = stringResource(when {
                        changeToAnnual -> R.string.pro_change_to_annual
                        selected?.hasFreeTrial == true -> R.string.pro_start_trial
                        else -> R.string.pro_start
                    }),
                    onClick = { selected?.let { onPurchase(it.plan) } },
                    enabled = selected != null && state.purchasesVerified && state.pendingProductId == null && !busy,
                    modifier = Modifier.testTag("pro_purchase")
                )
                TextButton(onClick = onRestore, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("pro_restore")) {
                    Text(stringResource(R.string.pro_restore), color = if (busy) ProColors.TextTertiary else ProColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    }
}

@Composable
private fun ProHero() {
    Column(
        Modifier.fillMaxWidth().clip(ProCardShape).background(ProColors.HeroGradient).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.pro_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
        Text(stringResource(R.string.pro_subtitle), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f))
    }
}

@Composable
private fun ProBenefits() {
    Column(
        Modifier.fillMaxWidth().clip(ProCardShape).background(ProColors.Card).border(ProCardBorder, ProCardShape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BenefitRow(Icons.Rounded.Block, stringResource(R.string.pro_benefit_ads))
        BenefitRow(Icons.Rounded.Widgets, stringResource(R.string.pro_benefit_widgets))
        BenefitRow(Icons.Rounded.AutoAwesome, stringResource(R.string.pro_benefit_updates))
        BenefitRow(Icons.Rounded.Favorite, stringResource(R.string.pro_benefit_support))
    }
}

@Composable
private fun BenefitRow(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(ProColors.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = ProColors.Accent, modifier = Modifier.size(18.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlanCard(
    title: String,
    price: AnnotatedString?,
    detail: String?,
    discount: String?,
    trialChip: String?,
    selected: Boolean,
    allowed: Boolean,
    modifier: Modifier
) {
    Card(
        modifier.fillMaxWidth(),
        shape = ProCardShape,
        colors = CardDefaults.cardColors(containerColor = if (selected) SelectedTint else ProColors.Card, contentColor = Color.White),
        border = if (selected) BorderStroke(1.5.dp, ProColors.Accent) else ProCardBorder
    ) {
        Row(
            Modifier.fillMaxWidth().alpha(if (allowed) 1f else 0.45f).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                trialChip?.let { ProPill(it, container = ProColors.Green.copy(alpha = 0.16f), content = ProColors.Green) }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                price?.let { Text(it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium) }
                detail?.let { Text(it, color = ProColors.TextSecondary, style = MaterialTheme.typography.bodySmall) }
            }
            discount?.let { ProPill(it, container = ProColors.Accent, content = Color.White) }
        }
    }
}

@Composable
private fun LegalLink(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = ProColors.TextTertiary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.clip(ProButtonShape).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp)
    )
}

@Composable
private fun bidiPrice(price: String): String = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl).unicodeWrap(price)

@Composable
private fun offerPrice(offer: ProPlanOffer): String = when (offer.plan) {
    ProPlan.MONTHLY -> stringResource(R.string.pro_monthly_price, bidiPrice(offer.formattedPrice))
    ProPlan.ANNUAL -> stringResource(R.string.pro_annual_price, bidiPrice(offer.formattedPrice))
    ProPlan.LIFETIME -> bidiPrice(offer.formattedPrice)
}

/** 연간 카드: 월간 × 12 금액을 취소선으로 먼저 보여주고 실제 연간 금액을 이어 붙인다. */
@Composable
private fun offerPrice(offer: ProPlanOffer, originalYearly: String?): AnnotatedString {
    val price = offerPrice(offer)
    val original = originalYearly?.let { bidiPrice(it) }
    return buildAnnotatedString {
        if (original != null) {
            withStyle(SpanStyle(color = ProColors.TextTertiary, textDecoration = TextDecoration.LineThrough, fontWeight = FontWeight.Normal)) { append(original) }
            append("  ")
        }
        append(price)
    }
}

/** Play 가격과 같은 통화로 금액(micros)을 현재 언어 형식에 맞춰 표시한다. 실패하면 null. */
@Composable
private fun formatMicros(micros: Long, currencyCode: String): String? {
    val locale = LocalConfiguration.current.locales[0]
    return runCatching {
        val currency = Currency.getInstance(currencyCode)
        NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            if (currency.defaultFractionDigits >= 0) {
                minimumFractionDigits = currency.defaultFractionDigits
                maximumFractionDigits = currency.defaultFractionDigits
            }
        }.format(micros / 1_000_000.0)
    }.getOrNull()
}

@Composable
internal fun CancelOldSubscriptionDialog(onDismiss: () -> Unit, onManage: () -> Unit) {
    ProDialog(
        title = stringResource(R.string.pro_lifetime_active),
        text = stringResource(R.string.pro_cancel_old_subscription),
        confirmLabel = stringResource(R.string.pro_manage),
        onConfirm = onManage,
        dismissLabel = stringResource(R.string.pro_close),
        onDismiss = onDismiss
    )
}

internal fun BillingNotice.textResource() = when (this) {
    BillingNotice.UNAVAILABLE -> R.string.pro_billing_unavailable
    BillingNotice.CANCELLED -> R.string.pro_billing_cancelled
    BillingNotice.FAILED -> R.string.pro_billing_failed
    BillingNotice.WINDOW_NOT_READY -> R.string.pro_window_not_ready
    BillingNotice.RESTORED -> R.string.pro_billing_restored
    BillingNotice.NOTHING_TO_RESTORE -> R.string.pro_billing_nothing
}

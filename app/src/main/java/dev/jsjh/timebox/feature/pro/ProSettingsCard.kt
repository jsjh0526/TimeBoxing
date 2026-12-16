package dev.jsjh.timebox.feature.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.jsjh.timebox.R
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.billing.ProPlan

private val SoftBanner = Brush.linearGradient(listOf(ProColors.Accent.copy(alpha = 0.28f), ProColors.AccentDark.copy(alpha = 0.12f)))

@Composable
internal fun ProSettingsCard(entitlement: ProEntitlement, onOpen: () -> Unit, onManage: () -> Unit) {
    val active = entitlement is ProEntitlement.ActiveSubscription || entitlement is ProEntitlement.Lifetime
    Column(
        Modifier.fillMaxWidth().clip(ProCardShape)
            .then(if (active) Modifier.background(ProColors.Card) else Modifier.background(SoftBanner))
            .border(ProCardBorder, ProCardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val title = when (entitlement) {
            is ProEntitlement.ActiveSubscription -> when (entitlement.basePlanId) {
                ProPlan.MONTHLY.basePlanId -> R.string.pro_monthly_active
                ProPlan.ANNUAL.basePlanId -> R.string.pro_annual_active
                else -> R.string.pro_subscription_active
            }
            is ProEntitlement.Lifetime -> R.string.pro_lifetime_active
            else -> R.string.pro_title
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (active) ProPill("PRO", container = ProColors.Green.copy(alpha = 0.16f), content = ProColors.Green)
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        when (entitlement) {
            is ProEntitlement.ActiveSubscription -> {
                Text(stringResource(if (entitlement.isAutoRenewing) R.string.pro_auto_renew_on else R.string.pro_auto_renew_off), color = ProColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                ProSecondaryButton(stringResource(R.string.pro_manage), onManage)
                ProPrimaryButton(stringResource(if (entitlement.basePlanId == ProPlan.MONTHLY.basePlanId) R.string.pro_change_plan else R.string.pro_switch_lifetime), onOpen)
            }
            is ProEntitlement.Lifetime -> if (entitlement.hasActiveSubscriptionWarning) {
                Text(stringResource(R.string.pro_cancel_old_subscription), color = ProColors.Coral, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                ProSecondaryButton(stringResource(R.string.pro_manage), onManage)
            }
            else -> {
                Text(stringResource(if (entitlement is ProEntitlement.Pending) R.string.pro_pending else R.string.pro_subtitle), color = ProColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                ProPrimaryButton(stringResource(R.string.pro_explore), onOpen)
            }
        }
    }
}

package dev.jsjh.timebox.feature.pro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jsjh.timebox.R
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.billing.ProPlan

@Composable
internal fun ProSettingsCard(entitlement: ProEntitlement, onOpen: () -> Unit, onManage: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E), contentColor = Color.White)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = when (entitlement) {
                is ProEntitlement.ActiveSubscription -> when (entitlement.basePlanId) {
                    ProPlan.MONTHLY.basePlanId -> R.string.pro_monthly_active
                    ProPlan.ANNUAL.basePlanId -> R.string.pro_annual_active
                    else -> R.string.pro_subscription_active
                }
                is ProEntitlement.Lifetime -> R.string.pro_lifetime_active
                else -> R.string.pro_title
            }
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            when (entitlement) {
                is ProEntitlement.ActiveSubscription -> {
                    Text(stringResource(if (entitlement.isAutoRenewing) R.string.pro_auto_renew_on else R.string.pro_auto_renew_off))
                    ProSettingsAction(R.string.pro_manage, onManage)
                    ProSettingsAction(if (entitlement.basePlanId == ProPlan.MONTHLY.basePlanId) R.string.pro_change_plan else R.string.pro_switch_lifetime, onOpen)
                }
                is ProEntitlement.Lifetime -> if (entitlement.hasActiveSubscriptionWarning) {
                    Text(stringResource(R.string.pro_cancel_old_subscription), color = Color(0xFFFFAE96))
                    ProSettingsAction(R.string.pro_manage, onManage)
                }
                else -> {
                    Text(stringResource(if (entitlement is ProEntitlement.Pending) R.string.pro_pending else R.string.pro_subtitle), color = Color(0xFFB0B5C0))
                    ProSettingsAction(R.string.pro_explore, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ProSettingsAction(label: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

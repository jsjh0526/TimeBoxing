package dev.jsjh.timebox.feature.pro

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.jsjh.timebox.R
import dev.jsjh.timebox.billing.BillingUiState
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.billing.ProPlan
import dev.jsjh.timebox.billing.ProPlanOffer
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h640dp")
class ProPaywallSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val offers = listOf(
        ProPlanOffer(ProPlan.MONTHLY, "2.90 USD", 2_900_000L, "USD"),
        ProPlanOffer(ProPlan.ANNUAL, "19.90 USD", 19_900_000L, "USD", discountPercent = 43),
        ProPlanOffer(ProPlan.LIFETIME, "39.90 USD", 39_900_000L, "USD")
    )

    @Test fun knownMonthlySeparatesTheSwitchButtonFromNextBillingCopyInAllFourLocales() {
        val language = mutableStateOf("en")
        var purchased: ProPlan? = null
        val state = BillingUiState(ProEntitlement.ActiveSubscription("monthly", true, "known"), offers = offers, purchasesVerified = true)
        compose.setContent {
            val context = LocalContext.current
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language.value))
                fontScale = 1.4f
            })
            CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides localized.resources.configuration) {
                ProPaywallSheet(state, {}, {}, { purchased = it }, {}, {}, {}, {}, {})
            }
        }
        listOf("en", "ko", "de", "es").forEach { tag ->
            compose.runOnIdle { language.value = tag }
            val localized = compose.activity.createConfigurationContext(Configuration(compose.activity.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            })
            compose.onNodeWithText(localized.getString(R.string.pro_annual_next_charge), useUnmergedTree = true).assertExists()
            compose.onNodeWithTag("pro_purchase").assertIsDisplayed().assertIsEnabled()
                .assertTextEquals(localized.getString(R.string.pro_change_to_annual))
        }
        compose.onNodeWithTag("pro_purchase").performClick()
        assertEquals(ProPlan.ANNUAL, purchased)
    }

    @Test fun annualCardShowsTwelveMonthsStruckThroughAndDiscount() {
        compose.setContent { ProPaywallSheet(BillingUiState(ProEntitlement.Free, offers = offers, purchasesVerified = true), {}, {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("$34.80", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.pro_annual_discount, 43), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("pro_purchase").assertIsDisplayed()
    }

    @Test fun restoredUnknownCanOnlySelectLifetimeAndPendingDisablesCheckout() {
        val state = mutableStateOf(BillingUiState(ProEntitlement.ActiveSubscription(null, true, "restored"), offers = offers, purchasesVerified = true))
        compose.setContent { ProPaywallSheet(state.value, {}, {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithTag("pro_plan_monthly").assertIsNotEnabled()
        compose.onNodeWithTag("pro_plan_annual").assertIsNotEnabled()
        compose.onNodeWithTag("pro_plan_lifetime").assertIsSelected()
        compose.runOnIdle { state.value = state.value.copy(pendingProductId = ProPlan.LIFETIME.productId) }
        compose.onNodeWithTag("pro_purchase").assertIsDisplayed().assertIsNotEnabled()
    }
}

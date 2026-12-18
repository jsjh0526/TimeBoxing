package dev.jsjh.timebox.ads

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.OnPaidEventListener
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.feature.root.AppTab

private data class VisibleBanner(val slot: BannerAdSlot, val viewport: BannerViewport, val view: AdView)

@Composable
internal fun AdaptiveBannerAdHost(
    ownerKey: String,
    currentTab: AppTab,
    adsBlocked: Boolean,
    tutorialActive: Boolean,
    navBackground: Color,
    navDivider: Color,
    onBannerHeightChanged: (Dp) -> Unit,
    tabBar: @Composable (hasBanner: Boolean) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val foreground = lifecycleState == Lifecycle.State.RESUMED
    val canRequestAds = AdsConsentManager.canRequestAds
    val slot = eligibleBannerSlot(currentTab, adsBlocked, canRequestAds, tutorialActive)
    val pool = remember(ownerKey, context, lifecycle) {
        BannerAdPool(AdView::pause, AdView::resume) { view: AdView ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }
    var visible by remember(pool) { mutableStateOf<VisibleBanner?>(null) }

    DisposableEffect(pool, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> pool.pauseActive()
                Lifecycle.Event.ON_DESTROY -> pool.clear()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            pool.clear()
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().background(navBackground)) {
        val usableWidth = with(density) {
            constraints.maxWidth - horizontalInsets.getLeft(this, layoutDirection) -
                horizontalInsets.getRight(this, layoutDirection)
        }.coerceAtLeast(0)
        val viewport = BannerViewport(
            widthDp = with(density) { usableWidth.toDp().value.toInt() },
            orientation = configuration.orientation,
            heightDp = configuration.screenHeightDp,
            density = density.density
        )
        val adSize = remember(context, slot != null, viewport) {
            if (slot == null || !viewport.fitsBanner) null
            else adaptiveSize(context, viewport.widthDp).takeUnless { it == AdSize.INVALID }
        }
        val target = slot.takeIf { adSize != null }
        val renderedView = visible?.takeIf { it.slot == target && it.viewport == viewport }?.view
        SideEffect {
            val view = pool.update(
                viewport, target, adsAllowed = !adsBlocked && canRequestAds,
                foreground = foreground && lifecycle.currentState == Lifecycle.State.RESUMED
            ) { createBanner(context, it, checkNotNull(adSize)) }
            visible = if (target != null && view != null) VisibleBanner(target, viewport, view) else null
            // Request only once the current view has been put in its AndroidView container.
            if (target != null && view != null && view === renderedView && view.parent != null) {
                pool.loadIfNeeded(target, view) { it.loadAd(AdRequest.Builder().build()) }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(horizontalInsets).onSizeChanged {
                onBannerHeightChanged(with(density) { it.height.toDp() })
            }) {
                if (target != null && adSize != null) {
                val reservedHeight = with(density) { adSize.getHeightInPixels(context).toDp() }.coerceAtLeast(50.dp)
                    if (target.topBufferDp > 0) {
                        Spacer(Modifier.fillMaxWidth().height(target.topBufferDp.dp).background(Color(0xFF121212)))
                    }
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(navDivider))
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(reservedHeight)) {
                        if (renderedView != null) {
                            key(target, viewport, renderedView) {
                                AndroidView(
                                    factory = { viewContext ->
                                        FrameLayout(viewContext).apply {
                                            (renderedView.parent as? ViewGroup)?.removeView(renderedView)
                                            addView(renderedView, FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                                Gravity.CENTER
                                            ))
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    onRelease = { it.removeAllViews() },
                                    update = {}
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(target.bottomGapDp.dp))
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(navDivider))
                }
            }
            tabBar(adSize != null)
        }
    }
}

@Suppress("DEPRECATION") // Track C uses the standard anchored height, not the large format.
private fun adaptiveSize(context: Context, widthDp: Int): AdSize =
    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)

private fun createBanner(context: Context, slot: BannerAdSlot, adSize: AdSize) = AdView(context).apply {
    setAdSize(adSize)
    adUnitId = slot.adUnitId
    val placement = slot.placement
    adListener = object : AdListener() {
        override fun onAdLoaded() = TimeBoxAnalytics.adLoadResult(placement, loaded = true)
        override fun onAdFailedToLoad(error: LoadAdError) =
            TimeBoxAnalytics.adLoadResult(placement, loaded = false, errorCode = error.code)
        override fun onAdImpression() = TimeBoxAnalytics.adImpressionRecorded(placement, adFormat = "banner")
        override fun onAdClicked() = TimeBoxAnalytics.adClicked(placement, adFormat = "banner")
    }
    onPaidEventListener = OnPaidEventListener {
        TimeBoxAnalytics.adRevenuePaid(placement, "banner", it.valueMicros, it.currencyCode, it.precisionType)
    }
}

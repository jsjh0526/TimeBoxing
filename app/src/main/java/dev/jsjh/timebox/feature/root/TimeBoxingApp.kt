package dev.jsjh.timebox.feature.root

import android.widget.Toast
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.OnPaidEventListener
import dev.jsjh.timebox.BuildConfig
import dev.jsjh.timebox.R
import dev.jsjh.timebox.ads.AdsConsentManager
import dev.jsjh.timebox.ads.OpeningNativeAdGate
import dev.jsjh.timebox.ads.OpeningNativeAdPreloader
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.auth.AuthRepository
import dev.jsjh.timebox.auth.AuthState
import dev.jsjh.timebox.auth.LoginScreen
import dev.jsjh.timebox.billing.BillingProductConfig
import dev.jsjh.timebox.billing.ProBillingManager
import dev.jsjh.timebox.billing.ProEntitlement
import dev.jsjh.timebox.billing.ProEntitlementStore
import dev.jsjh.timebox.data.local.database.TaskDatabase
import dev.jsjh.timebox.data.remote.SupabaseSync
import dev.jsjh.timebox.data.remote.SyncManager
import dev.jsjh.timebox.data.remote.DurableSync
import dev.jsjh.timebox.data.remote.SyncScheduler
import dev.jsjh.timebox.data.repository.RoomTaskRepository
import dev.jsjh.timebox.data.repository.RoomStatisticsRepository
import dev.jsjh.timebox.data.repository.SyncedTaskRepository
import dev.jsjh.timebox.data.repository.createTutorialSeedData
import dev.jsjh.timebox.domain.repository.TaskRepository
import dev.jsjh.timebox.diagnostics.StartupTrace
import dev.jsjh.timebox.diagnostics.traceStep
import dev.jsjh.timebox.feature.editor.TaskEditorDialog
import dev.jsjh.timebox.feature.home.HomeScreen
import dev.jsjh.timebox.feature.settings.AppLanguage
import dev.jsjh.timebox.feature.settings.AppSettings
import dev.jsjh.timebox.feature.settings.AppSettingsStore
import dev.jsjh.timebox.feature.pro.Overlays
import dev.jsjh.timebox.feature.pro.PRO_ANNOUNCEMENT_ENTRY
import dev.jsjh.timebox.feature.pro.PRO_SETTINGS_ENTRY
import dev.jsjh.timebox.feature.pro.rememberProFlow
import dev.jsjh.timebox.feature.settings.SettingsScreen
import dev.jsjh.timebox.feature.settings.effectiveToday
import dev.jsjh.timebox.feature.stats.StatisticsRoute
import dev.jsjh.timebox.feature.timetable.TimetableScreen
import dev.jsjh.timebox.feature.todo.TodoScreen
import dev.jsjh.timebox.feature.todo.TodoTaskOrderStore
import dev.jsjh.timebox.feature.tutorial.TutorialPreviewHost
import dev.jsjh.timebox.feature.tutorial.TutorialAutoDecision
import dev.jsjh.timebox.feature.tutorial.TutorialAutoStatus
import dev.jsjh.timebox.feature.tutorial.TutorialLaunchSource
import dev.jsjh.timebox.feature.tutorial.TutorialMaterializationResult
import dev.jsjh.timebox.feature.tutorial.TutorialOnboardingStore
import dev.jsjh.timebox.feature.tutorial.TutorialSession
import dev.jsjh.timebox.feature.tutorial.TutorialTarget
import dev.jsjh.timebox.feature.tutorial.TutorialTargetRegistry
import dev.jsjh.timebox.feature.tutorial.decideAutoTutorial
import dev.jsjh.timebox.feature.tutorial.materializeTutorialResult
import dev.jsjh.timebox.feature.tutorial.tutorialTarget
import dev.jsjh.timebox.notification.ReminderScheduler
import dev.jsjh.timebox.notification.ReminderRefreshBus
import dev.jsjh.timebox.notification.ReminderSettings
import dev.jsjh.timebox.notification.ReminderSettingsStore
import dev.jsjh.timebox.widget.TodoWidgetUpdater
import dev.jsjh.timebox.widget.WidgetAccessStore
import dev.jsjh.timebox.widget.WidgetLaunchRequest
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NavBackground = Color(0xFF1E1E1E)
private val NavDivider = Color(0xFF2A2A2A)
private val NavActive = Color(0xFF8687E7)
private val NavInactive = Color(0xFF99A1AF)

private data class ActiveTutorial(
    val ownerKey: String,
    val session: TutorialSession
)

@Composable
fun TimeBoxingApp(
    onRequestNotificationPermission: () -> Unit = {},
    onRequestBatteryOptimizationExemption: () -> Unit = {},
    onAdsAllowed: (Boolean) -> Unit = {},
    onProFlowBlockingChanged: (Boolean) -> Unit = {},
    onReviewAchievement: (String) -> Unit = {},
    onLoginScreenVisible: (Boolean) -> Unit = {},
    initialShowSystemNavigationBar: Boolean = false,
    onSystemNavigationBarPreferenceChange: (Boolean) -> Unit = {},
    widgetLaunchRequest: WidgetLaunchRequest? = null,
    onWidgetLaunchRequestConsumed: () -> Unit = {},
    startupTrace: StartupTrace? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val migrationFailedMessage = stringResource(R.string.migration_failed)
    DisposableEffect(startupTrace) {
        startupTrace?.event("compose.enter")
        onDispose { startupTrace?.event("compose.dispose") }
    }
    LaunchedEffect(Unit) {
        startupTrace.traceStep("auth.restore") { AuthRepository.restoreSession(context, startupTrace) }
    }

    val authState by AuthRepository.authState.collectAsState()
    val billing = remember(context.applicationContext) { ProBillingManager.get(context) }
    val billingState by billing.uiState.collectAsState()
    val proFlow = rememberProFlow()
    val loggedInUserId = (authState as? AuthState.LoggedIn)?.userId
    var subscriptionCacheExpired by remember(billingState.subscriptionCacheExpiresAt) { mutableStateOf(false) }
    LaunchedEffect(billingState.subscriptionCacheExpiresAt) {
        val expiresAt = billingState.subscriptionCacheExpiresAt
        if (expiresAt > 0) {
            delay((expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
            subscriptionCacheExpired = true
            billing.refreshEntitlements(force = true)
        }
    }
    val entitlement = billingState.entitlement.takeIf { loggedInUserId != null && !subscriptionCacheExpired } ?: ProEntitlement.Free
    val effectivePro = entitlement.isPro
    // A restored subscriber may have no local cache; wait for the first Play reply before requesting ads.
    val proCheckPending = authState == AuthState.Loading || (loggedInUserId != null && !billingState.purchaseCheckFinished)
    val adsBlocked = effectivePro || proCheckPending
    val uriHandler = LocalUriHandler.current
    val managePro: () -> Unit = { runCatching { uriHandler.openUri(BillingProductConfig.PLAY_SUBSCRIPTION_MANAGE_URL) } }
    LaunchedEffect(adsBlocked) { onAdsAllowed(!adsBlocked) }
    val trialEndsAt = ProEntitlementStore.trialEndsAt(context, entitlement)
    LaunchedEffect(authState, entitlement, billingState.purchaseCheckFinished, trialEndsAt) {
        if (authState == AuthState.Loading) return@LaunchedEffect
        TimeBoxAnalytics.setProStatus(ProEntitlementStore.analyticsStatus(context, entitlement))
        if (trialEndsAt != null) {
            delay((trialEndsAt - System.currentTimeMillis()).coerceAtLeast(0L))
            TimeBoxAnalytics.setProStatus(ProEntitlementStore.analyticsStatus(context, entitlement))
        }
    }
    LaunchedEffect(loggedInUserId) {
        if (loggedInUserId != null) {
            WidgetAccessStore.scheduleExpiryRefresh(context)
            billing.refreshEntitlements()
        }
    }
    LaunchedEffect(authState) {
        val stateName = when (authState) {
            AuthState.Loading -> "loading"
            AuthState.SignedOut -> "signed_out"
            AuthState.Guest -> "guest"
            is AuthState.LoggedIn -> "logged_in"
            is AuthState.Error -> "error"
        }
        startupTrace?.event("ui.auth_state state=$stateName")
    }
    val tutorialOwnerKey = when (val state = authState) {
        AuthState.Guest -> "guest"
        is AuthState.LoggedIn -> "user:${state.userId}"
        else -> "unavailable"
    }
    var activeTutorial by remember { mutableStateOf<ActiveTutorial?>(null) }
    var tutorialGateResolvedFor by remember { mutableStateOf<String?>(null) }
    val tutorialSession = activeTutorial
        ?.takeIf { it.ownerKey == tutorialOwnerKey }
        ?.session
    val tutorialGateResolved = tutorialGateResolvedFor == tutorialOwnerKey
    val loginScreenVisible = authState is AuthState.SignedOut || authState is AuthState.Error
    val canRequestAds = AdsConsentManager.canRequestAds && !adsBlocked

    LaunchedEffect(authState, canRequestAds, tutorialGateResolved, tutorialSession) {
        val authReady = authState is AuthState.Guest || authState is AuthState.LoggedIn
        if (
            authReady &&
            tutorialGateResolved &&
            tutorialSession == null &&
            canRequestAds &&
            OpeningNativeAdGate.canPreloadForCurrentLaunch()
        ) {
            OpeningNativeAdPreloader.preload(
                context = context,
                adUnitId = BuildConfig.ADMOB_OPENING_NATIVE_AD_UNIT_ID
            )
        }
    }

    LaunchedEffect(loginScreenVisible) {
        if (loginScreenVisible) TimeBoxAnalytics.loginScreenViewed()
        onLoginScreenVisible(loginScreenVisible)
    }

    var showMigrationDialog by remember { mutableStateOf(false) }
    var migrationCheckedFor by remember { mutableStateOf("") }
    var migrationCheckInProgress by remember { mutableStateOf(false) }
    var migrationInProgress by remember { mutableStateOf(false) }
    var migrationReloadKey by remember { mutableStateOf(0) }
    var restoredAccount by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val currentAnnouncement = CurrentAppAnnouncement.value
    var visibleAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }
    val showAppAnnouncement = visibleAnnouncementId == currentAnnouncement.id
    var announcementDisplayCount by rememberSaveable(currentAnnouncement.id) { mutableStateOf(0) }
    val proOrAnnouncementBlocking = proFlow.blocking || showAppAnnouncement
    LaunchedEffect(proOrAnnouncementBlocking) { onProFlowBlockingChanged(proOrAnnouncementBlocking) }
    val openingAdAllowedForLaunch = remember { !AppAnnouncementStore.shouldShow(context, currentAnnouncement) }
    var blockingUi by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val migrationDecisionPending = authState.let { state ->
        state is AuthState.LoggedIn &&
            AuthRepository.hadGuestSessionBeforeLogin &&
            (migrationCheckedFor != state.userId || migrationCheckInProgress)
    }
    LaunchedEffect(authState, showMigrationDialog, migrationDecisionPending, migrationInProgress, restoredAccount, migrationReloadKey) {
        proFlow.finishLoginIfReady(loggedInUserId != null && restoredAccount == (loggedInUserId to migrationReloadKey) &&
            !showMigrationDialog && !migrationDecisionPending && !migrationInProgress)
        if (authState is AuthState.Guest || authState is AuthState.SignedOut || authState is AuthState.Error) proFlow.closePaywall()
    }
    LaunchedEffect(effectivePro) { if (effectivePro) visibleAnnouncementId = null }

    LaunchedEffect(
        authState,
        showMigrationDialog,
        migrationDecisionPending,
        tutorialGateResolved,
        tutorialSession,
        blockingUi,
        lifecycleState,
        showAppAnnouncement,
        widgetLaunchRequest,
        adsBlocked,
        proFlow.blocking,
        migrationInProgress
    ) {
        val authReady = authState is AuthState.Guest || authState is AuthState.LoggedIn
        if (
            authReady &&
            tutorialGateResolved &&
            tutorialSession == null &&
            !showMigrationDialog &&
            !migrationDecisionPending &&
            !migrationInProgress &&
            !blockingUi &&
            !proFlow.blocking &&
            !adsBlocked &&
            !showAppAnnouncement &&
            widgetLaunchRequest == null &&
            lifecycleState == Lifecycle.State.RESUMED &&
            !OpeningNativeAdGate.isOverlayActive()
        ) {
            AppAnnouncementStore.markShownIfEligible(context, currentAnnouncement)?.let { count ->
                OpeningNativeAdGate.disableForCurrentLaunch()
                OpeningNativeAdPreloader.clear()
                announcementDisplayCount = count
                TimeBoxAnalytics.announcementShown(currentAnnouncement.id)
                visibleAnnouncementId = currentAnnouncement.id
            }
        }
    }

    when (val state = authState) {
        AuthState.Loading -> Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0D0D0D)))

        AuthState.SignedOut, is AuthState.Error -> LoginScreen(onLoginSuccess = {})

        AuthState.Guest -> MainApp(
            context = context,
            startupTrace = startupTrace,
            userId = "guest",
            isGuest = true,
            reloadKey = migrationReloadKey,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onRequestBatteryOptimizationExemption = onRequestBatteryOptimizationExemption,
            initialShowSystemNavigationBar = initialShowSystemNavigationBar,
            onSystemNavigationBarPreferenceChange = onSystemNavigationBarPreferenceChange,
            widgetLaunchRequest = widgetLaunchRequest,
            onWidgetLaunchRequestConsumed = onWidgetLaunchRequestConsumed,
            tutorialSession = tutorialSession,
            tutorialGateResolved = tutorialGateResolved,
            autoTutorialAllowed = true,
            allowOpeningAd = openingAdAllowedForLaunch && !showAppAnnouncement && !proFlow.blocking,
            adsBlocked = adsBlocked,
            proEntitlement = entitlement,
            onOpenPro = { proFlow.openPro(PRO_SETTINGS_ENTRY, false) },
            onManagePro = managePro,
            onOpenWidgetLocked = { if (!WidgetAccessStore.isUnlocked(context)) proFlow.openLockedWidget() },
            onReviewAchievement = onReviewAchievement,
            onBlockingUiChange = { blockingUi = it },
            onTutorialGateResolved = { tutorialGateResolvedFor = tutorialOwnerKey },
            onTutorialSessionChange = { session ->
                activeTutorial = session?.let { ActiveTutorial(tutorialOwnerKey, it) }
            }
        )

        is AuthState.LoggedIn -> {
            LaunchedEffect(state.userId) {
                if (AuthRepository.hadGuestSessionBeforeLogin && migrationCheckedFor != state.userId) {
                    migrationCheckInProgress = true
                    WidgetAccessStore.migrateGuestAccessTo(context, state.userId)
                    val hasData = withContext(Dispatchers.IO) { TaskDatabase.hasGuestData(context) }
                    migrationCheckedFor = state.userId
                    if (hasData) showMigrationDialog = true
                    migrationCheckInProgress = false
                }
            }

            if (showMigrationDialog) {
                MigrationDialog(
                    onMigrate = {
                        showMigrationDialog = false
                        migrationInProgress = true
                        scope.launch {
                            val success = try {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        val db = TaskDatabase.get(context, state.userId)
                                        DurableSync.reconcile(state.userId, db)
                                        TaskDatabase.migrateGuestData(context, state.userId)
                                        DurableSync.queueLocalRowsMissingFromServer(db)
                                        SyncScheduler.enqueueUpload(context, state.userId)
                                        runCatching { DurableSync.uploadPending(state.userId, db) }
                                    }.isSuccess
                                }
                            } finally {
                                migrationInProgress = false
                            }
                            if (success) {
                                migrationReloadKey++
                            } else {
                                Toast.makeText(context, migrationFailedMessage, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onStartFresh = {
                        showMigrationDialog = false
                        migrationInProgress = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        val db = TaskDatabase.get(context, state.userId)
                                        DurableSync.replaceLocalFromServer(state.userId, db)
                                    }
                                }
                            } finally {
                                migrationInProgress = false
                            }
                            migrationReloadKey++
                        }
                    }
                )
            }

            MainApp(
                context = context,
                startupTrace = startupTrace,
                userId = state.userId,
                isGuest = false,
                reloadKey = migrationReloadKey,
                allowInitialRestore = !showMigrationDialog && !migrationDecisionPending && !migrationInProgress,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onRequestBatteryOptimizationExemption = onRequestBatteryOptimizationExemption,
                initialShowSystemNavigationBar = initialShowSystemNavigationBar,
                onSystemNavigationBarPreferenceChange = onSystemNavigationBarPreferenceChange,
                widgetLaunchRequest = widgetLaunchRequest,
                onWidgetLaunchRequestConsumed = onWidgetLaunchRequestConsumed,
                tutorialSession = tutorialSession,
                tutorialGateResolved = tutorialGateResolved,
                autoTutorialAllowed = !showMigrationDialog && !migrationDecisionPending && !migrationInProgress,
                allowOpeningAd = openingAdAllowedForLaunch && !showAppAnnouncement && !proFlow.blocking,
                adsBlocked = adsBlocked,
                proEntitlement = entitlement,
                onOpenPro = { proFlow.openPro(PRO_SETTINGS_ENTRY, true) },
                onManagePro = managePro,
                onOpenWidgetLocked = { if (!WidgetAccessStore.isUnlocked(context)) proFlow.openLockedWidget() },
                onReviewAchievement = onReviewAchievement,
                onInitialRestoreReady = { restoredAccount = state.userId to migrationReloadKey },
                onBlockingUiChange = { blockingUi = it },
                onTutorialGateResolved = { tutorialGateResolvedFor = tutorialOwnerKey },
                onTutorialSessionChange = { session ->
                    activeTutorial = session?.let { ActiveTutorial(tutorialOwnerKey, it) }
                }
            )
        }
    }

    if (
        showAppAnnouncement &&
        !adsBlocked &&
        !proFlow.blocking &&
        (authState is AuthState.Guest || authState is AuthState.LoggedIn) &&
        tutorialGateResolved &&
        tutorialSession == null &&
        !blockingUi &&
        !showMigrationDialog &&
        !migrationDecisionPending
    ) {
        AppAnnouncementDialog(
            announcement = currentAnnouncement,
            displayCount = announcementDisplayCount,
            onPrimaryAction = {
                proFlow.openPro(PRO_ANNOUNCEMENT_ENTRY, loggedInUserId != null)
                true
            },
            onDismiss = { source, suppress ->
                if (suppress) AppAnnouncementStore.suppress(context, currentAnnouncement)
                TimeBoxAnalytics.announcementDismissed(
                    announcementId = currentAnnouncement.id,
                    source = source
                )
                visibleAnnouncementId = null
            }
        )
    }
    proFlow.Overlays(billing, billingState, loggedInUserId, effectivePro, proCheckPending)
}

@Composable
private fun MainApp(
    context: android.content.Context,
    startupTrace: StartupTrace?,
    userId: String,
    isGuest: Boolean,
    reloadKey: Int,
    allowInitialRestore: Boolean = true,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryOptimizationExemption: () -> Unit,
    initialShowSystemNavigationBar: Boolean,
    onSystemNavigationBarPreferenceChange: (Boolean) -> Unit,
    widgetLaunchRequest: WidgetLaunchRequest?,
    onWidgetLaunchRequestConsumed: () -> Unit,
    tutorialSession: TutorialSession?,
    tutorialGateResolved: Boolean,
    autoTutorialAllowed: Boolean,
    allowOpeningAd: Boolean,
    adsBlocked: Boolean,
    proEntitlement: ProEntitlement,
    onOpenPro: () -> Unit,
    onManagePro: () -> Unit,
    onOpenWidgetLocked: () -> Unit,
    onReviewAchievement: (String) -> Unit,
    onInitialRestoreReady: () -> Unit = {},
    onBlockingUiChange: (Boolean) -> Unit,
    onTutorialGateResolved: () -> Unit,
    onTutorialSessionChange: (TutorialSession?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val guestNeedsInitialSeed = remember(userId, isGuest, reloadKey) {
        isGuest && !TaskDatabase.exists(context, userId)
    }
    var restoreReady by remember(userId, isGuest, reloadKey) { mutableStateOf(isGuest) }
    var seededThisLaunch by remember(userId, isGuest, reloadKey) {
        mutableStateOf(guestNeedsInitialSeed)
    }

    LaunchedEffect(userId, isGuest, reloadKey, allowInitialRestore) {
        if (!isGuest) {
            if (!allowInitialRestore) return@LaunchedEffect
            seededThisLaunch = runCatching {
                startupTrace.traceStep("restore.initial") {
                    withContext(Dispatchers.IO) {
                        var seeded = false
                        val hadLocalDatabase = TaskDatabase.exists(context, userId)
                        val database = startupTrace.traceStep("restore.open_database") { TaskDatabase.get(context, userId) }
                        val templateDao = database.taskTemplateDao()
                        val dailyTaskDao = database.dailyTaskDao()
                        val remoteStatus = DurableSync.reconcile(userId, database, startupTrace)
                        val hasDataAfterReconcile = templateDao.count() > 0 || dailyTaskDao.count() > 0
                        if (!hadLocalDatabase && !hasDataAfterReconcile && remoteStatus.templateCount == 0 && remoteStatus.taskCount == 0) {
                            val seededRepository = RoomTaskRepository(
                                templateDao = templateDao,
                                dailyTaskDao = dailyTaskDao,
                                tutorialSeedCopy = tutorialSeedCopy(context),
                                seedInitialData = true,
                                onTutorialSeeded = TimeBoxAnalytics::tutorialSeeded
                            )
                            seededRepository.initialize()
                            DurableSync.queueSeedData(userId, database)
                            seeded = true
                        }
                        seeded
                    }
                }
            }.getOrDefault(false)
            restoreReady = true
            onInitialRestoreReady()
            startupTrace?.event("restore.ready")
        }
    }

    if (!restoreReady) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0D0D0D)))
        return
    }

    DisposableEffect(startupTrace, userId, reloadKey) {
        startupTrace?.event("ui.main_committed")
        onDispose { startupTrace?.event("ui.main_disposed") }
    }

    val appLanguage = currentAppLanguage(context)
    LaunchedEffect(isGuest, appLanguage) {
        TimeBoxAnalytics.setUserContext(isGuest = isGuest, language = appLanguage)
    }
    val repository: TaskRepository = remember(userId, isGuest, reloadKey, appLanguage) {
        val database = TaskDatabase.get(context, userId)
        val room = RoomTaskRepository(
            templateDao = database.taskTemplateDao(),
            dailyTaskDao = database.dailyTaskDao(),
            tutorialSeedCopy = tutorialSeedCopy(context),
            seedInitialData = guestNeedsInitialSeed,
            onTutorialSeeded = TimeBoxAnalytics::tutorialSeeded
        )
        if (isGuest) {
            room
        } else {
            SyncedTaskRepository(
                database = database,
                local = room,
                templateDao = database.taskTemplateDao(),
                dailyTaskDao = database.dailyTaskDao(),
                userId = userId
            )
        }
    }

    val appSettingsStore = remember(context) { AppSettingsStore(context) }
    val statisticsRepository = remember(userId, reloadKey) {
        RoomStatisticsRepository(TaskDatabase.get(context, userId))
    }
    var appSettings by remember {
        mutableStateOf(appSettingsStore.read().copy(showSystemNavigationBar = initialShowSystemNavigationBar))
    }
    val nowForDayBoundary by produceState(initialValue = LocalDateTime.now(), appSettings.dayStartHour, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) value = LocalDateTime.now()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        try {
            while (true) {
                val now = LocalDateTime.now()
                value = now
                delay((60_000L - now.second * 1_000L - now.nano / 1_000_000L).coerceAtLeast(1L))
            }
        } finally {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val appToday = effectiveToday(appSettings.dayStartHour, nowForDayBoundary)
    val visibleTabs = remember(appSettings.showStatistics) { visibleAppTabs(appSettings.showStatistics) }
    val currentTime = nowForDayBoundary.toLocalTime()
    val todoOrderStore = remember(context, userId) {
        TodoTaskOrderStore(context, userId)
    }
    val appState = rememberTimeBoxingAppState(repository, appToday, todoOrderStore, startupTrace)
    LaunchedEffect(appState, tutorialSession) {
        if (tutorialSession == null) appState.reviewAchievements.collect(onReviewAchievement)
    }
    DisposableEffect(appState, appState.editorDraft != null) {
        onBlockingUiChange(appState.editorDraft != null)
        onDispose { onBlockingUiChange(false) }
    }
    val tutorialStore = remember(context) { TutorialOnboardingStore(context) }
    var tutorialEligibilityHandled by remember(userId, reloadKey) { mutableStateOf(false) }
    var startupRequestsDispatched by remember(userId, reloadKey) { mutableStateOf(false) }

    LaunchedEffect(
        userId,
        reloadKey,
        restoreReady,
        autoTutorialAllowed,
        tutorialGateResolved,
        tutorialEligibilityHandled,
        seededThisLaunch,
        repository,
        appToday
    ) {
        if (
            !restoreReady ||
            !autoTutorialAllowed ||
            tutorialGateResolved ||
            tutorialEligibilityHandled
        ) return@LaunchedEffect

        if (seededThisLaunch) {
            runCatching { repository.getTasks(appToday) }
        }
        val status = tutorialStore.readStatus()
        val decision = decideAutoTutorial(status, seededThisLaunch)
        tutorialEligibilityHandled = true
        when (decision) {
            TutorialAutoDecision.START_FRESH -> {
                tutorialStore.markInProgress()
                onTutorialSessionChange(
                    TutorialSession(source = TutorialLaunchSource.AUTO_NEW)
                )
            }

            TutorialAutoDecision.RESTART -> onTutorialSessionChange(
                TutorialSession(
                    source = TutorialLaunchSource.AUTO_NEW,
                    isRestart = true
                )
            )

            TutorialAutoDecision.DO_NOT_START -> {
                if (status == TutorialAutoStatus.NEW) {
                    tutorialStore.markIneligible()
                }
            }
        }
        onTutorialGateResolved()
    }

    LaunchedEffect(userId, reloadKey, tutorialGateResolved, tutorialSession) {
        if (
            !tutorialGateResolved ||
            tutorialSession != null ||
            startupRequestsDispatched
        ) return@LaunchedEffect
        startupRequestsDispatched = true
        onRequestNotificationPermission()
        onRequestBatteryOptimizationExemption()
    }

    LaunchedEffect(appState.currentTab) {
        TimeBoxAnalytics.screenViewed(appState.currentTab.name.lowercase())
    }
    DisposableEffect(userId, isGuest, appState, lifecycleOwner) {
        if (isGuest) return@DisposableEffect onDispose { }
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    // Start a best-effort upload immediately while this process still has time to run.
                    // WorkManager remains the durable fallback if Android interrupts this attempt.
                    SyncScheduler.enqueueUpload(context, userId)
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                DurableSync.uploadPending(userId, TaskDatabase.get(context, userId))
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_START -> scope.launch {
                    runCatching {
                        DurableSync.reconcile(userId, TaskDatabase.get(context, userId))
                    }.onSuccess {
                        appState.refreshAll()
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(appToday) {
        appState.updateTodayDate(appToday)
    }
    LaunchedEffect(widgetLaunchRequest?.nonce, appState, userId) {
        val request = widgetLaunchRequest ?: return@LaunchedEffect
        val destination = when {
            request.openWidgetLocked -> "widget_locked"
            request.openTask -> "task"
            request.openAddTask -> "add_task"
            request.openSettings -> "settings"
            else -> "todo"
        }
        TimeBoxAnalytics.widgetOpened(destination)
        startupTrace.traceStep("widget.handle destination=$destination") {
            if (request.openTask) {
                if (!appState.openWidgetTaskEditor(request.taskTarget, userId)) {
                    TodoWidgetUpdater.requestUpdate(context)
                }
            } else {
                if (request.openWidgetLocked) onOpenWidgetLocked()
                if (request.openTodo) appState.selectTab(AppTab.TODO)
                if (request.openSettings) appState.selectTab(AppTab.SETTINGS)
                if (request.openAddTask) appState.openNewTaskEditor(date = appState.today)
            }
            onWidgetLaunchRequestConsumed()
        }
    }
    LaunchedEffect(appState.scheduleLimitMessage) {
        val message = appState.scheduleLimitMessage ?: return@LaunchedEffect
        val toastMessage = if (message == ScheduleLimitMessageToken) {
            context.getString(R.string.schedule_limit_message, MaxConcurrentTimeBlocks)
        } else {
            message
        }
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
        appState.clearScheduleLimitMessage()
    }
    var showBig3LimitNotice by remember { mutableStateOf(false) }
    LaunchedEffect(appState.big3LimitNoticeCount) {
        if (appState.big3LimitNoticeCount == 0) return@LaunchedEffect
        showBig3LimitNotice = true
        delay(2_400)
        showBig3LimitNotice = false
    }
    LaunchedEffect(userId, appState.todayTasks, appSettings.dayStartHour) {
        TodoWidgetUpdater.requestUpdate(context)
    }
    LaunchedEffect(appState) {
        ReminderRefreshBus.events.collect {
            appState.refreshAll()
        }
    }

    fun updateAppSettings(next: AppSettings) {
        val sanitized = next.copy(dayStartHour = next.dayStartHour.coerceIn(0, 6))
        appSettingsStore.write(sanitized)
        appSettings = sanitized
        appState.ensureStatisticsVisibility(sanitized.showStatistics)
        onSystemNavigationBarPreferenceChange(sanitized.showSystemNavigationBar)
    }

    val reminderSettingsStore = remember(context) { ReminderSettingsStore(context) }
    var reminderSettings by remember { mutableStateOf(reminderSettingsStore.read()) }

    fun updateReminderSettings(next: ReminderSettings) {
        val enablingNotifications = !reminderSettings.notificationsEnabled && next.notificationsEnabled
        if (reminderSettings.notificationsEnabled != next.notificationsEnabled) {
            TimeBoxAnalytics.notificationSettingsChanged(next.notificationsEnabled)
        }
        reminderSettingsStore.write(next)
        reminderSettings = next
        ReminderScheduler.createChannels(context)
        if (!next.notificationsEnabled) ReminderScheduler.cancelAll(context)
        if (enablingNotifications) onRequestNotificationPermission()
    }

    LaunchedEffect(userId, repository, reminderSettings, appSettings.dayStartHour, appState.reminderScheduleRevision) {
        if (!reminderSettings.notificationsEnabled) {
            ReminderScheduler.cancelAll(context)
            return@LaunchedEffect
        }
        runCatching {
            val candidates = repository.getReminderCandidates()
            ReminderScheduler.syncAllTasks(
                context = context,
                tasks = candidates,
                settings = reminderSettings,
                dayStartHour = appSettings.dayStartHour
            )
        }
    }

    LaunchedEffect(appState.today, appState.todayTasks, reminderSettings) {
        ReminderScheduler.syncTasks(context, appState.today, appState.todayTasks, reminderSettings, appSettings.dayStartHour)
    }
    LaunchedEffect(appState.selectedDate, appState.selectedDateTasks, appState.selectedDateTasksLoaded, reminderSettings) {
        if (appState.selectedDate != appState.today && appState.selectedDateTasksLoaded) {
            ReminderScheduler.syncTasks(context, appState.selectedDate, appState.selectedDateTasks, reminderSettings, appSettings.dayStartHour)
        }
    }

    var todoBannerRequested by remember { mutableStateOf(appState.currentTab == AppTab.TODO) }
    var statsBannerRequested by remember { mutableStateOf(false) }
    LaunchedEffect(appState.currentTab, tutorialSession) {
        if (tutorialSession == null) {
            when (appState.currentTab) {
                AppTab.TODO -> todoBannerRequested = true
                AppTab.STATS -> statsBannerRequested = true
                else -> Unit
            }
        }
    }
    val todoBannerAdView = if (todoBannerRequested && !adsBlocked) {
        rememberBannerAdView(
            adUnitId = BuildConfig.ADMOB_TODO_BANNER_AD_UNIT_ID,
            placement = TimeBoxAnalytics.PLACEMENT_TODO_BANNER
        )
    } else {
        null
    }
    val settingsBannerAdView = if (!adsBlocked) rememberBannerAdView(
        adUnitId = BuildConfig.ADMOB_SETTINGS_BANNER_AD_UNIT_ID,
        placement = TimeBoxAnalytics.PLACEMENT_SETTINGS_BANNER
    ) else null
    val statsBannerAdView = if (statsBannerRequested && !adsBlocked) {
        rememberBannerAdView(
            adUnitId = BuildConfig.ADMOB_SETTINGS_BANNER_AD_UNIT_ID,
            placement = TimeBoxAnalytics.PLACEMENT_STATS_BANNER
        )
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth().background(NavBackground)) {
                    val visibleBanner = if (tutorialSession == null) {
                        when (appState.currentTab) {
                            AppTab.TODO -> todoBannerAdView
                            AppTab.STATS -> statsBannerAdView
                            AppTab.SETTINGS -> settingsBannerAdView
                            else -> null
                        }
                    } else {
                        null
                    }
                    if (visibleBanner != null) {
                        BannerAdBar(visibleBanner)
                    }
                    AppBottomBar(
                        currentTab = appState.currentTab,
                        tabs = visibleTabs,
                        onTabSelected = { tab ->
                            if (tab == AppTab.TIMETABLE) appState.openTimetable(appToday) else appState.selectTab(tab)
                        }
                    )
                }
            }
        ) { innerPadding ->
            val contentModifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
            when (appState.currentTab) {
                AppTab.HOME -> HomeScreen(
                    modifier = contentModifier,
                    tasks = appState.todayTasks,
                    date = appState.today,
                    currentTime = currentTime,
                    dayStartHour = appSettings.dayStartHour,
                    onOpenTimetable = { appState.openTimetable(appToday) },
                    onMarkTaskComplete = { appState.toggleCompleted(it, appState.today) },
                    onOpenTask = { appState.openTaskEditor(it, appState.today) },
                    onAddTask = { appState.openNewTaskEditor(date = appState.today) },
                    onNotificationsClick = {}
                )
                AppTab.TODO -> TodoScreen(
                    modifier = contentModifier,
                    tasks = appState.todayTodoTasks,
                    date = appState.today,
                    recurrenceByTemplateId = appState.recurrenceByTemplateId,
                    otherHabits = appState.otherHabits,
                    pastIncompleteTasks = appState.pastIncompleteTasks,
                    carryOverInProgress = appState.carryOverInProgress,
                    carryOverFailed = appState.carryOverFailed,
                    brainDumpSelectedTags = appState.brainDumpSelectedTags,
                    brainDumpTagsExpanded = appState.brainDumpTagsExpanded,
                    onBrainDumpTagToggle = appState::toggleBrainDumpTag,
                    onBrainDumpTagsExpandedChange = appState::updateBrainDumpTagsExpanded,
                    onQuickAddTask = { appState.quickAddTask(it, appState.today) },
                    onOpenAddTaskEditor = { appState.openNewTaskEditor(date = appState.today, initialTitle = it) },
                    onCarryOverPastTasks = appState::carryOverPastIncompleteTasks,
                    onDismissPastTask = appState::dismissPastTask,
                    onToggleBig3 = appState::toggleBig3,
                    onToggleComplete = { appState.toggleCompleted(it, appState.today) },
                    onOpenTask = { appState.openTaskEditor(it, appState.today) },
                    onReorderTask = { id, toIndex -> appState.reorderTodayTodoTask(id, toIndex) }
                )
                AppTab.TIMETABLE -> TimetableScreen(
                    modifier = contentModifier,
                    tasks = appState.selectedDateTasks,
                    date = appState.selectedDate,
                    currentTime = currentTime,
                    showCurrentTime = appState.selectedDate == appToday,
                    onPreviousDay = { appState.moveSelectedDateBy(-1) },
                    onNextDay = { appState.moveSelectedDateBy(1) },
                    onToday = { appState.selectDate(appToday) },
                    today = appToday,
                    calendarToday = nowForDayBoundary.toLocalDate(),
                    calendarStatsRefreshKey = appState to appState.calendarStatsRevision,
                    calendarStatsForDates = { dates ->
                        withContext(Dispatchers.IO) { appState.completionCounts(dates) }
                    },
                    onSelectDate = { date -> appState.selectDate(date) },
                    onAddTaskForDate = { date -> appState.openNewTaskEditor(date) },
                    onOpenTask = { appState.openTaskEditor(it, appState.selectedDate) },
                    onToggleComplete = { appState.toggleCompleted(it, appState.selectedDate) },
                    onMoveToUnscheduled = { appState.moveToUnscheduled(it, appState.selectedDate) },
                    onUpdateSchedule = { taskId, schedule -> appState.updateSchedule(taskId, appState.selectedDate, schedule) },
                    onAddTask = { appState.openNewTaskEditor(appState.selectedDate) }
                )
                AppTab.STATS -> key(userId) {
                    StatisticsRoute(
                        modifier = contentModifier,
                        repository = statisticsRepository,
                        ownerKey = userId,
                        today = nowForDayBoundary.toLocalDate(),
                        weekStart = appSettings.statisticsWeekStart,
                        refreshKey = appState.calendarStatsRevision
                    )
                }
                AppTab.SETTINGS -> SettingsScreen(
                    modifier = contentModifier,
                    appSettings = appSettings,
                    onAppSettingsChange = ::updateAppSettings,
                    reminderSettings = reminderSettings,
                    proEntitlement = proEntitlement,
                    adsBlocked = adsBlocked,
                    onOpenPro = onOpenPro,
                    onManagePro = onManagePro,
                    onReminderSettingsChange = ::updateReminderSettings,
                    onSignIn = { scope.launch { AuthRepository.signInWithGoogle(context, "settings") } },
                    onSignOut = { scope.launch { AuthRepository.signOut(context) } },
                    onSyncNow = {
                        scope.launch {
                            val database = TaskDatabase.get(context, userId)
                            SyncManager.syncAll(
                                userId = userId,
                                database = database
                            )
                            appState.refreshAll()
                        }
                    },
                    onRefreshStatus = { uid ->
                        scope.launch {
                            SyncManager.refreshRemoteStatus(userId = uid)
                        }
                    },
                    onOpenTutorial = {
                        onTutorialSessionChange(
                            TutorialSession(source = TutorialLaunchSource.SETTINGS)
                        )
                    }
                )
            }
        }

        appState.editorDraft?.let { draft ->
            TaskEditorDialog(
                draft = draft,
                today = appState.today,
                onDismiss = appState::dismissEditor,
                onDelete = if (draft.taskId != null || draft.templateId != null) appState::deleteEditingTask else null,
                onSave = appState::saveEditor,
                onChange = { updated -> appState.updateEditor { updated } }
            )
        }

        AnimatedVisibility(
            visible = showBig3LimitNotice,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 92.dp),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
        ) {
            Big3LimitNotice()
        }

        if (!adsBlocked && allowOpeningAd && tutorialGateResolved && tutorialSession == null) {
            OpeningNativeAdOverlay()
        }

        if (tutorialSession != null) {
            val previewSeedData = remember(appState.today, appLanguage) {
                createTutorialSeedData(
                    copy = tutorialSeedCopy(context),
                    anchorDate = appState.today
                )
            }
            TutorialPreviewHost(
                seedData = previewSeedData,
                visibleTabs = visibleTabs,
                date = appState.today,
                source = tutorialSession.source,
                isRestart = tutorialSession.isRestart,
                onSkip = {
                    if (tutorialSession.source == TutorialLaunchSource.AUTO_NEW) {
                        tutorialStore.markSkipped()
                    }
                    onTutorialSessionChange(null)
                },
                onComplete = { completion ->
                    when (
                        materializeTutorialResult(
                            repository = repository,
                            date = appState.today,
                            source = tutorialSession.source,
                            result = completion
                        )
                    ) {
                        TutorialMaterializationResult.SUCCESS -> {
                            TimeBoxAnalytics.tutorialMaterializationResult(success = true)
                            tutorialStore.markCompleted()
                            appState.refreshAll()
                            true
                        }

                        TutorialMaterializationResult.FAILED -> {
                            TimeBoxAnalytics.tutorialMaterializationResult(success = false)
                            false
                        }

                        TutorialMaterializationResult.NOT_REQUIRED -> true
                    }
                },
                onExit = { onTutorialSessionChange(null) }
            )
        }
    }
}

@Composable
private fun Big3LimitNotice() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF242424))
            .border(0.7.dp, NavActive.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x33FF9680)),
            contentAlignment = Alignment.Center
        ) {
            Text("3", style = TextStyle(color = Color(0xFFFF9680), fontSize = 16.sp, fontWeight = FontWeight.Bold))
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                stringResource(R.string.todo_big3_limit_title),
                style = TextStyle(color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            )
            Text(
                stringResource(R.string.todo_big3_limit_message),
                style = TextStyle(color = NavInactive, fontSize = 12.sp, lineHeight = 17.sp)
            )
        }
    }
}

@Composable
private fun rememberBannerAdView(
    adUnitId: String,
    placement: String
): AdView? {
    val context = LocalContext.current
    val canRequestAds = AdsConsentManager.canRequestAds
    if (adUnitId.isBlank()) return null

    val adView = remember(adUnitId, placement) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            this.adUnitId = adUnitId
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    TimeBoxAnalytics.adLoadResult(placement, loaded = true)
                }

                override fun onAdImpression() {
                    TimeBoxAnalytics.adImpressionRecorded(
                        placement = placement,
                        adFormat = "banner"
                    )
                }

                override fun onAdClicked() {
                    TimeBoxAnalytics.adClicked(
                        placement = placement,
                        adFormat = "banner"
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    TimeBoxAnalytics.adLoadResult(
                        placement = placement,
                        loaded = false,
                        errorCode = error.code
                    )
                }
            }
            onPaidEventListener = OnPaidEventListener { adValue ->
                TimeBoxAnalytics.adRevenuePaid(
                    placement = placement,
                    adFormat = "banner",
                    valueMicros = adValue.valueMicros,
                    currencyCode = adValue.currencyCode,
                    precisionType = adValue.precisionType
                )
            }
        }
    }

    LaunchedEffect(canRequestAds, adView) {
        if (canRequestAds) {
            adView.loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    return if (canRequestAds) adView else null
}

@Composable
private fun BannerAdBar(adView: AdView) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NavBackground)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(NavDivider))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            contentAlignment = Alignment.Center
        ) {
            key(adView) {
                AndroidView(
                    factory = {
                        (adView.parent as? ViewGroup)?.removeView(adView)
                        adView
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                )
            }
        }
    }
}

private fun currentAppLanguage(context: android.content.Context): String =
    AppLanguage.appliedLanguageCode(context)

@Composable
private fun MigrationDialog(onMigrate: () -> Unit, onStartFresh: () -> Unit) {
    val cardBg = Color(0xFF1E1E1E)
    val accent = Color(0xFF8687E7)
    val textPrimary = Color.White
    val textMuted = Color(0xFF99A1AF)
    AlertDialog(
        onDismissRequest = {},
        containerColor = cardBg,
        title = {
            Text(
                stringResource(R.string.migration_title),
                style = TextStyle(color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Text(
                stringResource(R.string.migration_message),
                style = TextStyle(color = textMuted, fontSize = 14.sp, lineHeight = 21.sp)
            )
        },
        confirmButton = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent)
                    .clickable(onClick = onMigrate)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    stringResource(R.string.migration_confirm),
                    style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        },
        dismissButton = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.7.dp, Color(0xFF2A2A2A), RoundedCornerShape(10.dp))
                    .clickable(onClick = onStartFresh)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(stringResource(R.string.migration_start_fresh), style = TextStyle(color = textMuted, fontSize = 14.sp))
            }
        }
    )
}

@Composable
internal fun AppBottomBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    tutorialTargetRegistry: TutorialTargetRegistry? = null,
    tabs: List<AppTab> = AppTab.entries
) {
    Box(modifier = Modifier.fillMaxWidth().background(NavBackground)) {
        Box(modifier = Modifier.fillMaxWidth().background(NavBackground).navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp).background(NavBackground),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val tutorialTarget = when (tab) {
                        AppTab.TIMETABLE -> TutorialTarget.TIMETABLE_TAB
                        AppTab.HOME -> TutorialTarget.HOME_TAB
                        else -> null
                    }
                    BottomBarItem(
                        tab = tab,
                        selected = currentTab == tab,
                        modifier = Modifier.weight(1f),
                        tutorialTargetRegistry = tutorialTargetRegistry,
                        tutorialTarget = tutorialTarget,
                        onClick = { onTabSelected(tab) }
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(NavDivider).align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun BottomBarItem(
    tab: AppTab,
    selected: Boolean,
    modifier: Modifier = Modifier,
    tutorialTargetRegistry: TutorialTargetRegistry? = null,
    tutorialTarget: TutorialTarget? = null,
    onClick: () -> Unit
) {
    val color = if (selected) NavActive else NavInactive
    Box(
        modifier = modifier
            .heightIn(min = 78.dp)
            .testTag("app_tab_${tab.name.lowercase()}")
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .then(
                    if (tutorialTarget != null) {
                        Modifier.tutorialTarget(tutorialTargetRegistry, tutorialTarget)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabIcon(tab = tab, color = color)
                Text(
                    text = stringResource(tab.labelRes),
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        color = color,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

@Composable
private fun TabIcon(tab: AppTab, color: Color) {
    if (tab == AppTab.TIMETABLE) {
        TimetableTabIcon(color = color, modifier = Modifier.size(24.dp))
        return
    }

    val icon = when (tab) {
        AppTab.HOME -> Icons.Filled.Home
        AppTab.TODO -> Icons.AutoMirrored.Filled.FormatListBulleted
        AppTab.STATS -> Icons.Filled.BarChart
        AppTab.SETTINGS -> Icons.Filled.Settings
        AppTab.TIMETABLE -> error("Handled above")
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(tab.labelRes),
        tint = color,
        modifier = Modifier.size(24.dp)
    )
}

@Composable
private fun TimetableTabIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 2.05.dp.toPx()
        val iconScale = 1.06f
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        fun p(x: Float, y: Float): Offset {
            val cx = 12f + (x - 12f) * iconScale
            val cy = 12f + (y - 12f) * iconScale
            return Offset(cx * scaleX, cy * scaleY)
        }

        drawLine(color, p(4.8f, 6.7f), p(15.7f, 6.7f), stroke, StrokeCap.Round)
        drawLine(color, p(4.8f, 6.7f), p(4.8f, 16.9f), stroke, StrokeCap.Round)
        drawLine(color, p(4.8f, 16.9f), p(12.0f, 16.9f), stroke, StrokeCap.Round)
        drawLine(color, p(16.8f, 6.7f), p(16.8f, 11.0f), stroke, StrokeCap.Round)
        drawLine(color, p(5.3f, 10.2f), p(15.0f, 10.2f), stroke, StrokeCap.Round)

        drawLine(color, p(8.1f, 4.1f), p(8.1f, 7.7f), stroke, StrokeCap.Round)
        drawLine(color, p(13.7f, 4.1f), p(13.7f, 7.7f), stroke, StrokeCap.Round)

        val clockStroke = 2.05.dp.toPx()
        drawCircle(
            color = color,
            radius = 4.35f * iconScale * minOf(scaleX, scaleY),
            center = p(15.95f, 15.95f),
            style = Stroke(width = clockStroke)
        )
        drawLine(color, p(15.95f, 15.95f), p(15.95f, 13.45f), clockStroke, StrokeCap.Round)
        drawLine(color, p(15.95f, 15.95f), p(17.85f, 17.05f), clockStroke, StrokeCap.Round)
    }
}

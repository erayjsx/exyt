package app.exitplan.mobile.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.exitplan.mobile.WalletUiState
import app.exitplan.mobile.data.WalletSignIn
import app.exitplan.mobile.ui.sell.executeReviewedSale
import app.exitplan.mobile.push.ExitPlanMessaging
import app.exitplan.mobile.push.ExitPlanNotifications
import app.exitplan.mobile.ui.alerts.AlertsTabContent
import app.exitplan.mobile.ui.components.AnimatedAuraBackdrop
import app.exitplan.mobile.ui.components.AppBarIconButton
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExytToastHost
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.FullScreenStateView
import app.exitplan.mobile.ui.components.InAppBrowser
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.LocalToastController
import app.exitplan.mobile.ui.components.TabTopBar
import app.exitplan.mobile.ui.components.ToastController
import app.exitplan.mobile.ui.components.TokenBadge
import app.exitplan.mobile.ui.components.TopBar
import app.exitplan.mobile.ui.holdings.BackendUrlSheet
import app.exitplan.mobile.ui.holdings.HomeBottomBar
import app.exitplan.mobile.ui.holdings.HomeTab
import app.exitplan.mobile.ui.holdings.HomeTabContent
import app.exitplan.mobile.ui.holdings.HomeTopBar
import app.exitplan.mobile.ui.holdings.WalletAccountSheet
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.model.TriggerMode
import app.exitplan.mobile.ui.onboarding.OnboardingScreen
import app.exitplan.mobile.ui.onboarding.SessionRestoreSplash
import app.exitplan.mobile.ui.plan.PlanScreen
import app.exitplan.mobile.ui.profile.ProfileTabContent
import app.exitplan.mobile.ui.sell.SellExecutionState
import app.exitplan.mobile.ui.sell.SellScreen
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.token.TokenActionsSheet
import app.exitplan.mobile.ui.token.TokenScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ExitPlanDestinations {
    const val HOME = "home"
    const val TOKEN = "token/{mint}"
    const val PLAN = "plan/{mint}"
    const val SELL = "sell/{mint}?pct={pct}&reason={reason}"

    fun token(mint: String): String = "token/${Uri.encode(mint)}"
    fun plan(mint: String): String = "plan/${Uri.encode(mint)}"
    fun sell(mint: String, pct: Int = 25, reason: String? = null): String {
        val base = "sell/${Uri.encode(mint)}?pct=$pct"
        return if (!reason.isNullOrBlank()) "$base&reason=${Uri.encode(reason)}" else base
    }
}

sealed interface PendingDeepLink {
    val demo: Boolean
    data class Widget(override val demo: Boolean) : PendingDeepLink
    data class Alerts(override val demo: Boolean) : PendingDeepLink
    data class Sell(val mint: String, val pct: Int, val reason: String?, override val demo: Boolean = false) : PendingDeepLink
}

private enum class AppStage { Restoring, Onboarding, Main }

@Composable
fun ExitPlanApp(
    walletState: WalletUiState,
    onConnect: () -> Unit,
    onVerifyWallet: WalletSignIn,
    onSignTransaction: suspend (String) -> Result<String>,
    onDisconnect: () -> Unit,
    notificationsAllowed: Boolean = false,
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(true) },
    pendingDeepLink: PendingDeepLink? = null,
    onConsumeDeepLink: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
    portfolioViewModel: PortfolioViewModel = viewModel(),
) {
    val context = LocalContext.current
    val portfolio by portfolioViewModel.uiState.collectAsStateWithLifecycle()
    val fcmToken by ExitPlanMessaging.token.collectAsStateWithLifecycle()
    val toastController = remember { ToastController() }
    var showWalletSheet by rememberSaveable { mutableStateOf(false) }
    var showTokenActionsSheet by rememberSaveable { mutableStateOf(false) }
    var showServerSheet by rememberSaveable { mutableStateOf(false) }
    var browserUrl by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        portfolioViewModel.initBackendConfig(context)
    }

    LifecycleResumeEffect(portfolioViewModel) {
        portfolioViewModel.checkSession()
        portfolioViewModel.syncDevice()
        onPauseOrDispose { }
    }

    LaunchedEffect(walletState.isRestored, walletState.address) {
        if (walletState.isRestored) portfolioViewModel.onWalletChanged(walletState.address)
    }

    LaunchedEffect(walletState.isRestored, walletState.address) {
        val selected = app.exitplan.mobile.widget.ExitWidget.owner(context)
        if (walletState.isRestored && selected != null && selected != walletState.address) {
            app.exitplan.mobile.widget.ExitWidget.select(context, null)
        }
    }

    LaunchedEffect(walletState.message) {
        val msg = walletState.message?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val isSuccess = msg.startsWith("Signature:", ignoreCase = true)
        toastController.show(
            title = if (isSuccess) "Message signed" else "Wallet notice",
            subtitle = msg,
            tone = if (isSuccess) FeedbackTone.Success else FeedbackTone.Warning,
            icon = if (isSuccess) LineIcon.Check else LineIcon.Wallet,
        )
    }

    LaunchedEffect(portfolio.statusNotice) {
        val notice = portfolio.statusNotice?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        toastController.show(
            title = notice,
            tone = FeedbackTone.Warning,
            icon = LineIcon.Warning,
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ExitPlanDestinations.HOME
    val appStage = when {
        !walletState.isRestored -> AppStage.Restoring
        walletState.address == null && !portfolio.isDemoMode &&
            pendingDeepLink == null && currentRoute != ExitPlanDestinations.SELL -> AppStage.Onboarding
        else -> AppStage.Main
    }

    val positions = portfolio.positions
    val alerts = portfolio.alerts
    val plans = portfolio.plans
    val liveWallet = walletState.address?.takeUnless { portfolio.isDemoMode }
    val hasLiveArmedPlan = liveWallet != null && portfolio.positionsOwner == liveWallet && plans.values.any { it.armed }
    LaunchedEffect(liveWallet, fcmToken, notificationsAllowed, hasLiveArmedPlan, portfolio.verified, portfolio.backendUrl) {
        val token = fcmToken
        if (notificationsAllowed && hasLiveArmedPlan && token != null) {
            portfolioViewModel.api.refreshDeviceRegistration(liveWallet, token)
        }
    }
    val hasSgt = portfolio.hasSgt
    val armedPlansCount = remember(plans) { plans.values.count { it.armed } }
    val hasCriticalAlert = remember(alerts) { alerts.any { it.severity == AlertSeverity.Critical } }
    val hasPortfolioLoadError = portfolio.backendOnline == false && !portfolio.isDemoMode &&
        (portfolio.lastUpdatedMs == null || positions.isEmpty())

    val tabPager = rememberPagerState { HomeTab.entries.size }
    val tabScope = rememberCoroutineScope()
    val currentTab = if (currentRoute == ExitPlanDestinations.HOME) HomeTab.entries[tabPager.currentPage] else null
    val currentMint = backStackEntry?.arguments?.getString("mint")
    val currentPosition = remember(positions, currentMint) {
        positions.firstOrNull { it.mint == currentMint }
    }

    val openWallet = { showWalletSheet = true }

    fun navigateToTab(tab: HomeTab) {
        tabScope.launch {
            tabPager.animateScrollToPage(tab.ordinal)
        }
    }

    BackHandler(enabled = appStage == AppStage.Main && currentTab != null && currentTab != HomeTab.Home) {
        navigateToTab(HomeTab.Home)
    }

    LaunchedEffect(pendingDeepLink, appStage) {
        if (pendingDeepLink != null && appStage == AppStage.Main) {
            val switched = pendingDeepLink.demo != portfolio.isDemoMode
            if (switched) {
                if (pendingDeepLink.demo) portfolioViewModel.enterDemoMode()
                else portfolioViewModel.exitDemoMode(walletState.address)
            }
            when (pendingDeepLink) {
                is PendingDeepLink.Widget -> {
                    navController.popBackStack(ExitPlanDestinations.HOME, inclusive = false)
                    tabPager.scrollToPage(HomeTab.Home.ordinal)
                }
                is PendingDeepLink.Alerts -> {
                    navController.popBackStack(ExitPlanDestinations.HOME, inclusive = false)
                    tabPager.scrollToPage(HomeTab.Alerts.ordinal)
                }
                is PendingDeepLink.Sell -> {
                    navController.navigate(
                        ExitPlanDestinations.sell(pendingDeepLink.mint, pendingDeepLink.pct, pendingDeepLink.reason),
                    ) {
                        launchSingleTop = true
                    }
                }
            }
            // Switching already refreshes. Preserve local simulated alerts when opening their tab.
            if (!switched && !(pendingDeepLink is PendingDeepLink.Alerts && pendingDeepLink.demo)) {
                portfolioViewModel.refresh(walletState.address)
            }
            onConsumeDeepLink()
        }
    }

    CompositionLocalProvider(LocalToastController provides toastController) {
    Box(Modifier.fillMaxSize()) {
    Crossfade(
        targetState = appStage,
        animationSpec = tween(220),
        label = "app_stage",
    ) { stage ->
        when (stage) {
            AppStage.Restoring -> {
                SessionRestoreSplash()
            }

            AppStage.Onboarding -> {
                OnboardingScreen(
                    walletState = walletState,
                    onConnectWallet = onConnect,
                    onExploreDemo = { portfolioViewModel.enterDemoMode() },
                )
            }

            AppStage.Main -> {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = ExitPlanColors.TextPrimary,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) { innerPadding ->
        val backdropLayer = rememberGraphicsLayer()
        var backdropOriginInRoot by remember { mutableStateOf(Offset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = ExitPlanDestinations.HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        backdropOriginInRoot = coords.positionInRoot()
                    }
                    .drawWithContent {
                        if (currentTab != null) {
                            backdropLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(backdropLayer)
                        } else {
                            drawContent()
                        }
                    },
                enterTransition = {
                    slideInHorizontally(animationSpec = tween(240)) { it } + fadeIn(tween(200))
                },
                exitTransition = {
                    slideOutHorizontally(animationSpec = tween(240)) { -it / 4 } + fadeOut(tween(180))
                },
                popEnterTransition = {
                    slideInHorizontally(animationSpec = tween(240)) { -it / 4 } + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutHorizontally(animationSpec = tween(240)) { it } + fadeOut(tween(180))
                },
            ) {
            composable(route = ExitPlanDestinations.HOME) {
                HorizontalPager(
                    state = tabPager,
                    modifier = Modifier.fillMaxSize(),
                    key = { page -> HomeTab.entries[page].route },
                ) { page ->
                    val tab = HomeTab.entries[page]
                    Box(Modifier.fillMaxSize().clipToBounds()) {
                        if (tab == HomeTab.Home) {
                            AnimatedAuraBackdrop(
                                modifier = Modifier.fillMaxSize(),
                                intensity = 0.36f,
                                horizonBias = -0.10f,
                            )
                        }
                        Column(Modifier.fillMaxSize()) {
                            if (tab == HomeTab.Home) {
                                HomeTopBar(
                                    walletState = walletState,
                                    isDemoMode = portfolio.isDemoMode,
                                    skrDomain = portfolio.skrDomain,
                                    onWalletClick = openWallet,
                                )
                            } else {
                                TabTopBar(title = tab.label)
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when (tab) {
                                    HomeTab.Home -> {
                                        HomeTabContent(
                                            walletState = walletState,
                                            positions = positions,
                                            plans = plans,
                                            latestAlert = alerts.firstOrNull(),
                                            isSampleData = portfolio.isSampleData,
                                            eligibleCount = portfolio.eligibleCount,
                                            isStale = portfolio.isStale,
                                            statusNotice = portfolio.statusNotice,
                                            isInitialLoading = portfolio.isInitialLoading,
                                            hasPortfolioLoadError = hasPortfolioLoadError,
                                            lastUpdatedMs = portfolio.lastUpdatedMs,
                                            isRefreshing = portfolio.isRefreshing,
                                            onRefresh = { portfolioViewModel.refresh(walletState.address) },
                                            onTryDemoWallet = { portfolioViewModel.enterDemoMode() },
                                            onOpenToken = { mint -> navController.navigate(ExitPlanDestinations.token(mint)) },
                                            onOpenPlan = { mint -> navController.navigate(ExitPlanDestinations.plan(mint)) },
                                            onOpenSell = { mint, pct, reason ->
                                                navController.navigate(ExitPlanDestinations.sell(mint, pct, reason))
                                            },
                                        )
                                    }

                                    HomeTab.Alerts -> {
                                        AlertsTabContent(
                                            alerts = alerts,
                                            locked = liveWallet != null && !portfolio.verified,
                                            onOpenToken = { mint -> navController.navigate(ExitPlanDestinations.token(mint)) },
                                            onQuickSell = { alert ->
                                                navController.navigate(
                                                    ExitPlanDestinations.sell(alert.mint, alert.suggestedSellPct, alert.title),
                                                )
                                            },
                                        )
                                    }

                                    HomeTab.Profile -> {
                                        val latestAlert = alerts.firstOrNull()
                                        val demoAlert = latestAlert ?: SampleExitPlanData.alerts.first()
                                        val scope = rememberCoroutineScope()
                                        var pushNotice by remember(liveWallet, fcmToken, portfolio.backendUrl) { mutableStateOf<String?>(null) }
                                        var registeringPush by remember { mutableStateOf(false) }
                                        ProfileTabContent(
                                            walletState = walletState,
                                            isDemoMode = portfolio.isDemoMode,
                                            hasSgt = hasSgt,
                                            skrDomain = portfolio.skrDomain,
                                            skrBalance = portfolio.skrBalance,
                                            hasUnlimitedPlans = portfolio.hasUnlimitedPlans,
                                            armedPlansCount = armedPlansCount,
                                            maxPlansFree = portfolio.maxPlansFree,
                                            minSkrForPro = portfolio.minSkrForPro,
                                            backendUrl = portfolio.backendUrl,
                                            backendOnline = portfolio.backendOnline,
                                            onOpenWallet = openWallet,
                                            onOpenServerSheet = { showServerSheet = true },
                                            verified = portfolio.verified,
                                            onSignMessage = {
                                                liveWallet?.let { owner ->
                                                    scope.launch {
                                                        try {
                                                            portfolioViewModel.verifyOwnership(owner, onVerifyWallet)
                                                            toastController.show("Wallet verified", subtitle = "Private plans and alerts unlocked", tone = FeedbackTone.Success, icon = LineIcon.Check)
                                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            toastController.show("Verification failed", subtitle = e.message, tone = FeedbackTone.Error, icon = LineIcon.Warning)
                                                        }
                                                    }
                                                }
                                            },
                                            onDisconnect = onDisconnect,
                                            pushNotice = pushNotice,
                                            onRegisterPush = liveWallet?.let { owner ->
                                                {
                                                    if (!registeringPush) {
                                                        registeringPush = true
                                                        onRequestNotificationPermission { granted ->
                                                            val token = fcmToken
                                                            when {
                                                                !granted -> {
                                                                    pushNotice = "Allow notifications in Android Settings."
                                                                    toastController.show(
                                                                        title = "Notifications disabled",
                                                                        subtitle = "Allow notifications in Android Settings.",
                                                                        tone = FeedbackTone.Warning,
                                                                    )
                                                                    registeringPush = false
                                                                }
                                                                token == null -> {
                                                                    ExitPlanMessaging.refreshToken(context)
                                                                    pushNotice = "Couldn’t get a notification token. Try again."
                                                                    toastController.show(
                                                                        title = "Couldn’t get notification token",
                                                                        subtitle = "Please try again in a moment.",
                                                                        tone = FeedbackTone.Error,
                                                                    )
                                                                    registeringPush = false
                                                                }
                                                                else -> scope.launch {
                                                                    try {
                                                                        val result = portfolioViewModel.api.registerDevice(owner, token, onVerifyWallet)
                                                                        pushNotice = result.fold(
                                                                            onSuccess = {
                                                                                toastController.show(
                                                                                    title = "Push alerts enabled",
                                                                                    subtitle = "This device will receive lock-screen plan alerts.",
                                                                                    tone = FeedbackTone.Success,
                                                                                )
                                                                                "This device is registered for alerts."
                                                                            },
                                                                            onFailure = {
                                                                                val err = it.message ?: "Couldn’t register this device."
                                                                                toastController.show(
                                                                                    title = "Push registration failed",
                                                                                    subtitle = err,
                                                                                    tone = FeedbackTone.Error,
                                                                                )
                                                                                err
                                                                            },
                                                                        )
                                                                    } finally {
                                                                        registeringPush = false
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onSendTestNotification = {
                                                onRequestNotificationPermission { granted ->
                                                    val deviceToken = fcmToken
                                                    if (!granted || deviceToken == null) {
                                                        ExitPlanMessaging.refreshToken(context)
                                                        toastController.show(
                                                            title = if (granted) "Device is registering. Try again shortly." else "Allow notifications to test delivery",
                                                            tone = FeedbackTone.Warning,
                                                        )
                                                    } else scope.launch {
                                                        try {
                                                            portfolioViewModel.api.sendPreview(deviceToken)
                                                            toastController.show("Test accepted by Firebase", subtitle = "Check your notifications.", tone = FeedbackTone.Success)
                                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            toastController.show("Test unavailable", subtitle = e.message, tone = FeedbackTone.Error)
                                                        }
                                                    }
                                                }
                                            },
                                            onSimulateAlert = {
                                                navController.navigate(
                                                    ExitPlanDestinations.sell(demoAlert.mint, demoAlert.suggestedSellPct, demoAlert.title),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            composable(
                route = ExitPlanDestinations.TOKEN,
                arguments = listOf(navArgument("mint") { type = NavType.StringType }),
            ) { entry ->
                val mint = entry.arguments?.getString("mint") ?: return@composable
                LaunchedEffect(mint, walletState.address, portfolio.isDemoMode) {
                    portfolioViewModel.loadTokenDetail(mint, walletState.address)
                }
                val position = positions.firstOrNull { it.mint == mint } ?: run {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                    return@composable
                }
                TokenPage(
                    position = position,
                    title = position.symbol,
                    subtitle = if (portfolio.isDemoMode) "Demo balance · ${position.name}" else position.name,
                    badgeSize = 28.dp,
                    trailing = {
                        AppBarIconButton(
                            icon = LineIcon.More,
                            contentDescription = "More token actions",
                            onClick = { showTokenActionsSheet = true },
                        )
                    },
                    onBack = { navController.popBackStack() },
                ) {
                    TokenScreen(
                        position = position,
                        plan = plans[position.mint],
                        onOpenPlan = { navController.navigate(ExitPlanDestinations.plan(position.mint)) },
                        onSell = { pct -> navController.navigate(ExitPlanDestinations.sell(position.mint, pct)) },
                    )
                }
            }

            composable(
                route = ExitPlanDestinations.PLAN,
                arguments = listOf(navArgument("mint") { type = NavType.StringType }),
            ) { entry ->
                val mint = entry.arguments?.getString("mint") ?: return@composable
                LaunchedEffect(mint, walletState.address, portfolio.isDemoMode) {
                    portfolioViewModel.loadTokenDetail(mint, walletState.address)
                }
                val position = positions.firstOrNull { it.mint == mint } ?: run {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                    return@composable
                }
                val scope = rememberCoroutineScope()
                var isWriting by remember { mutableStateOf(false) }
                var writeError by remember { mutableStateOf<String?>(null) }

                fun submitPlanChange(
                    successTitle: String,
                    notify: Boolean,
                    openSell: Boolean = true,
                    action: suspend () -> Result<ExitAlert?>,
                ) {
                    if (isWriting) return
                    isWriting = true
                    writeError = null
                    scope.launch {
                        try {
                            action().onSuccess { demoAlert ->
                                toastController.show(
                                    title = successTitle,
                                    tone = FeedbackTone.Success,
                                )
                                if (notify) {
                                    onRequestNotificationPermission { granted ->
                                        if (granted && demoAlert != null) {
                                            ExitPlanNotifications.showAlertNotification(
                                                context = context,
                                                mint = demoAlert.mint,
                                                symbol = demoAlert.symbol,
                                                pct = demoAlert.suggestedSellPct,
                                                title = demoAlert.title,
                                                detail = demoAlert.detail,
                                                openSell = openSell,
                                                demo = true,
                                            )
                                        }
                                    }
                                }
                                navController.popBackStack()
                            }.onFailure { error ->
                                val msg = error.message ?: "Could not update the plan. Try again."
                                writeError = msg
                                toastController.show(
                                    title = "Couldn’t update plan",
                                    subtitle = msg,
                                    tone = FeedbackTone.Error,
                                )
                            }
                        } finally {
                            isWriting = false
                        }
                    }
                }

                TokenPage(
                    position = position,
                    title = "Exit plan · ${position.symbol}",
                    subtitle = if (portfolio.isDemoMode) "Demo · local preview only" else "Checked every 5 min · 1h cooldown",
                    onBack = { navController.popBackStack() },
                ) {
                    if (!portfolio.isDemoMode && !portfolio.verified) {
                        FullScreenStateView(
                            title = "Unlock your plans",
                            message = writeError ?: "Verify ownership to load private plans. This message cannot authorize a sale.",
                            icon = LineIcon.Wallet,
                            tone = FeedbackTone.Info,
                            isLoading = isWriting || portfolio.isRefreshing,
                            primaryLabel = "Verify wallet",
                            onPrimaryClick = {
                                if (!isWriting && !portfolio.isRefreshing && liveWallet != null) {
                                    isWriting = true
                                    scope.launch {
                                        try {
                                            portfolioViewModel.verifyOwnership(liveWallet, onVerifyWallet)
                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            writeError = e.message
                                        } finally {
                                            isWriting = false
                                        }
                                    }
                                }
                            },
                        )
                    } else PlanScreen(
                        position = position,
                        existingPlan = plans[position.mint],
                        isDemo = portfolio.isDemoMode,
                        isWriting = isWriting,
                        writeError = writeError,
                        hasUnlimitedPlans = portfolio.hasUnlimitedPlans,
                        armedPlansCount = armedPlansCount,
                        maxPlansFree = portfolio.maxPlansFree,
                        minSkrForPro = portfolio.minSkrForPro,
                        onSave = { updated ->
                            val toastTitle = if (updated.armed) {
                                "Exit plan armed for ${position.symbol}"
                            } else {
                                "${position.symbol} exit plan paused"
                            }
                            submitPlanChange(
                                successTitle = toastTitle,
                                notify = updated.armed,
                                openSell = updated.triggerMode == TriggerMode.AlertAndSell,
                            ) {
                                portfolioViewModel.savePlan(
                                    owner = walletState.address,
                                    plan = updated,
                                    entryPriceUsd = position.coinGeckoPriceUsd,
                                    signIn = onVerifyWallet,
                                    fcmToken = fcmToken.takeIf { updated.armed && notificationsAllowed },
                                )
                            }
                        },
                        onDelete = {
                            submitPlanChange(
                                successTitle = "${position.symbol} exit plan removed",
                                notify = false,
                            ) {
                                portfolioViewModel.deletePlan(walletState.address, position.mint, onVerifyWallet)
                                    .map { null }
                            }
                        },
                    )
                }
            }

            composable(
                route = ExitPlanDestinations.SELL,
                arguments = listOf(
                    navArgument("mint") { type = NavType.StringType },
                    navArgument("pct") {
                        type = NavType.IntType
                        defaultValue = 25
                    },
                    navArgument("reason") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val mint = entry.arguments?.getString("mint")
                val pct = entry.arguments?.getInt("pct") ?: 25
                val reason = entry.arguments?.getString("reason")
                val isCheckingBalance = portfolio.isInitialLoading || portfolio.isRefreshing
                val hasLiveBalance = liveWallet != null && portfolio.positionsOwner == liveWallet && portfolio.backendOnline == true
                var completedDemoPosition by remember(mint, portfolio.isDemoMode) { mutableStateOf<TokenPosition?>(null) }
                val position = completedDemoPosition ?: positions.firstOrNull {
                    it.mint == mint && (portfolio.isDemoMode || hasLiveBalance) && it.balanceTokens > 0
                }
                val needsSaleQuotes = position != null && position.ladder.size < 4
                var saleQuotesRequested by remember(mint, liveWallet, portfolio.isDemoMode) { mutableStateOf(false) }
                LaunchedEffect(mint, liveWallet, portfolio.isDemoMode, needsSaleQuotes) {
                    if (mint != null && needsSaleQuotes) {
                        saleQuotesRequested = true
                        portfolioViewModel.loadTokenDetail(mint, liveWallet)
                    }
                }
                val isCheckingSaleQuotes = needsSaleQuotes && (!saleQuotesRequested || portfolio.isLoadingDetail)
                if (needsSaleQuotes) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(title = "Sell ${position.symbol}", onBack = { navController.popBackStack() })
                        FullScreenStateView(
                            title = if (isCheckingSaleQuotes) "Loading sale quotes" else "Quote unavailable",
                            message = if (isCheckingSaleQuotes) {
                                "Fetching live exit slices for ${position.symbol}."
                            } else {
                                "Couldn’t fetch live exit prices for this token right now."
                            },
                            icon = if (isCheckingSaleQuotes) LineIcon.Refresh else LineIcon.Warning,
                            tone = if (isCheckingSaleQuotes) FeedbackTone.Info else FeedbackTone.Error,
                            isLoading = isCheckingSaleQuotes,
                            primaryLabel = if (!isCheckingSaleQuotes && mint != null) "Try again" else null,
                            onPrimaryClick = if (!isCheckingSaleQuotes && mint != null) {
                                { portfolioViewModel.loadTokenDetail(mint, liveWallet) }
                            } else {
                                null
                            },
                            secondaryLabel = if (!isCheckingSaleQuotes) "Go back" else null,
                            onSecondaryClick = if (!isCheckingSaleQuotes) {
                                { navController.popBackStack() }
                            } else {
                                null
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    return@composable
                }
                if (position == null || (isCheckingBalance && !portfolio.isDemoMode)) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(title = "Sell", onBack = { navController.popBackStack() })
                        FullScreenStateView(
                            title = when {
                                isCheckingBalance -> "Checking balance"
                                liveWallet == null && !portfolio.isDemoMode -> "Wallet required"
                                portfolio.backendOnline == false -> "Balance unavailable"
                                else -> "Token unavailable"
                            },
                            message = when {
                                isCheckingBalance -> "Syncing your token balances on Solana mainnet."
                                liveWallet == null && !portfolio.isDemoMode -> "Connect your Seeker wallet to inspect your balance and sell."
                                portfolio.backendOnline == false -> "We couldn’t reach the server to verify your balance."
                                else -> "This token wasn’t found in your active portfolio."
                            },
                            icon = when {
                                isCheckingBalance -> LineIcon.Refresh
                                portfolio.backendOnline == false -> LineIcon.Warning
                                else -> LineIcon.Wallet
                            },
                            tone = when {
                                isCheckingBalance -> FeedbackTone.Info
                                portfolio.backendOnline == false -> FeedbackTone.Error
                                else -> FeedbackTone.Warning
                            },
                            isLoading = isCheckingBalance,
                            primaryLabel = when {
                                isCheckingBalance || portfolio.isDemoMode -> null
                                liveWallet == null -> "Connect Seeker wallet"
                                portfolio.backendOnline == false -> "Try again"
                                else -> "Back to portfolio"
                            },
                            onPrimaryClick = when {
                                isCheckingBalance || portfolio.isDemoMode -> null
                                liveWallet == null -> onConnect
                                portfolio.backendOnline == false -> { { portfolioViewModel.refresh(liveWallet) } }
                                else -> { { navController.popBackStack(); Unit } }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    return@composable
                }
                TokenPage(
                    position = position,
                    title = "Sell ${position.symbol}",
                    subtitle = "Output USDC · Live swap quote",
                    onBack = { navController.popBackStack() },
                ) {
                    SellScreen(
                        position = position,
                        initialPct = pct,
                        triggerReason = reason,
                        walletAddress = walletState.address,
                        isWalletRestored = walletState.isRestored,
                        isWalletBusy = walletState.isLoading,
                        isDemoMode = portfolio.isDemoMode,
                        skrDomain = portfolio.skrDomain,
                        onConnectWallet = onConnect,
                        onDone = {
                            navController.popBackStack()
                            if (!portfolio.isDemoMode) portfolioViewModel.refresh(liveWallet)
                            else if (positions.any { it.mint == position.mint }) portfolioViewModel.loadTokenDetail(position.mint, null, force = true)
                        },
                        isRefreshingQuote = portfolio.isLoadingDetail,
                        onRefreshQuote = { portfolioViewModel.loadTokenDetail(position.mint, liveWallet, force = true) },
                        onPrepareSale = { pct ->
                            portfolioViewModel.api.createOrder(
                                position.mint, position.rawAmountForPct(pct), checkNotNull(liveWallet),
                            )
                        },
                        onExecuteSell = { sellPct, order, onStep ->
                            if (portfolio.isDemoMode) {
                                onStep(SellExecutionState.FetchingOrder)
                                delay(450)
                                onStep(SellExecutionState.AwaitingSignature)
                                delay(650)
                                onStep(SellExecutionState.Executing)
                                delay(550)
                                if (!portfolioViewModel.applySimulatedDemoSell(position, sellPct)) {
                                    onStep(SellExecutionState.Failed("Demo balance changed", "Refresh the quote and try again."))
                                    return@SellScreen
                                }
                                completedDemoPosition = position
                                val proceeds = position.ladder.firstOrNull { it.pct == sellPct }?.proceedsUsdc
                                onStep(SellExecutionState.Confirmed(null, "simulated", proceeds))
                                return@SellScreen
                            }
                            if (order == null || !order.terms.matches(position.mint, position.rawAmountForPct(sellPct), liveWallet)) {
                                onStep(SellExecutionState.Failed("Order changed", "Review a new quote with the current wallet."))
                                return@SellScreen
                            }
                            executeReviewedSale(portfolioViewModel.api, order, onSignTransaction, onStep)
                        },
                    )
                }
            }
            }

            if (currentTab != null) {
                HomeBottomBar(
                    selected = HomeTab.entries[tabPager.targetPage],
                    showAlertDot = hasCriticalAlert,
                    onSelect = ::navigateToTab,
                    backdropLayer = backdropLayer,
                    backdropOriginInRoot = backdropOriginInRoot,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
    }
            }
        }
    }

    if (showWalletSheet && appStage == AppStage.Main) {
        WalletAccountSheet(
            address = walletState.address,
            isDemoMode = portfolio.isDemoMode,
            hasSgt = hasSgt,
            skrDomain = portfolio.skrDomain,
            isLoading = walletState.isLoading,
            onDismiss = { showWalletSheet = false },
            onConnect = onConnect,
            onSelectLiveWallet = {
                portfolioViewModel.exitDemoMode(walletState.address)
                toastController.show("Switched to Seeker Wallet", tone = FeedbackTone.Info, icon = LineIcon.Wallet)
            },
            onSelectDemoMode = {
                portfolioViewModel.enterDemoMode()
                toastController.show("Demo wallet active", subtitle = "Live quotes · simulated sells", tone = FeedbackTone.Info, icon = LineIcon.Eye)
            },
            onExitDemo = { portfolioViewModel.exitDemoMode(null) },
            onDisconnect = {
                onDisconnect()
                toastController.show("Wallet disconnected", tone = FeedbackTone.Info, icon = LineIcon.Wallet)
            },
        )
    }

    if (showTokenActionsSheet && currentPosition != null && currentRoute == ExitPlanDestinations.TOKEN) {
        TokenActionsSheet(
            position = currentPosition,
            onRefresh = { portfolioViewModel.loadTokenDetail(currentPosition.mint, walletState.address, force = true) },
            onOpenLink = { uri ->
                showTokenActionsSheet = false
                browserUrl = uri.toString()
            },
            onDismiss = { showTokenActionsSheet = false },
        )
    }

    browserUrl?.takeIf { currentRoute == ExitPlanDestinations.TOKEN }?.let { url ->
        InAppBrowser(url = url, onDismiss = { browserUrl = null })
    }

    if (showServerSheet) {
        BackendUrlSheet(
            currentUrl = portfolio.backendUrl,
            onTestAndSave = { url -> portfolioViewModel.testAndSaveBackendUrl(context, url) },
            onResetDefault = { portfolioViewModel.resetBackendUrl(context) },
            onDismiss = { showServerSheet = false },
        )
    }

    ExytToastHost(
        controller = toastController,
        modifier = Modifier.align(Alignment.TopCenter),
    )
    }
    }
}

@Composable
private fun TokenPage(
    position: TokenPosition,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    badgeSize: Dp = 26.dp,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            leading = {
                TokenBadge(
                    symbol = position.symbol,
                    mark = position.mark,
                    backgroundColor = position.markColor,
                    imageUrl = position.imageUrl,
                    size = badgeSize,
                )
            },
            trailing = trailing,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

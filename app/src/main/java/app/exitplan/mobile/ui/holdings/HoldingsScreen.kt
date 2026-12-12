package app.exitplan.mobile.ui.holdings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.WalletUiState
import app.exitplan.mobile.data.HealthStatus
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.ExytLogo
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.GlassTabItem
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.HapticStyle
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.LiquidGlassTabBar
import app.exitplan.mobile.ui.components.LocalToastController
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SheetListItem
import app.exitplan.mobile.ui.components.ShimmerBox
import app.exitplan.mobile.ui.components.SplitUsdAmount
import app.exitplan.mobile.ui.components.StatusBadge
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.TokenBadge
import app.exitplan.mobile.ui.components.exitCostColor
import app.exitplan.mobile.ui.components.formatExitCost
import app.exitplan.mobile.ui.components.formatLastUpdated
import app.exitplan.mobile.ui.components.formatUsd
import app.exitplan.mobile.ui.components.triggerHaptic
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanShapes
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import kotlinx.coroutines.launch

enum class HomeTab(val route: String, val label: String, val icon: LineIcon) {
    Home("home", "Home", LineIcon.Home),
    Alerts("alerts", "Alerts", LineIcon.Bell),
    Profile("profile", "Profile", LineIcon.Person),
}

@Composable
fun HomeTopBar(
    walletState: WalletUiState,
    isDemoMode: Boolean = false,
    skrDomain: String? = null,
    onWalletClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val address = walletState.address
    val isLiveConnected = address != null && !isDemoMode
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExytLogo(height = 24.dp, showName = false)

        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(CircleShape)
                .background(
                    if (isLiveConnected) {
                        ExitPlanColors.Surface.copy(alpha = 0.78f)
                    } else {
                        ExitPlanColors.SoftButtonBg.copy(alpha = 0.85f)
                    },
                )
                .semantics { contentDescription = if (isDemoMode) "Demo wallet" else "Seeker wallet" }
                .clickable(
                    enabled = !walletState.isLoading,
                    onClickLabel = "Switch wallet",
                    role = Role.Button,
                ) {
                    view.triggerHaptic(HapticStyle.Tap)
                    onWalletClick()
                }
                .padding(horizontal = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLiveConnected) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(ExitPlanColors.Green, CircleShape),
                )
            } else if (isDemoMode) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(ExitPlanColors.Primary, CircleShape),
                )
            }
            Glyph(
                icon = if (isDemoMode) LineIcon.Eye else LineIcon.Wallet,
                tint = if (isLiveConnected) ExitPlanColors.TextSecondary else ExitPlanColors.SoftButtonText,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = when {
                    walletState.isLoading -> "Working…"
                    isDemoMode -> "Demo"
                    !skrDomain.isNullOrBlank() -> skrDomain
                    address != null -> "${address.take(4)}…${address.takeLast(4)}"
                    else -> "Connect wallet"
                },
                color = if (isLiveConnected) ExitPlanColors.TextPrimary else ExitPlanColors.SoftButtonText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 136.dp),
            )
            Glyph(
                icon = LineIcon.ChevronDown,
                tint = if (isLiveConnected) ExitPlanColors.TextSecondary else ExitPlanColors.SoftButtonText,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

@Composable
fun HomeBottomBar(
    selected: HomeTab,
    showAlertDot: Boolean,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    backdropOriginInRoot: Offset = Offset.Zero,
) {
    val items = remember(showAlertDot) {
        HomeTab.entries.map { tab ->
            GlassTabItem(
                id = tab.route,
                label = tab.label,
                icon = tab.icon,
                showDot = tab == HomeTab.Alerts && showAlertDot,
            )
        }
    }
    LiquidGlassTabBar(
        items = items,
        selectedIndex = HomeTab.entries.indexOf(selected).coerceAtLeast(0),
        onSelectIndex = { index ->
            HomeTab.entries.getOrNull(index)?.let(onSelect)
        },
        modifier = modifier,
        backdropLayer = backdropLayer,
        backdropOriginInRoot = backdropOriginInRoot,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTabContent(
    walletState: WalletUiState,
    positions: List<TokenPosition>,
    plans: Map<String, ExitPlanConfig>,
    latestAlert: ExitAlert?,
    isSampleData: Boolean,
    eligibleCount: Int = positions.size,
    isStale: Boolean,
    statusNotice: String?,
    isInitialLoading: Boolean = false,
    hasPortfolioLoadError: Boolean = false,
    lastUpdatedMs: Long? = null,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onTryDemoWallet: () -> Unit,
    onOpenToken: (mint: String) -> Unit,
    onOpenPlan: (mint: String) -> Unit,
    onOpenSell: (mint: String, pct: Int, triggerReason: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val pullRefreshState = rememberPullToRefreshState()
    var showBalance by rememberSaveable { mutableStateOf(true) }
    var highestCostFirst by rememberSaveable { mutableStateOf(true) }

    val quoted = positions.filter { it.hasQuote }
    val totalCoinGeckoUsd = remember(positions) { quoted.sumOf { it.coinGeckoValueUsd } }
    val totalExitProceedsUsd = remember(positions) { quoted.sumOf { it.exitProceedsUsd } }
    val totalExitCostPct = remember(totalCoinGeckoUsd, totalExitProceedsUsd) {
        if (totalCoinGeckoUsd > 0) ((totalCoinGeckoUsd - totalExitProceedsUsd) / totalCoinGeckoUsd) * 100.0 else 0.0
    }
    val primaryToken = remember(positions) { quoted.maxByOrNull { it.exitCost100Pct } }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            view.triggerHaptic(HapticStyle.Tick)
            onRefresh()
        },
        state = pullRefreshState,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = ExitPlanColors.SurfaceElevated,
                color = ExitPlanColors.Primary,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, top = 4.dp, end = 18.dp, bottom = 112.dp),
        ) {
            if (!isInitialLoading && (positions.isEmpty() || hasPortfolioLoadError)) {
                Text(
                    text = "Exit estimate · ${quoted.size}/${maxOf(eligibleCount, positions.size)} quoted",
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                Text(
                    text = "—",
                    modifier = Modifier.padding(top = 2.dp),
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 40.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Bold,
                )
                TokenTable(
                    positions = emptyList(),
                    plans = emptyMap(),
                    highestCostFirst = highestCostFirst,
                    onSort = {},
                    showBalance = showBalance,
                    onTokenClick = onOpenToken,
                    modifier = Modifier.padding(top = 20.dp),
                    emptyContent = {
                        PortfolioStatusRow(
                            loadFailed = hasPortfolioLoadError,
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            onTryDemoWallet = onTryDemoWallet,
                        )
                    },
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.clickable(
                            onClickLabel = if (showBalance) "Hide balance" else "Show balance",
                            role = Role.Button,
                            onClick = { showBalance = !showBalance },
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Exit estimate · ${quoted.size}/${maxOf(eligibleCount, positions.size)} quoted",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        Glyph(
                            icon = if (showBalance) LineIcon.Eye else LineIcon.EyeOff,
                            tint = ExitPlanColors.TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    val updatedCaption = when {
                        isInitialLoading -> "Loading live quotes…"
                        lastUpdatedMs != null -> formatLastUpdated(lastUpdatedMs)
                        isSampleData -> "Offline sample"
                        else -> ""
                    }
                    if (updatedCaption.isNotEmpty()) {
                        Text(
                            text = updatedCaption,
                            color = ExitPlanColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }

                if (isInitialLoading) {
                    ShimmerBox(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .width(210.dp)
                            .height(42.dp),
                        shape = ExitPlanShapes.Card,
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .width(175.dp)
                            .height(16.dp),
                    )
                } else if (quoted.isEmpty()) {
                    Text("No available quotes", color = ExitPlanColors.TextSecondary)
                } else {
                    SplitUsdAmount(
                        amountUsd = totalExitProceedsUsd,
                        hidden = !showBalance,
                        modifier = Modifier.padding(top = 2.dp),
                    )

                    Text(
                        text = buildAnnotatedString {
                            append(if (showBalance) "CoinGecko value ${formatUsd(totalCoinGeckoUsd)}" else "CoinGecko value ••••")
                            append(" · exit cost ")
                            withStyle(SpanStyle(color = exitCostColor(totalExitCostPct), fontWeight = FontWeight.SemiBold)) {
                                append(formatExitCost(totalExitCostPct))
                                if (showBalance) append(" (${formatUsd((totalCoinGeckoUsd - totalExitProceedsUsd).coerceAtLeast(0.0))})")
                            }
                        },
                        modifier = Modifier.padding(top = 3.dp),
                        color = ExitPlanColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }

                Row(
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExitPlanButton(
                        label = "Sell",
                        icon = LineIcon.ArrowUp,
                        variant = ExitPlanButtonVariant.Primary,
                        enabled = primaryToken != null,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            primaryToken?.let { token ->
                                val pct = plans[token.mint]?.defaultSellPct ?: 25
                                onOpenSell(token.mint, pct, latestAlert?.takeIf { it.mint == token.mint }?.title)
                            }
                        },
                    )
                    ExitPlanButton(
                        label = "Plan",
                        icon = LineIcon.Plus,
                        variant = ExitPlanButtonVariant.Secondary,
                        enabled = positions.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val target = positions.firstOrNull { plans[it.mint]?.armed != true } ?: primaryToken
                            target?.let { onOpenPlan(it.mint) }
                        },
                    )
                }

                if (isStale) {
                    Row(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth()
                            .clip(ExitPlanShapes.Card)
                            .background(ExitPlanColors.Surface)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(
                            text = "Cached",
                            tint = ExitPlanColors.Orange,
                            background = ExitPlanColors.OrangeSoftBg,
                        )
                        Text(
                            text = "Showing last cached CoinGecko data",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }

                if (isInitialLoading) {
                    SurfaceCard(modifier = Modifier.padding(top = 20.dp)) {
                        repeat(4) { idx ->
                            if (idx > 0) HorizontalDivider(color = ExitPlanColors.Divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShimmerBox(modifier = Modifier.size(30.dp), shape = CircleShape)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ShimmerBox(modifier = Modifier.width(64.dp).height(14.dp))
                                        ShimmerBox(modifier = Modifier.width(88.dp).height(10.dp))
                                    }
                                }
                                ShimmerBox(modifier = Modifier.width(46.dp).height(14.dp))
                                ShimmerBox(modifier = Modifier.width(68.dp).height(14.dp))
                            }
                        }
                    }
                } else {
                    TokenTable(
                        positions = positions,
                        plans = plans,
                        highestCostFirst = highestCostFirst,
                        onSort = { highestCostFirst = it },
                        showBalance = showBalance,
                        onTokenClick = onOpenToken,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }

                if (latestAlert != null) {
                    LiquidityAlertBanner(
                        alert = latestAlert,
                        onReview = { onOpenToken(latestAlert.mint) },
                        onQuickSell = {
                            onOpenSell(latestAlert.mint, latestAlert.suggestedSellPct, latestAlert.title)
                        },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }

            ContentPoweredByFooter(Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun PortfolioStatusRow(
    loadFailed: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onTryDemoWallet: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when {
                isRefreshing -> "Checking your wallet…"
                loadFailed -> "Couldn’t load tokens"
                else -> "No tokens in this wallet"
            },
            modifier = Modifier.weight(1f),
            color = ExitPlanColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        ExitPlanButton(
            label = if (loadFailed) "Retry" else "Explore demo",
            enabled = !isRefreshing,
            onClick = if (loadFailed) onRefresh else onTryDemoWallet,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletAccountSheet(
    address: String?,
    isDemoMode: Boolean,
    hasSgt: Boolean,
    skrDomain: String? = null,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConnect: () -> Unit,
    onSelectLiveWallet: () -> Unit,
    onSelectDemoMode: () -> Unit,
    onExitDemo: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val toast = LocalToastController.current
    var copied by remember(address) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExitPlanColors.Surface,
        contentColor = ExitPlanColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ExitPlanColors.Divider) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = "Wallets",
                color = ExitPlanColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
            HorizontalDivider(color = ExitPlanColors.Divider.copy(alpha = 0.75f))

            if (address != null) {
                val liveSkr = skrDomain?.takeUnless { isDemoMode }
                val shortAddr = "${address.take(6)}…${address.takeLast(6)}"
                SheetListItem(
                    icon = LineIcon.Wallet,
                    iconTint = if (!isDemoMode) ExitPlanColors.Green else ExitPlanColors.TextSecondary,
                    title = liveSkr ?: if (hasSgt) "Seeker Wallet · Genesis" else "Seeker Wallet",
                    subtitle = if (liveSkr != null && hasSgt) "$shortAddr · Genesis" else shortAddr,
                    hapticStyle = HapticStyle.Tick,
                    trailing = if (!isDemoMode) {
                        {
                            Glyph(LineIcon.Check, ExitPlanColors.Green, Modifier.size(18.dp))
                        }
                    } else {
                        null
                    },
                    onClick = {
                        if (isDemoMode) {
                            onSelectLiveWallet()
                        }
                        onDismiss()
                    },
                )
            } else {
                SheetListItem(
                    icon = LineIcon.Wallet,
                    iconTint = ExitPlanColors.SoftButtonText,
                    title = if (isLoading) "Connecting Seeker Wallet…" else "Connect Seeker Wallet",
                    subtitle = "Sign swaps & arm live alerts",
                    onClick = {
                        onDismiss()
                        onConnect()
                    },
                )
            }

            SheetListItem(
                icon = LineIcon.Eye,
                iconTint = if (isDemoMode) ExitPlanColors.SoftButtonText else ExitPlanColors.TextSecondary,
                title = "Demo wallet",
                subtitle = "demo.skr · Live quotes · read-only",
                showDivider = false,
                hapticStyle = HapticStyle.Tick,
                trailing = if (isDemoMode) {
                    {
                        Glyph(LineIcon.Check, ExitPlanColors.SoftButtonText, Modifier.size(18.dp))
                    }
                } else {
                    null
                },
                onClick = {
                    if (!isDemoMode) {
                        onSelectDemoMode()
                    }
                    onDismiss()
                },
            )

            if (address != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExitPlanButton(
                        label = if (copied) "Copied" else "Copy address",
                        icon = LineIcon.Copy,
                        variant = ExitPlanButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Solana address", address))
                            copied = true
                            toast.show("Wallet address copied", tone = FeedbackTone.Success)
                        },
                    )
                    ExitPlanButton(
                        label = "Disconnect",
                        variant = ExitPlanButtonVariant.Destructive,
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onDisconnect()
                        },
                    )
                }
            } else if (isDemoMode) {
                ExitPlanButton(
                    label = "Exit demo",
                    variant = ExitPlanButtonVariant.Secondary,
                    fullWidth = true,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                    onClick = {
                        onDismiss()
                        onExitDemo()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackendUrlSheet(
    currentUrl: String,
    onTestAndSave: suspend (String) -> Result<HealthStatus>,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    var testing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf<Boolean?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExitPlanColors.Surface,
        contentColor = ExitPlanColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ExitPlanColors.Divider) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Backend API URL",
                color = ExitPlanColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Use http://10.0.2.2:3000 on emulator, your Mac LAN IP (e.g. http://192.168.1.20:3000) on Seeker Wi-Fi, or your deployed HTTPS URL.",
                color = ExitPlanColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )

            TextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    statusText = null
                    statusOk = null
                },
                singleLine = true,
                shape = ExitPlanShapes.Card,
                placeholder = { Text("https://exyt-api.erayjs.workers.dev", color = ExitPlanColors.TextMuted) },
                colors = TextFieldDefaults.colors(
                    focusedTextColor = ExitPlanColors.TextPrimary,
                    unfocusedTextColor = ExitPlanColors.TextPrimary,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = ExitPlanColors.Background,
                    unfocusedContainerColor = ExitPlanColors.Background,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            statusText?.let { msg ->
                Text(
                    text = msg,
                    color = if (statusOk == true) ExitPlanColors.Green else ExitPlanColors.Red,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExitPlanButton(
                    label = "Reset",
                    variant = ExitPlanButtonVariant.Secondary,
                    enabled = !testing,
                    modifier = Modifier.weight(0.75f),
                    onClick = {
                        onResetDefault()
                        onDismiss()
                    },
                )
                ExitPlanButton(
                    label = if (testing) "Testing…" else "Test & Save",
                    variant = ExitPlanButtonVariant.Primary,
                    enabled = !testing && urlInput.isNotBlank(),
                    modifier = Modifier.weight(1.25f),
                    onClick = {
                        scope.launch {
                            testing = true
                            statusText = null
                            onTestAndSave(urlInput)
                                .onSuccess { health ->
                                    statusOk = true
                                    statusText = "Connected · CoinGecko ${health.coingeckoPlan}"
                                    onDismiss()
                                }
                                .onFailure { err ->
                                    statusOk = false
                                    statusText = "Couldn't reach server (${err.message ?: "connection failed"})"
                                }
                            testing = false
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TokenTable(
    positions: List<TokenPosition>,
    plans: Map<String, ExitPlanConfig>,
    highestCostFirst: Boolean,
    onSort: (Boolean) -> Unit,
    showBalance: Boolean,
    onTokenClick: (mint: String) -> Unit,
    modifier: Modifier = Modifier,
    emptyContent: (@Composable () -> Unit)? = null,
) {
    var sortSheetOpen by remember { mutableStateOf(false) }
    val sorted = remember(positions, highestCostFirst) {
        if (highestCostFirst) positions.sortedByDescending { it.exitCost100Pct }
        else positions.sortedBy { it.exitCost100Pct }
    }

    Column(modifier) {
        SectionLabel("Your tokens") {
            if (positions.isNotEmpty()) {
                Row(
                    modifier = Modifier.clickable(role = Role.Button) { sortSheetOpen = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (highestCostFirst) "Highest exit cost" else "Lowest exit cost",
                        color = ExitPlanColors.SoftButtonText,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Glyph(LineIcon.ChevronDown, ExitPlanColors.SoftButtonText, Modifier.size(10.dp))
                }
            }
        }

        SurfaceCard(modifier = Modifier.padding(top = 12.dp)) {
            TableRow(minHeight = 36) {
                Text("Token", Modifier.weight(1.35f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp)
                Text("Sell all cost", Modifier.weight(0.95f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                Text("You’d get", Modifier.weight(1f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.End)
            }
            if (positions.isEmpty() && emptyContent != null) {
                HorizontalDivider(color = ExitPlanColors.Divider)
                emptyContent()
            }
            sorted.forEach { token ->
                val plan = plans[token.mint]
                val statusLabel: String
                val statusColor = when {
                    token.hasActiveAlert -> {
                        statusLabel = "Alert"
                        ExitPlanColors.Red
                    }
                    plan?.armed == true -> {
                        statusLabel = "Plan armed"
                        ExitPlanColors.Green
                    }
                    else -> {
                        statusLabel = "Add plan"
                        ExitPlanColors.SoftButtonText
                    }
                }

                HorizontalDivider(color = ExitPlanColors.Divider)
                TableRow(
                    minHeight = 56,
                    modifier = Modifier.clickable(role = Role.Button) { onTokenClick(token.mint) },
                ) {
                    Row(
                        modifier = Modifier.weight(1.35f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TokenBadge(
                            symbol = token.symbol,
                            mark = token.mark,
                            backgroundColor = token.markColor,
                            imageUrl = token.imageUrl,
                            size = 30.dp,
                        )
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = token.symbol,
                                    color = ExitPlanColors.TextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (token.security.isRisky) {
                                    StatusBadge(
                                        text = "Risky",
                                        tint = ExitPlanColors.Red,
                                        background = ExitPlanColors.RedSoftBg,
                                    )
                                }
                            }
                            Text(
                                text = statusLabel,
                                color = statusColor,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                    Text(
                        text = if (token.hasQuote) formatExitCost(token.exitCost100Pct) else "No quote",
                        modifier = Modifier.weight(0.95f),
                        color = if (token.hasQuote) exitCostColor(token.exitCost100Pct) else ExitPlanColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (!token.hasQuote) "—" else if (showBalance) formatUsd(token.exitProceedsUsd) else "••••",
                        modifier = Modifier.weight(1f),
                        color = ExitPlanColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }

    if (sortSheetOpen) {
        SortTokensSheet(
            highestCostFirst = highestCostFirst,
            onSelect = {
                onSort(it)
                sortSheetOpen = false
            },
            onDismiss = { sortSheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortTokensSheet(
    highestCostFirst: Boolean,
    onSelect: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExitPlanColors.Surface,
        contentColor = ExitPlanColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ExitPlanColors.Divider) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        ) {
            Text(
                text = "Sort tokens",
                color = ExitPlanColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
            HorizontalDivider(color = ExitPlanColors.Divider.copy(alpha = 0.75f))

            SheetListItem(
                title = "Highest exit cost",
                subtitle = "Most illiquid tokens first",
                titleColor = if (highestCostFirst) ExitPlanColors.SoftButtonText else ExitPlanColors.TextPrimary,
                hapticStyle = HapticStyle.Tick,
                onClick = { onSelect(true) },
                trailing = {
                    if (highestCostFirst) {
                        Glyph(LineIcon.Check, ExitPlanColors.SoftButtonText, Modifier.size(18.dp))
                    }
                },
            )
            SheetListItem(
                title = "Lowest exit cost",
                subtitle = "Easiest exits first",
                titleColor = if (!highestCostFirst) ExitPlanColors.SoftButtonText else ExitPlanColors.TextPrimary,
                showDivider = false,
                hapticStyle = HapticStyle.Tick,
                onClick = { onSelect(false) },
                trailing = {
                    if (!highestCostFirst) {
                        Glyph(LineIcon.Check, ExitPlanColors.SoftButtonText, Modifier.size(18.dp))
                    }
                },
            )
        }
    }
}

@Composable
private fun TableRow(
    minHeight: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun LiquidityAlertBanner(
    alert: ExitAlert,
    onReview: () -> Unit,
    onQuickSell: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ExitPlanShapes.Card)
            .background(ExitPlanColors.Surface)
            .clickable(onClickLabel = "Review alert", role = Role.Button, onClick = onReview)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(LineIcon.Warning, ExitPlanColors.Red, Modifier.size(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = alert.title,
                color = ExitPlanColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = alert.timeAgo,
                color = ExitPlanColors.TextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            )
        }
        ExitPlanButton(
            label = "Sell ${alert.suggestedSellPct}%",
            variant = ExitPlanButtonVariant.Secondary,
            onClick = onQuickSell,
        )
    }
}

@Preview(widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun HoldingsScreenPreview() {
    ExitPlanTheme {
        val wallet = WalletUiState(address = "7xKp9CyNFv2VJG8mZTnDa1zbp2Rw4HDNy8Ni3fQa")
        Scaffold(
            containerColor = ExitPlanColors.Background,
            topBar = {
                HomeTopBar(
                    walletState = wallet,
                    onWalletClick = {},
                )
            },
            bottomBar = {
                HomeBottomBar(
                    selected = HomeTab.Home,
                    showAlertDot = true,
                    onSelect = {},
                )
            },
        ) { innerPadding ->
            HomeTabContent(
                walletState = wallet,
                positions = SampleExitPlanData.positions,
                plans = SampleExitPlanData.initialPlans,
                latestAlert = SampleExitPlanData.alerts.first(),
                isSampleData = true,
                isStale = false,
                statusNotice = null,
                isRefreshing = false,
                onRefresh = {},
                onTryDemoWallet = {},
                onOpenToken = {},
                onOpenPlan = {},
                onOpenSell = { _, _, _ -> },
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

package app.exitplan.mobile.ui.sell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.FeedbackCard
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.RowItem
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SplitUsdAmount
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.exitCostColor
import app.exitplan.mobile.ui.components.formatExitCost
import app.exitplan.mobile.ui.components.formatUsd
import app.exitplan.mobile.ui.model.ExitLadderSlice
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanShapes
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import app.exitplan.mobile.data.JupiterOrderResponse
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface SellExecutionState {
    data object Idle : SellExecutionState
    data object FetchingOrder : SellExecutionState
    data object AwaitingSignature : SellExecutionState
    data object Executing : SellExecutionState
    data class Confirmed(val signature: String?, val state: String, val outputUsdc: Double?) : SellExecutionState
    data class Failed(val title: String, val message: String) : SellExecutionState
    data object SubmissionUnknown : SellExecutionState
}

@Composable
fun SellScreen(
    position: TokenPosition,
    initialPct: Int,
    triggerReason: String?,
    walletAddress: String?,
    isWalletRestored: Boolean,
    isWalletBusy: Boolean,
    isDemoMode: Boolean = false,
    skrDomain: String? = null,
    onConnectWallet: () -> Unit,
    onDone: () -> Unit,
    onRefreshQuote: () -> Unit = {},
    isRefreshingQuote: Boolean = false,
    onPrepareSale: suspend (Int) -> Result<JupiterOrderResponse> = { error("No wallet") },
    onExecuteSell: suspend (pct: Int, order: JupiterOrderResponse?, onStep: (SellExecutionState) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var selectedPct by remember(position.mint, initialPct) {
        mutableIntStateOf(
            position.ladder.firstOrNull { it.pct == initialPct }?.pct
                ?: position.ladder.firstOrNull { it.pct == 25 }?.pct
                ?: 100,
        )
    }
    var review by remember(position.mint, walletAddress, isDemoMode) { mutableStateOf<SaleReview?>(null) }
    var executionState by remember(position.mint, walletAddress, isDemoMode) {
        mutableStateOf<SellExecutionState>(SellExecutionState.Idle)
    }

    val slice: ExitLadderSlice = position.ladder.firstOrNull { it.pct == selectedPct }
        ?: position.ladder.last()
    val sellTokens = position.rawAmountForPct(slice.pct).toBigDecimal().movePointLeft(position.decimals).toDouble()
    val refValueUsd = sellTokens * position.coinGeckoPriceUsd
    val impactUsd = (refValueUsd - slice.proceedsUsd).coerceAtLeast(0.0)
    val costColor = if (slice.quoteAvailable) exitCostColor(slice.exitCostPct) else ExitPlanColors.TextMuted

    val isInFlight = executionState is SellExecutionState.FetchingOrder ||
        executionState is SellExecutionState.AwaitingSignature ||
        executionState is SellExecutionState.Executing

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            if (triggerReason != null) {
                FeedbackCard(
                    title = "Plan alert",
                    message = triggerReason,
                    icon = LineIcon.Bell,
                    tone = FeedbackTone.Warning,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }

            SectionLabel(
                text = "Sell amount",
                modifier = Modifier.padding(bottom = 10.dp),
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(ExitPlanShapes.Pill)
                            .clickable(enabled = !isInFlight && !isRefreshingQuote, role = Role.Button, onClick = onRefreshQuote)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(LineIcon.Refresh, ExitPlanColors.SoftButtonText, Modifier.size(12.dp))
                        Text(
                            text = if (isRefreshingQuote) "Refreshing…" else "Refresh quote",
                            color = ExitPlanColors.SoftButtonText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                position.ladder.forEach { option ->
                    ExitPlanButton(
                        label = "${option.pct}%",
                        variant = if (selectedPct == option.pct) ExitPlanButtonVariant.Primary else ExitPlanButtonVariant.Secondary,
                        enabled = !isInFlight,
                        onClick = { selectedPct = option.pct },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Column(modifier = Modifier.padding(top = 20.dp)) {
                Text(
                    text = if (slice.quoteAvailable) "Estimated value in USD" else "Quote unavailable · refresh or choose another size",
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                )
                if (slice.quoteAvailable) SplitUsdAmount(
                    amountUsd = slice.proceedsUsd,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (slice.quoteAvailable) Text(
                    text = buildAnnotatedString {
                        append("CoinGecko ref ${formatUsd(refValueUsd)} · exit cost ")
                        withStyle(SpanStyle(color = costColor, fontWeight = FontWeight.SemiBold)) {
                            append("${formatExitCost(slice.exitCostPct)} (${formatUsd(impactUsd)})")
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }

            // Smart co-pilot hint when user selects a high-slippage slice
            val saferSlice = remember(position.ladder, slice) {
                position.ladder.firstOrNull { it.pct == 25 && it.quoteAvailable && it.pct < slice.pct && it.exitCostPct < slice.exitCostPct - 2.0 }
                    ?: position.ladder.firstOrNull { it.quoteAvailable && it.pct < slice.pct && it.exitCostPct < slice.exitCostPct - 2.0 }
            }
            if (slice.exitCostPct >= 10.0 && saferSlice != null) {
                Row(
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .clip(ExitPlanShapes.Card)
                        .background(ExitPlanColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(LineIcon.Warning, ExitPlanColors.Orange, Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "High exit cost (${formatExitCost(slice.exitCostPct)})",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Selling ${saferSlice.pct}% cuts slippage to ${formatExitCost(saferSlice.exitCostPct)}",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    ExitPlanButton(
                        label = "Use ${saferSlice.pct}%",
                        variant = ExitPlanButtonVariant.Secondary,
                        enabled = !isInFlight,
                        onClick = { selectedPct = saferSlice.pct },
                    )
                }
            }

            SectionLabel(
                text = "Order details",
                modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
            )
            SurfaceCard {
                RowItem(
                    label = "Selling",
                    value = "${formatTokenAmount(sellTokens)} ${position.symbol}",
                )
                RowItem(
                    label = "Estimated output",
                    value = if (slice.quoteAvailable) formatUsdc(slice.proceedsUsdc) else "Unavailable",
                    valueColor = ExitPlanColors.Green,
                )
                RowItem(
                    label = "Real exit cost",
                    subtitle = "Live swap quote vs CoinGecko spot",
                    value = if (slice.quoteAvailable) formatExitCost(slice.exitCostPct) else "—",
                    valueColor = costColor,
                )
                RowItem(
                    label = "Execution",
                    subtitle = if (isDemoMode) "Demo simulation" else "Wallet signature required",
                    value = "Solana DEX · USDC",
                )
                val shortAddr = walletAddress?.let { "${it.take(4)}…${it.takeLast(4)}" }
                val walletLabel = when {
                    !isWalletRestored -> "Restoring…"
                    isDemoMode -> "demo.skr (simulated)"
                    shortAddr != null && !skrDomain.isNullOrBlank() -> "$skrDomain ($shortAddr)"
                    shortAddr != null -> shortAddr
                    else -> "Not connected"
                }
                RowItem(
                    label = "Wallet",
                    value = walletLabel,
                    valueColor = if (walletAddress != null && !isDemoMode) ExitPlanColors.TextPrimary else ExitPlanColors.SoftButtonText,
                    showDivider = false,
                )
            }

            ContentPoweredByFooter(Modifier.padding(top = 16.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExitPlanColors.Background)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            val walletRequired = !isDemoMode && walletAddress == null
            val buttonLabel = when {
                !isWalletRestored -> "Restoring wallet…"
                walletRequired -> "Connect wallet"
                else -> "Review ${slice.pct}% ${position.symbol} sale"
            }
            ExitPlanButton(
                label = buttonLabel,
                icon = if (walletRequired) LineIcon.Wallet else LineIcon.ArrowUp,
                variant = ExitPlanButtonVariant.Primary,
                fullWidth = true,
                enabled = slice.quoteAvailable && isWalletRestored && !isWalletBusy && !isInFlight && !isRefreshingQuote,
                onClick = {
                    if (walletRequired) {
                        onConnectWallet()
                    } else {
                        executionState = if (isDemoMode) SellExecutionState.Idle else SellExecutionState.FetchingOrder
                        review = SaleReview(
                            symbol = position.symbol,
                            mark = position.mark,
                            markColor = position.markColor,
                            imageUrl = position.imageUrl,
                            percentage = slice.pct,
                            tokenAmount = "${formatTokenAmount(sellTokens)} ${position.symbol}",
                            estimatedOutput = slice.proceedsUsdc,
                            exitCostPct = slice.exitCostPct,
                            wallet = when {
                                isDemoMode -> "demo.skr"
                                walletAddress != null && !skrDomain.isNullOrBlank() ->
                                    "$skrDomain (${walletAddress.take(4)}…${walletAddress.takeLast(4)})"
                                walletAddress != null -> "${walletAddress.take(4)}…${walletAddress.takeLast(4)}"
                                else -> "Seeker wallet"
                            },
                            isDemo = isDemoMode,
                        )
                    }
                },
            )
        }
    }

    review?.let { currentReview ->
        // Only pass the order from the final review to the wallet.
        androidx.compose.runtime.LaunchedEffect(currentReview, executionState) {
            if (executionState != SellExecutionState.FetchingOrder || currentReview.isDemo || currentReview.order != null) return@LaunchedEffect
            onPrepareSale(currentReview.percentage).fold(
                onSuccess = { order ->
                    review = currentReview.copy(
                        order = order, estimatedOutput = order.terms.expectedUsdc,
                        previousOutput = currentReview.estimatedOutput,
                    )
                    executionState = SellExecutionState.Idle
                },
                onFailure = {
                    executionState = SellExecutionState.Failed("Quote unavailable", it.message ?: "Refresh the quote.")
                },
            )
        }
        val startExecution = {
            executionState = SellExecutionState.FetchingOrder
            scope.launch { onExecuteSell(currentReview.percentage, currentReview.order) { executionState = it } }
            Unit
        }
        SaleStatusSheet(
            review = currentReview,
            state = executionState,
            isInFlight = isInFlight,
            onConfirm = {
                if (executionState == SellExecutionState.Idle) {
                    startExecution()
                }
            },
            onRetry = {
                if (!isInFlight) {
                    review = null
                    onRefreshQuote()
                }
            },
            onDismiss = { review = null },
            onDone = {
                review = null
                onDone()
            },
        )
    }
}

private fun formatTokenAmount(amount: Double): String = when {
    amount >= 1_000_000 -> String.format(Locale.US, "%.2fM", amount / 1_000_000.0)
    amount >= 1_000 -> String.format(Locale.US, "%,.0f", amount)
    else -> String.format(Locale.US, "%,.2f", amount)
}

@Preview(widthDp = 390, heightDp = 880, showBackground = true)
@Composable
private fun SellScreenPreview() {
    ExitPlanTheme {
        SellScreen(
            position = SampleExitPlanData.positions.first(),
            initialPct = 25,
            triggerReason = "SAMO liquidity fell 31% in 6h · Exit cost reached 12.4%",
            walletAddress = "7xKp9CyNFv2VJG8mZTnDa1zbp2Rw4HDNy8Ni3fQa",
            isWalletRestored = true,
            isWalletBusy = false,
            onConnectWallet = {},
            onDone = {},
            onExecuteSell = { _, _, _ -> },
        )
    }
}

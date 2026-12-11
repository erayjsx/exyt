package app.exitplan.mobile.ui.sell

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.FeedbackSheet
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.HapticStyle
import app.exitplan.mobile.ui.components.InAppBrowser
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.LocalToastController
import app.exitplan.mobile.ui.components.RowItem
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.TokenBadge
import app.exitplan.mobile.ui.components.exitCostColor
import app.exitplan.mobile.ui.components.formatExitCost
import app.exitplan.mobile.ui.components.formatUsd
import app.exitplan.mobile.ui.components.triggerHaptic
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanShapes

internal data class SaleReview(
    val symbol: String,
    val mark: String,
    val markColor: Color,
    val imageUrl: String?,
    val percentage: Int,
    val tokenAmount: String,
    val estimatedOutput: Double,
    val exitCostPct: Double,
    val wallet: String,
    val isDemo: Boolean,
)

@Composable
internal fun SaleStatusSheet(
    review: SaleReview,
    state: SellExecutionState,
    isInFlight: Boolean,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    if (state == SellExecutionState.Idle) {
        FeedbackSheet(onDismiss = onDismiss, dismissible = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TokenBadge(
                    symbol = review.symbol,
                    mark = review.mark,
                    backgroundColor = review.markColor,
                    imageUrl = review.imageUrl,
                    size = 48.dp,
                )
                Text(
                    text = if (review.isDemo) "Review demo sale" else "Review ${review.symbol} sale",
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (review.isDemo) {
                        "This updates your demo balance without sending a transaction."
                    } else {
                        "Review the estimate before signing in your wallet."
                    },
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            SaleSummary {
                RowItem("Selling ${review.percentage}%", review.tokenAmount)
                RowItem("Estimated output", "${formatUsd(review.estimatedOutput)} USDC", valueColor = ExitPlanColors.Green)
                RowItem("Exit cost", formatExitCost(review.exitCostPct), valueColor = exitCostColor(review.exitCostPct))
                RowItem("Wallet", review.wallet, showDivider = false)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExitPlanButton("Cancel", modifier = Modifier.weight(1f), onClick = onDismiss)
                ExitPlanButton(
                    label = if (review.isDemo) "Run simulation" else "Continue to wallet",
                    modifier = Modifier.weight(1.65f),
                    variant = ExitPlanButtonVariant.Primary,
                    onClick = onConfirm,
                )
            }
        }
        return
    }

    // Dedicated full-screen status / result screen for execution, success, and failure
    Dialog(
        onDismissRequest = {
            if (!isInFlight) {
                if (state is SellExecutionState.Confirmed || state is SellExecutionState.SubmissionUnknown) onDone() else onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !isInFlight,
            dismissOnClickOutside = false,
        ),
    ) {
        SaleResultFullScreen(
            review = review,
            state = state,
            onRetry = onRetry,
            onDismiss = onDismiss,
            onDone = onDone,
        )
    }
}

@Composable
private fun SaleResultFullScreen(
    review: SaleReview,
    state: SellExecutionState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val toast = LocalToastController.current
    var solscanUrl by remember { mutableStateOf<String?>(null) }

    val tone = when (state) {
        is SellExecutionState.Confirmed -> if (state.state.equals("accepted", ignoreCase = true)) FeedbackTone.Info else FeedbackTone.Success
        is SellExecutionState.Failed -> FeedbackTone.Error
        SellExecutionState.SubmissionUnknown -> FeedbackTone.Warning
        else -> FeedbackTone.Info
    }

    LaunchedEffect(state::class) {
        if (state is SellExecutionState.Confirmed || state is SellExecutionState.Failed || state is SellExecutionState.SubmissionUnknown) {
            view.triggerHaptic(HapticStyle.Confirm)
        }
    }

    val pulse by rememberInfiniteTransition(label = "sale_result_aura").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tone.foreground.copy(alpha = 0.20f + 0.05f * pulse),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.25f),
                    radius = size.width * 0.78f,
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.5f, size.height * 0.25f),
            )
        }

        AnimatedContent(
            targetState = state,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "sale_result_stage",
            modifier = Modifier.fillMaxSize(),
        ) { current ->
            when (current) {
                SellExecutionState.FetchingOrder,
                SellExecutionState.AwaitingSignature,
                SellExecutionState.Executing,
                -> {
                    val activeStep = when (current) {
                        SellExecutionState.FetchingOrder -> 0
                        SellExecutionState.AwaitingSignature -> 1
                        else -> 2
                    }
                    val (title, subtitle) = when {
                        review.isDemo && activeStep == 0 -> "Preparing simulation" to "Calculating live quote for ${review.tokenAmount}."
                        review.isDemo && activeStep == 1 -> "Simulating signature" to "Previewing Seeker Wallet confirmation."
                        review.isDemo -> "Updating demo bag" to "Applying simulated sale to your demo portfolio."
                        activeStep == 0 -> "Preparing your sale" to "Fetching a fresh swap quote on Solana."
                        activeStep == 1 -> "Confirm in your wallet" to "Open your wallet to review and sign the transaction."
                        else -> "Submitting to Solana" to "Waiting for network confirmation."
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(1f))

                        Box(
                            modifier = Modifier.size(96.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(96.dp),
                                color = ExitPlanColors.Primary,
                                trackColor = ExitPlanColors.SoftButtonBg,
                                strokeWidth = 3.dp,
                            )
                            TokenBadge(
                                symbol = review.symbol,
                                mark = review.mark,
                                backgroundColor = review.markColor,
                                imageUrl = review.imageUrl,
                                size = 62.dp,
                            )
                        }

                        Spacer(Modifier.height(26.dp))

                        Text(
                            text = title,
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = subtitle,
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )

                        Spacer(Modifier.height(28.dp))

                        SaleProgressSteps(activeStep = activeStep)

                        Spacer(Modifier.weight(1.2f))

                        Text(
                            text = "${review.tokenAmount} → est. ${formatUsd(review.estimatedOutput)} USDC",
                            color = ExitPlanColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                is SellExecutionState.Confirmed -> {
                    val pending = current.state.equals("accepted", ignoreCase = true)
                    val signature = current.signature?.takeUnless { review.isDemo }
                    var entered by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { entered = true }
                    val medallionScale by animateFloatAsState(
                        targetValue = if (entered) 1f else 0.72f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                        label = "medallion_scale",
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Spacer(Modifier.height(36.dp))
                            Box(
                                modifier = Modifier
                                    .size(82.dp)
                                    .graphicsLayer {
                                        scaleX = medallionScale
                                        scaleY = medallionScale
                                    }
                                    .clip(CircleShape)
                                    .background(tone.background)
                                    .border(1.5.dp, tone.foreground.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Glyph(if (pending) LineIcon.Refresh else LineIcon.Check, tone.foreground, Modifier.size(36.dp))
                            }

                            Spacer(Modifier.height(22.dp))

                            Text(
                                text = when {
                                    review.isDemo -> "Simulation complete"
                                    pending -> "Sale submitted"
                                    else -> "Sale confirmed"
                                },
                                color = ExitPlanColors.TextPrimary,
                                fontSize = 26.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )

                            current.outputUsdc?.let { amount ->
                                Text(
                                    text = "+${formatUsd(amount)} USDC",
                                    color = ExitPlanColors.Green,
                                    fontSize = 22.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }

                            Text(
                                text = when {
                                    review.isDemo -> "Your demo balance has been updated."
                                    pending -> "Transaction broadcast to Solana. Confirmation may take a few seconds."
                                    else -> "Your ${review.symbol} sale landed on Solana mainnet."
                                },
                                color = ExitPlanColors.TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp, start = 12.dp, end = 12.dp),
                            )

                            Spacer(Modifier.height(26.dp))

                            SurfaceCard {
                                RowItem(if (pending) "Selling" else "Sold", review.tokenAmount)
                                current.outputUsdc?.let { amount ->
                                    RowItem(
                                        label = if (review.isDemo) "Simulated proceeds" else "Received",
                                        value = "${formatUsd(amount)} USDC",
                                        valueColor = ExitPlanColors.Green,
                                    )
                                }
                                RowItem("Wallet", review.wallet, showDivider = signature != null)
                                signature?.let {
                                    RowItem("Transaction", "${it.take(8)}…${it.takeLast(8)}", showDivider = false)
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (signature != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExitPlanButton(
                                        label = "Copy tx",
                                        modifier = Modifier.weight(1f),
                                        icon = LineIcon.Copy,
                                        onClick = {
                                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                                            clipboard?.setPrimaryClip(ClipData.newPlainText("Solana transaction", signature))
                                            toast.show("Transaction signature copied", tone = FeedbackTone.Success)
                                        },
                                    )
                                    ExitPlanButton(
                                        label = "Solscan",
                                        modifier = Modifier.weight(1f),
                                        icon = LineIcon.ExternalLink,
                                        onClick = { solscanUrl = "https://solscan.io/tx/$signature" },
                                    )
                                }
                            }
                            ExitPlanButton(
                                label = "Done",
                                fullWidth = true,
                                uppercase = true,
                                variant = ExitPlanButtonVariant.Primary,
                                onClick = onDone,
                            )
                        }
                    }
                }

                is SellExecutionState.Failed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(0.9f))

                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(ExitPlanColors.RedSoftBg)
                                .border(1.5.dp, ExitPlanColors.Red.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(LineIcon.Warning, ExitPlanColors.Red, Modifier.size(34.dp))
                        }

                        Spacer(Modifier.height(22.dp))

                        Text(
                            text = current.title,
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = current.message,
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )

                        Spacer(Modifier.weight(1.1f))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ExitPlanButton(
                                label = "Try again",
                                icon = LineIcon.Refresh,
                                variant = ExitPlanButtonVariant.Primary,
                                fullWidth = true,
                                uppercase = true,
                                onClick = onRetry,
                            )
                            ExitPlanButton(
                                label = "Back to sale",
                                variant = ExitPlanButtonVariant.Secondary,
                                fullWidth = true,
                                onClick = onDismiss,
                            )
                        }
                    }
                }

                SellExecutionState.SubmissionUnknown -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(0.9f))

                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(ExitPlanColors.OrangeSoftBg)
                                .border(1.5.dp, ExitPlanColors.Orange.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(LineIcon.Warning, ExitPlanColors.Orange, Modifier.size(34.dp))
                        }

                        Spacer(Modifier.height(22.dp))

                        Text(
                            text = "Sale status unavailable",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = "We couldn’t verify whether the network accepted your transaction. Check your wallet activity before submitting again.",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )

                        Spacer(Modifier.weight(1.1f))

                        ExitPlanButton(
                            label = "Done",
                            variant = ExitPlanButtonVariant.Primary,
                            fullWidth = true,
                            uppercase = true,
                            onClick = onDone,
                        )
                    }
                }

                SellExecutionState.Idle -> Unit
            }
        }
    }

    solscanUrl?.let { url ->
        InAppBrowser(url = url, onDismiss = { solscanUrl = null })
    }
}

@Composable
private fun SaleProgressSteps(activeStep: Int) {
    val labels = listOf("Quote", "Sign", "Confirm")
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { idx, label ->
            val done = idx < activeStep
            val current = idx == activeStep
            val bg = when {
                done -> ExitPlanColors.GreenSoftBg
                current -> ExitPlanColors.SoftButtonBg
                else -> ExitPlanColors.Surface
            }
            val fg = when {
                done -> ExitPlanColors.Green
                current -> ExitPlanColors.SoftButtonText
                else -> ExitPlanColors.TextMuted
            }
            Row(
                modifier = Modifier
                    .clip(ExitPlanShapes.Pill)
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (done) {
                    Glyph(LineIcon.Check, fg, Modifier.size(12.dp))
                } else {
                    Box(Modifier.size(6.dp).background(fg, CircleShape))
                }
                Text(
                    text = label,
                    color = fg,
                    fontSize = 11.sp,
                    fontWeight = if (current || done) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun SaleSummary(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(ExitPlanShapes.Card).background(ExitPlanColors.Background)) { content() }
}

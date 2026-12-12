package app.exitplan.mobile.ui.plan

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.FeedbackSheet
import app.exitplan.mobile.ui.components.FeedbackSheetCenterHeading
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.HapticStyle
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.formatExitCost
import app.exitplan.mobile.ui.components.triggerHaptic
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.TakeProfitStep
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.model.TriggerMode
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import java.util.Locale

private val costPresets = listOf(5, 10, 15, 20)
private val liquidityDropPresets = listOf(15, 25, 30, 40)
private val defaultSellSlicePresets = listOf(10, 25, 50, 100)

@Composable
fun PlanScreen(
    position: TokenPosition,
    existingPlan: ExitPlanConfig?,
    isDemo: Boolean = false,
    onSave: (ExitPlanConfig) -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isWriting: Boolean = false,
    writeError: String? = null,
    hasUnlimitedPlans: Boolean = true,
    armedPlansCount: Int = 0,
    maxPlansFree: Int = 2,
    minSkrForPro: Int = 100,
) {
    val view = LocalView.current
    val seed = existingPlan ?: ExitPlanConfig(mint = position.mint)
    var armed by remember(seed) { mutableStateOf(seed.armed) }
    var maxExitCostPct by remember(seed) { mutableIntStateOf(seed.maxExitCostPct) }
    var liquidityDropPct by remember(seed) { mutableIntStateOf(seed.liquidityDropPct) }
    var whaleAlertEnabled by remember(seed) { mutableStateOf(seed.whaleAlertEnabled) }
    var takeProfitSteps by remember(seed) { mutableStateOf(seed.takeProfitSteps) }
    var triggerMode by remember(seed) { mutableStateOf(seed.triggerMode) }
    var defaultSellPct by remember(seed) { mutableIntStateOf(seed.defaultSellPct) }
    var showRemovePlan by remember(position.mint) { mutableStateOf(false) }

    val incomplete = !position.hasQuote || !position.liquidityChange6hPct.isFinite() || (whaleAlertEnabled && !position.top10HoldersPct.isFinite())
    val costTriggeredNow = position.hasQuote && position.exitCost100Pct >= maxExitCostPct
    val liqTriggeredNow = position.liquidityChange6hPct <= -liquidityDropPct
    val whaleTriggeredNow = whaleAlertEnabled && position.top10HoldersPct >= 40.0
    val activeReasons = buildList {
        if (costTriggeredNow) add("exit cost ${formatExitCost(position.exitCost100Pct)} ≥ $maxExitCostPct%")
        if (liqTriggeredNow) add("6h liquidity ${String.format(Locale.US, "%.0f%%", position.liquidityChange6hPct)} ≤ −$liquidityDropPct%")
        if (whaleTriggeredNow) add("top 10 holders ${String.format(Locale.US, "%.1f%%", position.top10HoldersPct)}")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            SurfaceCard(modifier = Modifier.padding(bottom = 18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (armed) "Plan armed" else "Plan paused",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasUnlimitedPlans) {
                                if (isDemo) "Simulate a local alert when you save" else "Backend watcher checks every 5 min · 1h cooldown"
                            } else {
                                "$armedPlansCount/$maxPlansFree free plans · SGT or $minSkrForPro+ SKR unlocks unlimited"
                            },
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Switch(
                        checked = armed,
                        onCheckedChange = {
                            view.triggerHaptic(HapticStyle.Tick)
                            armed = it
                        },
                        colors = switchColors(),
                    )
                }

                // Live evaluation preview based on current CoinGecko & Jupiter metrics
                if (armed) {
                    val wouldTrigger = activeReasons.isNotEmpty()
                    HorizontalDivider(color = ExitPlanColors.Divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    if (wouldTrigger) ExitPlanColors.Orange else if (incomplete) ExitPlanColors.TextSecondary else ExitPlanColors.Green,
                                    CircleShape,
                                ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (wouldTrigger) "Would trigger on next check" else if (incomplete) "Waiting for measurements" else "Thresholds clear right now",
                                color = if (wouldTrigger) ExitPlanColors.Orange else if (incomplete) ExitPlanColors.TextSecondary else ExitPlanColors.Green,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (wouldTrigger) {
                                    activeReasons.joinToString(" · ")
                                } else if (incomplete) {
                                    "Some rules cannot be evaluated yet."
                                } else {
                                    "Exit cost ${formatExitCost(position.exitCost100Pct)} is within your $maxExitCostPct% limit"
                                },
                                color = ExitPlanColors.TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
            }

            // Protection Alerts
            SectionLabel(
                text = "Protection alerts",
                modifier = Modifier.padding(bottom = 10.dp),
            )
            SurfaceCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Exit cost crosses",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (position.hasQuote) "Now ${formatExitCost(position.exitCost100Pct)}" else "Quote unavailable",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        costPresets.forEach { pct ->
                            ExitPlanButton(
                                label = "$pct%",
                                variant = if (maxExitCostPct == pct) ExitPlanButtonVariant.Primary else ExitPlanButtonVariant.Secondary,
                                onClick = { maxExitCostPct = pct },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = ExitPlanColors.Divider)

                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Pool liquidity drops (6h)",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "CoinGecko pools",
                            color = ExitPlanColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        liquidityDropPresets.forEach { drop ->
                            ExitPlanButton(
                                label = "−$drop%",
                                variant = if (liquidityDropPct == drop) ExitPlanButtonVariant.Primary else ExitPlanButtonVariant.Secondary,
                                onClick = { liquidityDropPct = drop },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = ExitPlanColors.Divider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Whale concentration alert",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (!position.top10HoldersPct.isFinite()) "Holder data unavailable" else String.format(
                                Locale.US,
                                "Top 10 holders now %.1f%% · warn at 40%%",
                                position.top10HoldersPct,
                            ),
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Switch(
                        checked = whaleAlertEnabled,
                        onCheckedChange = {
                            view.triggerHaptic(HapticStyle.Tick)
                            whaleAlertEnabled = it
                        },
                        colors = switchColors(),
                    )
                }
            }

            // Take-Profit Steps
            SectionLabel(
                text = "Take-profit ladder",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
                trailing = {
                    Text(
                        text = "CoinGecko spot",
                        color = ExitPlanColors.TextMuted,
                        fontSize = 11.sp,
                    )
                },
            )
            SurfaceCard {
                takeProfitSteps.forEachIndexed { index, step ->
                    TakeProfitStepRow(
                        step = step,
                        currentPrice = position.coinGeckoPriceUsd,
                        showDivider = index < takeProfitSteps.lastIndex,
                        onToggle = { enabled ->
                            takeProfitSteps = takeProfitSteps.mapIndexed { i, item ->
                                if (i == index) item.copy(enabled = enabled) else item
                            }
                        },
                        onCycleSellPct = {
                            val nextPct = when (step.sellPct) {
                                25 -> 50
                                50 -> 100
                                else -> 25
                            }
                            takeProfitSteps = takeProfitSteps.mapIndexed { i, item ->
                                if (i == index) item.copy(sellPct = nextPct) else item
                            }
                        },
                    )
                }
            }

            // Trigger Action Mode
            SectionLabel(
                text = "When a rule triggers",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
            )
            SurfaceCard {
                TriggerMode.entries.forEachIndexed { index, mode ->
                    val selected = triggerMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) {
                                view.triggerHaptic(HapticStyle.Tick)
                                triggerMode = mode
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                color = if (selected) ExitPlanColors.SoftButtonText else ExitPlanColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = mode.description,
                                color = ExitPlanColors.TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        if (selected) {
                            Glyph(LineIcon.Check, ExitPlanColors.SoftButtonText, Modifier.size(18.dp))
                        }
                    }
                    if (index < TriggerMode.entries.lastIndex || triggerMode == TriggerMode.AlertAndSell) {
                        HorizontalDivider(color = ExitPlanColors.Divider)
                    }
                }

                if (triggerMode == TriggerMode.AlertAndSell) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Pre-filled sell slice from notification",
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                        Row(
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            defaultSellSlicePresets.forEach { pct ->
                                ExitPlanButton(
                                    label = "$pct%",
                                    variant = if (defaultSellPct == pct) ExitPlanButtonVariant.Primary else ExitPlanButtonVariant.Secondary,
                                    onClick = { defaultSellPct = pct },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            if (existingPlan != null && onDelete != null) {
                ExitPlanButton(
                    label = "Remove exit plan",
                    variant = ExitPlanButtonVariant.Destructive,
                    fullWidth = true,
                    uppercase = true,
                    enabled = !isWriting,
                    onClick = { showRemovePlan = true },
                    modifier = Modifier.padding(top = 14.dp),
                )
            }

            ContentPoweredByFooter(Modifier.padding(top = 16.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExitPlanColors.Background)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            ExitPlanButton(
                label = when {
                    isWriting -> "Updating plan…"
                    armed -> "Save & arm exit plan"
                    else -> "Save paused plan"
                },
                variant = ExitPlanButtonVariant.Primary,
                fullWidth = true,
                uppercase = true,
                enabled = !isWriting,
                onClick = {
                    onSave(
                        ExitPlanConfig(
                            mint = position.mint,
                            armed = armed,
                            maxExitCostPct = maxExitCostPct,
                            liquidityDropPct = liquidityDropPct,
                            whaleAlertEnabled = whaleAlertEnabled,
                            takeProfitSteps = takeProfitSteps,
                            defaultSellPct = defaultSellPct,
                            triggerMode = triggerMode,
                        ),
                    )
                },
            )
        }
    }

    if (showRemovePlan && onDelete != null) {
        FeedbackSheet(onDismiss = { showRemovePlan = false }) {
            FeedbackSheetCenterHeading(
                title = "Remove ${position.symbol} plan?",
                message = "Background checks and lock-screen alerts will stop for ${position.symbol}.",
                icon = LineIcon.Warning,
                tone = FeedbackTone.Warning,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExitPlanButton("Keep plan", modifier = Modifier.weight(1f), onClick = { showRemovePlan = false })
                ExitPlanButton(
                    label = "Remove plan",
                    modifier = Modifier.weight(1f),
                    variant = ExitPlanButtonVariant.Destructive,
                    onClick = {
                        showRemovePlan = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun TakeProfitStepRow(
    step: TakeProfitStep,
    currentPrice: Double,
    showDivider: Boolean,
    onToggle: (Boolean) -> Unit,
    onCycleSellPct: () -> Unit,
) {
    val view = LocalView.current
    val targetPrice = currentPrice * step.multiplier
    val formattedPrice = if (targetPrice < 0.01) {
        String.format(Locale.US, "$%.6f", targetPrice)
    } else {
        String.format(Locale.US, "$%.4f", targetPrice)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "At ${step.multiplier.toInt()}× ($formattedPrice)",
                    color = if (step.enabled) ExitPlanColors.TextPrimary else ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Tap slice to adjust take-profit size",
                    color = ExitPlanColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
            ExitPlanButton(
                label = "Sell ${step.sellPct}%",
                variant = ExitPlanButtonVariant.Secondary,
                enabled = step.enabled,
                onClick = onCycleSellPct,
            )
            Switch(
                checked = step.enabled,
                onCheckedChange = {
                    view.triggerHaptic(HapticStyle.Tick)
                    onToggle(it)
                },
                colors = switchColors(),
            )
        }
        if (showDivider) {
            HorizontalDivider(color = ExitPlanColors.Divider)
        }
    }
}

@Composable
private fun switchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = ExitPlanColors.Primary,
    uncheckedThumbColor = ExitPlanColors.TextSecondary,
    uncheckedTrackColor = ExitPlanColors.SurfaceElevated,
    uncheckedBorderColor = Color.Transparent,
)

@Preview(widthDp = 390, heightDp = 920, showBackground = true)
@Composable
private fun PlanScreenPreview() {
    ExitPlanTheme {
        PlanScreen(
            position = SampleExitPlanData.positions.first(),
            existingPlan = SampleExitPlanData.initialPlans[SampleExitPlanData.positions.first().mint],
            onSave = {},
            onDelete = {},
        )
    }
}

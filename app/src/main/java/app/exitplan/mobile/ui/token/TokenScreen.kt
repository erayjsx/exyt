package app.exitplan.mobile.ui.token

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.components.CoinGeckoApiLogo
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.GeckoTerminalLogo
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.HapticStyle
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.LocalToastController
import app.exitplan.mobile.ui.components.RowItem
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SheetListItem
import app.exitplan.mobile.ui.components.SplitUsdAmount
import app.exitplan.mobile.ui.components.StatusBadge
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.exitCostColor
import app.exitplan.mobile.ui.components.formatCompactUsd
import app.exitplan.mobile.ui.components.formatExitCost
import app.exitplan.mobile.ui.components.formatPctSigned
import app.exitplan.mobile.ui.components.formatUsd
import app.exitplan.mobile.ui.components.triggerHaptic
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.CostPoint
import app.exitplan.mobile.ui.model.inWindow
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanShapes
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TokenScreen(
    position: TokenPosition,
    plan: ExitPlanConfig?,
    onOpenPlan: () -> Unit,
    onSell: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val costColor = if (position.hasQuote) exitCostColor(position.exitCost100Pct) else ExitPlanColors.TextSecondary
    val slippageLossUsd = (position.coinGeckoValueUsd - position.exitProceedsUsd).coerceAtLeast(0.0)
    var selectedRange by remember { mutableStateOf(ChartRange.Day) }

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
            // Hero real exit value
            Text(
                text = "If you sell 100% now",
                color = ExitPlanColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            if (!position.hasQuote) Text("Quote unavailable", color = costColor) else SplitUsdAmount(
                amountUsd = position.exitProceedsUsd,
                modifier = Modifier.padding(top = 2.dp),
            )

            // 2-column Spot vs Real Exit Loss comparison strip
            Row(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = "CoinGecko spot",
                    value = formatUsd(position.coinGeckoValueUsd),
                    footnote = formatTokenPrice(position.coinGeckoPriceUsd),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Exit loss (100%)",
                    value = if (position.hasQuote) "−${formatUsd(slippageLossUsd)}" else "—",
                    valueColor = costColor,
                    footnote = if (position.hasQuote) "${formatExitCost(position.exitCost100Pct)} vs spot" else "No quote",
                    footnoteColor = costColor,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExitPlanButton(
                    label = "Sell ${plan?.defaultSellPct ?: 25}%",
                    icon = LineIcon.ArrowUp,
                    variant = ExitPlanButtonVariant.Primary,
                    modifier = Modifier.weight(1f),
                    enabled = position.ladder.any { it.pct == (plan?.defaultSellPct ?: 25) && it.quoteAvailable },
                    onClick = { onSell(plan?.defaultSellPct ?: 25) },
                )
                ExitPlanButton(
                    label = if (plan?.armed == true) "Edit plan" else "Set exit plan",
                    icon = if (plan?.armed == true) LineIcon.Sliders else LineIcon.Plus,
                    variant = ExitPlanButtonVariant.Secondary,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPlan,
                )
            }

            // Interactive Exit Cost Chart
            SectionLabel(
                text = "Exit cost",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
                trailing = {
                    Text(
                        text = "History tracked by exyt",
                        color = ExitPlanColors.TextMuted,
                        fontSize = 11.sp,
                    )
                },
            )
            ExitCostChartCard(
                history = position.history,
                selectedRange = selectedRange,
                onSelectRange = { next ->
                    if (next != selectedRange) {
                        view.triggerHaptic(HapticStyle.Tick)
                        selectedRange = next
                    }
                },
                thresholdPct = plan?.takeIf { it.armed }?.maxExitCostPct?.toDouble(),
            )

            // Exit Ladder (10 / 25 / 50 / 100%) with visual slippage bars
            SectionLabel(
                text = "Exit ladder",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
                trailing = {
                    Text(
                        text = "Tap slice to sell",
                        color = ExitPlanColors.SoftButtonText,
                        fontSize = 11.sp,
                    )
                },
            )
            val maxLadderCost = remember(position.ladder) {
                position.ladder.maxOfOrNull { it.exitCostPct }?.coerceAtLeast(1.0) ?: 10.0
            }
            SurfaceCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Slice", Modifier.weight(0.85f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp)
                    Text("Exit cost", Modifier.weight(1.05f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                    Text("You’d get", Modifier.weight(1.1f), color = ExitPlanColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.End)
                }
                position.ladder.forEach { slice ->
                    val sliceColor = if (slice.quoteAvailable) exitCostColor(slice.exitCostPct) else ExitPlanColors.TextMuted
                    val barRatio = if (!slice.quoteAvailable) 0f else (slice.exitCostPct / maxLadderCost).toFloat().coerceIn(0.08f, 1f)
                    HorizontalDivider(color = ExitPlanColors.Divider)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = slice.quoteAvailable, role = Role.Button) {
                                view.triggerHaptic(HapticStyle.Tap)
                                onSell(slice.pct)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${slice.pct}%",
                                modifier = Modifier.weight(0.85f),
                                color = ExitPlanColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (slice.quoteAvailable) formatExitCost(slice.exitCostPct) else "—",
                                modifier = Modifier.weight(1.05f),
                                color = sliceColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                modifier = Modifier.weight(1.1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (slice.quoteAvailable) formatUsd(slice.proceedsUsd) else "No quote",
                                    color = ExitPlanColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Glyph(LineIcon.ChevronRight, ExitPlanColors.TextMuted, Modifier.size(12.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(ExitPlanShapes.Pill)
                                .background(ExitPlanColors.Divider.copy(alpha = 0.6f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barRatio)
                                    .fillMaxSize()
                                    .background(sliceColor.copy(alpha = 0.85f)),
                            )
                        }
                    }
                }
            }

            // CoinGecko Onchain (GeckoTerminal) Pool & Security Data
            SectionLabel(
                text = "Liquidity & safety",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
                trailing = { GeckoTerminalLogo(height = 14.dp) },
            )
            SurfaceCard {
                RowItem(
                    label = "Pool liquidity",
                    value = if (!position.liquidityChange6hPct.isFinite()) "${formatCompactUsd(position.poolLiquidityUsd)} · 6h pending" else "${formatCompactUsd(position.poolLiquidityUsd)} (${formatPctSigned(position.liquidityChange6hPct)} 6h)",
                    valueColor = if (position.liquidityChange6hPct <= -15.0) ExitPlanColors.Red else ExitPlanColors.TextPrimary,
                )
                BuySellPressureRow(buys = position.buys1h, sells = position.sells1h)
                RowItem(
                    label = "Top 10 holders",
                    value = if (position.top10HoldersPct.isFinite()) String.format(Locale.US, "%.1f%%", position.top10HoldersPct) else "Unknown",
                    valueColor = if (position.top10HoldersPct >= 35.0) ExitPlanColors.Orange else ExitPlanColors.TextPrimary,
                )
                ContractSafetyRow(position = position)
            }

            // Active Plan Summary
            SectionLabel(
                text = "Your exit plan",
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
            )
            PlanSummaryCard(
                plan = plan,
                onClick = {
                    view.triggerHaptic(HapticStyle.Tap)
                    onOpenPlan()
                },
            )

            ContentPoweredByFooter(Modifier.padding(top = 16.dp))
        }

        // Clean borderless bottom CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExitPlanColors.Background)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            ExitPlanButton(
                label = "Sell ${position.symbol} now",
                variant = ExitPlanButtonVariant.Primary,
                fullWidth = true,
                uppercase = true,
                enabled = position.hasQuote,
                onClick = { onSell(100) },
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    footnote: String,
    modifier: Modifier = Modifier,
    valueColor: Color = ExitPlanColors.TextPrimary,
    footnoteColor: Color = ExitPlanColors.TextMuted,
) {
    Column(
        modifier = modifier
            .clip(ExitPlanShapes.Card)
            .background(ExitPlanColors.Surface)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = ExitPlanColors.TextSecondary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = footnote,
            color = footnoteColor,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        )
    }
}

private enum class ChartRange(
    val label: String,
    val badgeSuffix: String,
    val startCaption: String,
    val totalMinutes: Int,
) {
    OneHour("1H", "1h", "1h ago", 60),
    SixHours("6H", "6h", "6h ago", 360),
    Day("24H", "24h", "24h ago", 1440),
}

@Composable
private fun ChartRangeSelector(
    selected: ChartRange,
    onSelect: (ChartRange) -> Unit,
) {
    val ranges = ChartRange.entries
    val selectedIndex = ranges.indexOf(selected).coerceAtLeast(0)
    val density = LocalDensity.current
    val padDp = 3.dp
    val padPx = with(density) { padDp.toPx() }
    val xAnim = remember { Animatable(0f) }
    var initializedWidth by remember { mutableStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .width(156.dp)
            .height(48.dp),
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val innerWidthPx = (totalWidthPx - padPx * 2f).coerceAtLeast(1f)
        val slotPx = innerWidthPx / ranges.size
        val slotDp = with(density) { slotPx.toDp() }

        LaunchedEffect(selectedIndex, slotPx) {
            val target = selectedIndex * slotPx
            if (initializedWidth != slotPx) {
                initializedWidth = slotPx
                xAnim.snapTo(target)
            } else {
                xAnim.animateTo(
                    targetValue = target,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = 750f,
                    ),
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(38.dp)
                .clip(ExitPlanShapes.Pill)
                .background(ExitPlanColors.Background),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = padDp)
                .offset { IntOffset(xAnim.value.roundToInt(), 0) }
                .width(slotDp)
                .height(32.dp)
                .clip(ExitPlanShapes.Pill)
                .background(ExitPlanColors.SoftButtonBg),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padDp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ranges.forEach { range ->
                val isSelected = range == selected
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(ExitPlanShapes.Pill)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(range) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = range.label,
                        color = if (isSelected) ExitPlanColors.SoftButtonText else ExitPlanColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private const val MORPH_SAMPLES = 24

private fun resampleSeries(points: List<Double>, count: Int = MORPH_SAMPLES): List<Double> {
    if (points.isEmpty()) return List(count) { 0.0 }
    if (points.size == 1) return List(count) { points[0] }
    val last = points.lastIndex
    return List(count) { i ->
        val pos = (i.toDouble() / (count - 1).toDouble()) * last
        val low = pos.toInt().coerceIn(0, last)
        val high = (low + 1).coerceIn(0, last)
        val frac = pos - low
        points[low] + (points[high] - points[low]) * frac
    }
}

@Composable
private fun ExitCostChartCard(
    history: List<CostPoint>,
    selectedRange: ChartRange,
    onSelectRange: (ChartRange) -> Unit,
    thresholdPct: Double?,
) {
    val view = LocalView.current

    val points = remember(history, selectedRange) {
        history.inWindow(selectedRange.totalMinutes, System.currentTimeMillis())
    }
    if (points.size < 2) {
        SurfaceCard {
            Text(
                if (points.isEmpty()) "No measurements in this range. Tracking runs for armed plans and demo holdings."
                else "Collecting quotes every five minutes. Two measurements are needed.",
                modifier = Modifier.padding(14.dp), color = ExitPlanColors.TextSecondary, fontSize = 13.sp,
            )
            ChartRangeSelector(selectedRange, onSelectRange)
        }
        return
    }
    val targetPoints = remember(points) { points.map { it.costPct } }

    // Smooth curve morphing between timeframe ranges
    val targetResampled = remember(targetPoints) { resampleSeries(targetPoints) }
    var fromResampled by remember { mutableStateOf(targetResampled) }
    val morphProgress = remember { Animatable(1f) }
    val targetMaxVal = maxOf(targetPoints.maxOrNull() ?: 10.0, thresholdPct ?: 0.0, 5.0) * 1.18
    val maxValAnim = remember { Animatable(targetMaxVal.toFloat()) }

    LaunchedEffect(targetResampled) {
        val snapshot = List(MORPH_SAMPLES) { i ->
            val a = fromResampled[i]
            val b = targetResampled[i]
            a + (b - a) * morphProgress.value.toDouble()
        }
        fromResampled = snapshot
        morphProgress.snapTo(0f)
        morphProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 460f,
            ),
        )
    }

    LaunchedEffect(targetMaxVal) {
        maxValAnim.animateTo(
            targetValue = targetMaxVal.toFloat(),
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 460f,
            ),
        )
    }

    val maxData = targetPoints.maxOrNull() ?: 10.0
    val minData = targetPoints.minOrNull() ?: 0.0

    var scrubbedIndex by remember(targetPoints, selectedRange) { mutableStateOf<Int?>(null) }

    val activeIdx = (scrubbedIndex ?: targetPoints.lastIndex).coerceIn(0, targetPoints.lastIndex)
    val activeValue = targetPoints[activeIdx]
    val activeColor = exitCostColor(activeValue)
    val delta = targetPoints.last() - targetPoints.first()
    val timeLabel = measuredTime(points[activeIdx].ts)

    SurfaceCard {
        Column(modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatExitCost(activeValue),
                        color = activeColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    StatusBadge(
                        text = if (scrubbedIndex != null) {
                            timeLabel
                        } else {
                            val sign = if (delta >= 0) "+" else "−"
                            "$sign${String.format(Locale.US, "%.1f", abs(delta))} pts · ${selectedRange.badgeSuffix}"
                        },
                        tint = if (scrubbedIndex != null) {
                            ExitPlanColors.SoftButtonText
                        } else if (delta > 0.5) {
                            ExitPlanColors.Red
                        } else {
                            ExitPlanColors.Green
                        },
                        background = if (scrubbedIndex != null) {
                            ExitPlanColors.SoftButtonBg
                        } else if (delta > 0.5) {
                            ExitPlanColors.RedSoftBg
                        } else {
                            ExitPlanColors.GreenSoftBg
                        },
                    )
                }

                if (thresholdPct != null) {
                    Text(
                        text = "Alert ${thresholdPct.toInt()}%",
                        color = ExitPlanColors.Orange,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Full-bleed edge-to-edge touch-scrubbable Canvas with smooth curve morphing
            Canvas(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(136.dp)
                    .pointerInput(targetPoints) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val maxIdx = (targetPoints.size - 1).coerceAtLeast(1)

                            fun indexForX(x: Float): Int {
                                val frac = (x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                return (frac * maxIdx).roundToInt().coerceIn(0, maxIdx)
                            }

                            var lastIdx = indexForX(down.position.x)
                            scrubbedIndex = lastIdx
                            view.triggerHaptic(HapticStyle.Tick)

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = abs(change.position.x - down.position.x)
                                if (dx > 4.dp.toPx()) {
                                    change.consume()
                                }
                                val nextIdx = indexForX(change.position.x)
                                if (nextIdx != lastIdx) {
                                    lastIdx = nextIdx
                                    scrubbedIndex = nextIdx
                                    view.triggerHaptic(HapticStyle.Tick)
                                }
                            }
                            scrubbedIndex = null
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val maxVal = maxValAnim.value.toDouble().coerceAtLeast(1.0)
                val t = morphProgress.value.toDouble()

                fun yFor(v: Double): Float {
                    val normalized = (v / maxVal).toFloat().coerceIn(0f, 1f)
                    return h - (normalized * (h - 20f)) - 10f
                }

                // Subtle horizontal guide lines edge-to-edge
                listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
                    val y = h * fraction
                    drawLine(
                        color = ExitPlanColors.Divider.copy(alpha = 0.6f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f,
                    )
                }

                // Alert threshold dashed line edge-to-edge
                if (thresholdPct != null) {
                    val ty = yFor(thresholdPct)
                    drawLine(
                        color = ExitPlanColors.Orange.copy(alpha = 0.85f),
                        start = Offset(0f, ty),
                        end = Offset(w, ty),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )
                }

                val stepX = w / (MORPH_SAMPLES - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()

                var prevX = 0f
                var prevY = 0f
                for (idx in 0 until MORPH_SAMPLES) {
                    val value = fromResampled[idx] + (targetResampled[idx] - fromResampled[idx]) * t
                    val x = idx * stepX
                    val y = yFor(value)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        val midX = (prevX + x) / 2f
                        linePath.cubicTo(midX, prevY, midX, y, x, y)
                        fillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                    prevX = x
                    prevY = y
                }
                fillPath.lineTo(w, h)
                fillPath.close()

                val strokeColor = exitCostColor(targetPoints.last())
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(strokeColor.copy(alpha = 0.26f), Color.Transparent),
                    ),
                )
                drawPath(
                    path = linePath,
                    color = strokeColor,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                val fracX = activeIdx.toFloat() / (targetPoints.size - 1).coerceAtLeast(1).toFloat()
                val activeX = (fracX * w).coerceIn(7f, w - 7f)
                val activeY = yFor(activeValue)
                if (scrubbedIndex != null) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(activeX, 0f),
                        end = Offset(activeX, h),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    )
                    drawCircle(color = activeColor.copy(alpha = 0.28f), radius = 15f, center = Offset(activeX, activeY))
                    drawCircle(color = Color.White, radius = 7f, center = Offset(activeX, activeY))
                    drawCircle(color = activeColor, radius = 4.5f, center = Offset(activeX, activeY))
                } else {
                    drawCircle(color = strokeColor.copy(alpha = 0.25f), radius = 12f, center = Offset(activeX, activeY))
                    drawCircle(color = strokeColor, radius = 5f, center = Offset(activeX, activeY))
                }
            }

            // X-axis captions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(measuredTime(points.first().ts), color = ExitPlanColors.TextMuted, fontSize = 11.sp)
                Text(
                    text = "Low ${formatExitCost(minData)} · Peak ${formatExitCost(maxData)}",
                    color = ExitPlanColors.TextMuted,
                    fontSize = 10.sp,
                )
                Text(measuredTime(points.last().ts), color = ExitPlanColors.TextSecondary, fontSize = 11.sp)
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = ExitPlanColors.Divider.copy(alpha = 0.65f),
            )

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                ChartRangeSelector(
                    selected = selectedRange,
                    onSelect = onSelectRange,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Spot by",
                        color = ExitPlanColors.TextMuted,
                        fontSize = 10.sp,
                    )
                    CoinGeckoApiLogo(height = 13.dp)
                }
            }
        }
    }
}

@Composable
private fun ContractSafetyRow(position: TokenPosition) {
    val sec = position.security
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Contract safety",
                color = ExitPlanColors.TextSecondary,
                fontSize = 13.sp,
            )
            Text(
                text = sec.gtScore?.let { "GT score $it/100" } ?: "GT score unknown",
                color = if (sec.gtScore == null) ExitPlanColors.TextSecondary else if (sec.gtScore < 55) ExitPlanColors.Red else ExitPlanColors.Green,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusBadge(
                text = if (sec.mintAuthorityActive == null) "Mint unknown" else if (sec.mintAuthorityActive) "Mint active" else "Mint revoked",
                tint = if (sec.mintAuthorityActive == null) ExitPlanColors.TextSecondary else if (sec.mintAuthorityActive) ExitPlanColors.Red else ExitPlanColors.Green,
                background = if (sec.mintAuthorityActive == null) ExitPlanColors.Background else if (sec.mintAuthorityActive) ExitPlanColors.RedSoftBg else ExitPlanColors.GreenSoftBg,
            )
            StatusBadge(
                text = if (sec.freezeAuthorityActive == null) "Freeze unknown" else if (sec.freezeAuthorityActive) "Freeze active" else "Freeze revoked",
                tint = if (sec.freezeAuthorityActive == null) ExitPlanColors.TextSecondary else if (sec.freezeAuthorityActive) ExitPlanColors.Red else ExitPlanColors.Green,
                background = if (sec.freezeAuthorityActive == null) ExitPlanColors.Background else if (sec.freezeAuthorityActive) ExitPlanColors.RedSoftBg else ExitPlanColors.GreenSoftBg,
            )
            if (sec.isHoneypot == true) {
                StatusBadge(
                    text = "Honeypot",
                    tint = ExitPlanColors.Red,
                    background = ExitPlanColors.RedSoftBg,
                )
            }
        }
    }
}

@Composable
private fun BuySellPressureRow(buys: Int, sells: Int) {
    val total = (buys + sells).coerceAtLeast(1)
    val buyFraction = buys.toFloat() / total.toFloat()

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Trades (last 1h)",
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = ExitPlanColors.Green, fontWeight = FontWeight.SemiBold)) {
                            append("$buys buys")
                        }
                        append(" / ")
                        withStyle(SpanStyle(color = ExitPlanColors.Red, fontWeight = FontWeight.SemiBold)) {
                            append("$sells sells")
                        }
                    },
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                )
            }
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(ExitPlanShapes.Pill),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(buyFraction.coerceAtLeast(0.05f))
                        .fillMaxSize()
                        .background(ExitPlanColors.Green),
                )
                Box(
                    modifier = Modifier
                        .weight((1f - buyFraction).coerceAtLeast(0.05f))
                        .fillMaxSize()
                        .background(ExitPlanColors.Red),
                )
            }
        }
        HorizontalDivider(color = ExitPlanColors.Divider)
    }
}

@Composable
private fun PlanSummaryCard(
    plan: ExitPlanConfig?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExitPlanShapes.Card)
            .background(ExitPlanColors.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(
            icon = LineIcon.Shield,
            tint = if (plan?.armed == true) ExitPlanColors.Green else ExitPlanColors.SoftButtonText,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (plan?.armed == true) "Exit plan armed" else "No exit plan yet",
                color = ExitPlanColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (plan?.armed == true) {
                    val tp = plan.takeProfitSteps.firstOrNull { it.enabled }
                    val tpText = tp?.let { " · ${it.multiplier.toInt()}× sell ${it.sellPct}%" }.orEmpty()
                    "Warn above ${plan.maxExitCostPct}% cost · liq −${plan.liquidityDropPct}%$tpText"
                } else {
                    "Set exit cost & liquidity alerts with 1-tap Seeker sell"
                },
                color = ExitPlanColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Text(
            text = if (plan?.armed == true) "Edit" else "Set up",
            color = ExitPlanColors.SoftButtonText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun measuredTime(ts: Long): String =
    java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(ts))

private fun formatTokenPrice(priceUsd: Double): String = when {
    priceUsd <= 0.0 -> "$0.00"
    priceUsd < 0.001 -> String.format(Locale.US, "$%.6f", priceUsd)
    priceUsd < 1.0 -> String.format(Locale.US, "$%.4f", priceUsd)
    else -> String.format(Locale.US, "$%,.2f", priceUsd)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TokenActionsSheet(
    position: TokenPosition,
    onRefresh: () -> Unit,
    onOpenLink: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val toast = LocalToastController.current
    var copiedMint by remember(position.mint) { mutableStateOf(false) }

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
                text = "${position.symbol} · ${position.name}",
                color = ExitPlanColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
            HorizontalDivider(color = ExitPlanColors.Divider.copy(alpha = 0.75f))

            SheetListItem(
                icon = LineIcon.Copy,
                title = if (copiedMint) "Mint address copied" else "Copy mint address",
                subtitle = "${position.mint.take(6)}…${position.mint.takeLast(6)}",
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("${position.symbol} mint", position.mint))
                    copiedMint = true
                    toast.show("${position.symbol} mint copied", tone = FeedbackTone.Success)
                },
            )
            SheetListItem(
                icon = LineIcon.Refresh,
                title = "Refresh live quotes",
                subtitle = "Re-fetch CoinGecko pools & exit quotes",
                hapticStyle = HapticStyle.Tick,
                onClick = {
                    onRefresh()
                    onDismiss()
                },
            )
            SheetListItem(
                icon = LineIcon.ExternalLink,
                title = "View on Solscan",
                subtitle = "Inspect token holders & transfers",
                onClick = {
                    onOpenLink(
                        Uri.parse("https://solscan.io/token").buildUpon().appendPath(position.mint).build(),
                    )
                },
            )
            SheetListItem(
                icon = LineIcon.ExternalLink,
                title = "View on GeckoTerminal",
                titleContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "View on",
                            color = ExitPlanColors.TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        GeckoTerminalLogo(height = 16.dp)
                    }
                },
                subtitle = "Open CoinGecko onchain pool chart",
                showDivider = false,
                onClick = {
                    onOpenLink(
                        Uri.parse("https://www.geckoterminal.com/solana/tokens")
                            .buildUpon().appendPath(position.mint).build(),
                    )
                },
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 960, showBackground = true)
@Composable
private fun TokenScreenPreview() {
    ExitPlanTheme {
        TokenScreen(
            position = SampleExitPlanData.positions.first(),
            plan = SampleExitPlanData.initialPlans[SampleExitPlanData.positions.first().mint],
            onOpenPlan = {},
            onSell = {},
        )
    }
}

package app.exitplan.mobile.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.theme.ExitPlanColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class GlassTabItem(
    val id: String,
    val label: String,
    val icon: LineIcon,
    val showDot: Boolean = false,
)

/**
 * Zero-recomposition Liquid Glass floating tab bar modeled after glisse's Segments engine.
 * All animation values (`xAnim`, `liftAnim`, `pointerXFraction`) are read exclusively inside
 * layout/graphicsLayer/draw lambdas so tab taps and drags run smoothly at 60/120fps.
 */
@Composable
fun LiquidGlassTabBar(
    items: List<GlassTabItem>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    backdropOriginInRoot: Offset = Offset.Zero,
) {
    if (items.isEmpty()) return

    val safeSelected = selectedIndex.coerceIn(0, items.lastIndex)
    val latestSelected by rememberUpdatedState(safeSelected)
    val latestOnSelect by rememberUpdatedState(onSelectIndex)

    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val barHeight = 54.dp
    val inset = 4.dp
    val pillHeight = barHeight - inset * 2
    val growXPx = with(density) { 14.dp.toPx() }
    val growYPx = with(density) { 10.dp.toPx() }
    val insetPx = with(density) { inset.toPx() }
    val pillHeightPx = with(density) { pillHeight.toPx() }
    val blurRadiusPx = with(density) { 26.dp.toPx() }
    val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null

    val xAnim = remember { Animatable(0f) }
    val liftAnim = remember { Animatable(0f) }

    val pointerXFractionState = remember { mutableFloatStateOf(0.5f) }
    val barOriginState = remember { mutableStateOf(Offset.Zero) }
    val backdropOriginState = rememberUpdatedState(backdropOriginInRoot)

    var isGesturing by remember { mutableStateOf(false) }
    var initializedSlot by remember { mutableFloatStateOf(0f) }

    val frostGrain = remember {
        var seed = 0x51A7F00DL
        List(120) {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val fx = ((seed ushr 33).toFloat() / Int.MAX_VALUE.toFloat()).coerceIn(0f, 1f)
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val fy = ((seed ushr 33).toFloat() / Int.MAX_VALUE.toFloat()).coerceIn(0f, 1f)
            val bright = (seed and 1L) == 0L
            Triple(fx, fy, bright)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 272.dp)
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val barWidthPx = with(density) { maxWidth.toPx() }
            val innerWidthPx = (barWidthPx - insetPx * 2f).coerceAtLeast(1f)
            val slotPx = innerWidthPx / items.size
            val slotDp = with(density) { slotPx.toDp() }
            val innerWidthDp = with(density) { innerWidthPx.toDp() }
            val maxOffsetPx = slotPx * (items.size - 1)

            // Sync position only when changed externally (never interrupts an active tap/drag glide)
            LaunchedEffect(safeSelected, slotPx) {
                val target = safeSelected * slotPx
                if (initializedSlot != slotPx) {
                    initializedSlot = slotPx
                    xAnim.snapTo(target)
                } else if (!isGesturing && abs(xAnim.targetValue - target) > 0.5f) {
                    xAnim.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = 750f,
                        ),
                    )
                }
            }

            // 1. Base floating frosted blur glass capsule
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        barOriginState.value = coords.positionInRoot()
                    }
                    .clip(CircleShape),
            ) {
                if (supportsBackdropBlur) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                renderEffect = BlurEffect(
                                    radiusX = blurRadiusPx,
                                    radiusY = blurRadiusPx,
                                    edgeTreatment = TileMode.Clamp,
                                )
                            }
                            .drawBehind {
                                val barOrigin = barOriginState.value
                                val bgOrigin = backdropOriginState.value
                                translate(
                                    left = -(barOrigin.x - bgOrigin.x),
                                    top = -(barOrigin.y - bgOrigin.y),
                                ) {
                                    drawLayer(backdropLayer)
                                }
                            },
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            ExitPlanColors.Surface.copy(alpha = if (supportsBackdropBlur) 0.78f else 0.98f),
                        ),
                ) {
                    val lift = liftAnim.value.coerceIn(0f, 1f)
                    val r = size.height / 2f
                    drawRoundRect(
                        color = ExitPlanColors.SurfaceElevated.copy(alpha = 0.14f),
                        cornerRadius = CornerRadius(r, r),
                    )
                    val dotRadius = 0.6.dp.toPx()
                    frostGrain.forEach { (fx, fy, bright) ->
                        drawCircle(
                            color = if (bright) ExitPlanColors.TextPrimary.copy(alpha = 0.04f)
                                else ExitPlanColors.Background.copy(alpha = 0.035f),
                            radius = dotRadius,
                            center = Offset(fx * size.width, fy * size.height),
                        )
                    }
                    if (lift > 0.01f) {
                        val cx = (pointerXFractionState.floatValue * size.width).coerceIn(0f, size.width)
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ExitPlanColors.Primary.copy(alpha = 0.13f * lift),
                                    ExitPlanColors.SoftButtonText.copy(alpha = 0.04f * lift),
                                    Color.Transparent,
                                ),
                                center = Offset(cx, size.height * 0.5f),
                                radius = size.width * 0.60f,
                            ),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                    // Whisper-light glass edge
                    drawRoundRect(
                        color = ExitPlanColors.Divider,
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 0.6.dp.toPx()),
                    )
                }
            }

            // 2. Base muted tab row knocked out cleanly inside the sliding/lifted lens oval
            val lensMaskPath = remember { Path() }
            TabItemsRow(
                items = items,
                tint = ExitPlanColors.TextSecondary,
                filled = false,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inset)
                    .drawWithContent {
                        val curX = xAnim.value
                        val curLift = liftAnim.value.coerceIn(0f, 1.15f)
                        val sx = 1f + (growXPx / slotPx.coerceAtLeast(1f)) * curLift
                        val sy = 1f + (growYPx / pillHeightPx.coerceAtLeast(1f)) * curLift
                        val scaledW = slotPx * sx
                        val scaledH = pillHeightPx * sy
                        val left = (curX + slotPx / 2f) - scaledW / 2f
                        val top = (pillHeightPx / 2f) - scaledH / 2f
                        val r = scaledH / 2f
                        lensMaskPath.reset()
                        lensMaskPath.addRoundRect(
                            RoundRect(
                                left = left,
                                top = top,
                                right = left + scaledW,
                                bottom = top + scaledH,
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                        clipPath(lensMaskPath, clipOp = ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                    },
            )

            // 3. Sliding & lifting Liquid Glass Lens (all reads deferred to layout/draw phase)
            Box(
                modifier = Modifier
                    .padding(inset)
                    .offset { IntOffset(xAnim.value.roundToInt(), 0) }
                    .width(slotDp)
                    .height(pillHeight)
                    .graphicsLayer {
                        val curLift = liftAnim.value.coerceIn(0f, 1.15f)
                        scaleX = 1f + (growXPx / slotPx.coerceAtLeast(1f)) * curLift
                        scaleY = 1f + (growYPx / pillHeightPx.coerceAtLeast(1f)) * curLift
                        clip = true
                        shape = CircleShape
                    }
                    .drawBehind {
                        val lift = liftAnim.value.coerceIn(0f, 1f)
                        drawRect(color = lerp(ExitPlanColors.SoftButtonBg, ExitPlanColors.Primary, 0.12f * lift))
                    },
            ) {
                // Clipped bright & filled copy counter-translated by -xAnim.value
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val curLift = liftAnim.value.coerceIn(0f, 1.15f)
                            val clampedLift = curLift.coerceIn(0f, 1f)
                            val sx = 1f + (growXPx / slotPx.coerceAtLeast(1f)) * curLift
                            val sy = 1f + (growYPx / pillHeightPx.coerceAtLeast(1f)) * curLift
                            val opticalZoom = 1f + 0.045f * clampedLift
                            scaleX = opticalZoom / sx
                            scaleY = opticalZoom / sy
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    TabItemsRow(
                        items = items,
                        tint = ExitPlanColors.SoftButtonText,
                        filled = true,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .offset { IntOffset((-xAnim.value).roundToInt(), 0) }
                            .wrapContentWidth(align = Alignment.Start, unbounded = true)
                            .width(innerWidthDp)
                            .height(pillHeight),
                    )
                }

                // Soft glass lens rim (barely visible at rest, gently brightens when lifted)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val lift = liftAnim.value.coerceIn(0f, 1f)
                    val r = size.height / 2f
                    drawRoundRect(
                        color = ExitPlanColors.Primary.copy(alpha = 0.18f + 0.16f * lift),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = (0.6f + 0.35f * lift).dp.toPx()),
                    )
                    if (lift > 0.02f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    ExitPlanColors.SoftButtonText.copy(alpha = 0.18f * lift),
                                    Color.Transparent,
                                    ExitPlanColors.Primary.copy(alpha = 0.16f * lift),
                                ),
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
            }

            // 4. Unified touch handler: instant butter-smooth taps + hold/drag scrubbing
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size, slotPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downX = down.position.x
                            val downIndex = ((downX - insetPx) / slotPx)
                                .toInt()
                                .coerceIn(0, items.lastIndex)
                            val anchorX = downIndex * slotPx

                            isGesturing = true
                            pointerXFractionState.floatValue = (downX / barWidthPx).coerceIn(0f, 1f)
                            var moved = false
                            var lifted = false
                            var lastHoverIndex = downIndex
                            var currentTargetX = anchorX

                            // Delay full lens lift slightly so quick taps glide cleanly without jarring bounce
                            val holdLiftJob: Job = scope.launch {
                                delay(90)
                                lifted = true
                                liftAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.84f,
                                        stiffness = 620f,
                                    ),
                                )
                            }

                            var releasedOnBar = true
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val y = change.position.y
                                    releasedOnBar = moved || (y >= -24.dp.toPx() && y <= size.height + 24.dp.toPx())
                                    break
                                }
                                val dx = change.position.x - downX
                                pointerXFractionState.floatValue = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                                if (!moved && abs(dx) > 6.dp.toPx()) {
                                    moved = true
                                    holdLiftJob.cancel()
                                    if (!lifted) {
                                        lifted = true
                                        scope.launch {
                                            liftAnim.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.84f,
                                                    stiffness = 680f,
                                                ),
                                            )
                                        }
                                    }
                                }
                                if (moved) {
                                    change.consume()
                                    currentTargetX = (anchorX + dx).coerceIn(0f, maxOffsetPx)
                                    val hoverIdx = (currentTargetX / slotPx)
                                        .roundToInt()
                                        .coerceIn(0, items.lastIndex)
                                    if (hoverIdx != lastHoverIndex) {
                                        lastHoverIndex = hoverIdx
                                        view.triggerHaptic(HapticStyle.Tick)
                                    }
                                    scope.launch {
                                        xAnim.snapTo(currentTargetX)
                                    }
                                }
                            }

                            holdLiftJob.cancel()
                            isGesturing = false

                            val finalIndex = if (releasedOnBar) {
                                (currentTargetX / slotPx)
                                    .roundToInt()
                                    .coerceIn(0, items.lastIndex)
                            } else {
                                latestSelected
                            }

                            val finalX = finalIndex * slotPx
                            if (releasedOnBar && finalIndex != latestSelected) {
                                if (!moved) view.triggerHaptic(HapticStyle.Tick)
                                latestOnSelect(finalIndex)
                            }

                            // Single smooth glide to final slot (no competing LaunchedEffect cancellation)
                            scope.launch {
                                xAnim.animateTo(
                                    targetValue = finalX,
                                    animationSpec = spring(
                                        dampingRatio = 0.86f,
                                        stiffness = 780f,
                                    ),
                                )
                            }
                            if (lifted || liftAnim.value > 0.001f) {
                                scope.launch {
                                    liftAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.86f,
                                            stiffness = 680f,
                                        ),
                                    )
                                }
                            }
                        }
                    },
            )
        }
    }
}

@Composable
private fun TabItemsRow(
    items: List<GlassTabItem>,
    tint: Color,
    filled: Boolean,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Box {
                    Glyph(
                        icon = item.icon,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                        filled = filled,
                    )
                    if (item.showDot) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ExitPlanColors.Red),
                        )
                    }
                }
                Text(
                    text = item.label,
                    color = tint,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = fontWeight,
                    maxLines = 1,
                )
            }
        }
    }
}

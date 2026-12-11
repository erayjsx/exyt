package app.exitplan.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.theme.ExitPlanColors
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong

enum class FeedbackTone(val foreground: Color, val background: Color) {
    Info(ExitPlanColors.SoftButtonText, ExitPlanColors.SoftButtonBg),
    Success(ExitPlanColors.Green, ExitPlanColors.GreenSoftBg),
    Warning(ExitPlanColors.Orange, ExitPlanColors.OrangeSoftBg),
    Error(ExitPlanColors.Red, ExitPlanColors.RedSoftBg),
}

fun AlertSeverity.feedbackTone(): FeedbackTone = when (this) {
    AlertSeverity.Critical -> FeedbackTone.Error
    AlertSeverity.Warning -> FeedbackTone.Warning
    AlertSeverity.Info -> FeedbackTone.Info
}

data class ToastMessage(
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val tone: FeedbackTone = FeedbackTone.Info,
    val icon: LineIcon = when (tone) {
        FeedbackTone.Success -> LineIcon.Check
        FeedbackTone.Warning, FeedbackTone.Error -> LineIcon.Warning
        FeedbackTone.Info -> LineIcon.Bell
    },
    val durationMs: Long = 3200L,
)

@Stable
class ToastController {
    private val nextId = AtomicLong(1L)
    var current by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(
        title: String,
        subtitle: String? = null,
        tone: FeedbackTone = FeedbackTone.Info,
        icon: LineIcon? = null,
        durationMs: Long = 3200L,
    ) {
        val resolvedIcon = icon ?: when (tone) {
            FeedbackTone.Success -> LineIcon.Check
            FeedbackTone.Warning, FeedbackTone.Error -> LineIcon.Warning
            FeedbackTone.Info -> LineIcon.Bell
        }
        current = ToastMessage(
            id = nextId.getAndIncrement(),
            title = title,
            subtitle = subtitle,
            tone = tone,
            icon = resolvedIcon,
            durationMs = durationMs,
        )
    }

    fun dismiss() {
        current = null
    }
}

val LocalToastController = compositionLocalOf { ToastController() }

@Composable
fun ExytToastHost(
    controller: ToastController,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val toast = controller.current

    LaunchedEffect(toast?.id) {
        if (toast != null) {
            val haptic = when (toast.tone) {
                FeedbackTone.Success, FeedbackTone.Error -> HapticStyle.Confirm
                FeedbackTone.Warning, FeedbackTone.Info -> HapticStyle.Tick
            }
            view.triggerHaptic(haptic)
            delay(toast.durationMs)
            if (controller.current?.id == toast.id) {
                controller.dismiss()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
            ) { -it - 40 } + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(200),
            ) { -it - 40 } + fadeOut(tween(160)),
        ) {
            val shown = remember(toast?.id) { toast } ?: return@AnimatedVisibility
            val shape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(shape)
                    .background(Color(0xF2232632))
                    .border(1.dp, shown.tone.foreground.copy(alpha = 0.30f), shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { controller.dismiss() },
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FeedbackIcon(shown.icon, shown.tone, size = 32.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = shown.title,
                        color = ExitPlanColors.TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!shown.subtitle.isNullOrBlank()) {
                        Text(
                            text = shown.subtitle,
                            color = ExitPlanColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackIcon(icon: LineIcon, tone: FeedbackTone, size: Dp = 36.dp) {
    Box(Modifier.size(size).background(tone.background, CircleShape), contentAlignment = Alignment.Center) {
        Glyph(icon, tone.foreground, Modifier.size(size * 0.48f))
    }
}

@Composable
fun FeedbackCard(
    title: String,
    message: String,
    icon: LineIcon,
    tone: FeedbackTone,
    modifier: Modifier = Modifier,
) {
    SurfaceCard(modifier) {
        Row(
            modifier = Modifier.padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeedbackIcon(icon, tone)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = ExitPlanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(message, color = ExitPlanColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
fun FullScreenStateView(
    title: String,
    message: String,
    icon: LineIcon,
    tone: FeedbackTone,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    primaryLabel: String? = null,
    onPrimaryClick: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    val pulse by rememberInfiniteTransition(label = "state_aura").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tone.foreground.copy(alpha = 0.14f + 0.04f * pulse),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.34f),
                    radius = size.width * 0.68f,
                ),
                radius = size.width * 0.68f,
                center = Offset(size.width * 0.5f, size.height * 0.34f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.85f))

            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(84.dp),
                        color = tone.foreground,
                        trackColor = tone.background,
                        strokeWidth = 3.dp,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(tone.background)
                        .border(1.dp, tone.foreground.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(icon, tone.foreground, Modifier.size(28.dp))
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = title,
                color = ExitPlanColors.TextPrimary,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = message,
                color = ExitPlanColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            Spacer(Modifier.weight(1.15f))

            if (primaryLabel != null && onPrimaryClick != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExitPlanButton(
                        label = primaryLabel,
                        variant = ExitPlanButtonVariant.Primary,
                        fullWidth = true,
                        uppercase = true,
                        onClick = onPrimaryClick,
                    )
                    if (secondaryLabel != null && onSecondaryClick != null) {
                        ExitPlanButton(
                            label = secondaryLabel,
                            variant = ExitPlanButtonVariant.Secondary,
                            fullWidth = true,
                            onClick = onSecondaryClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackSheetHeading(title: String, message: String, icon: LineIcon, tone: FeedbackTone) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeedbackIcon(icon, tone, size = 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = ExitPlanColors.TextPrimary, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
            Text(message, color = ExitPlanColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
fun FeedbackSheetCenterHeading(
    title: String,
    message: String,
    icon: LineIcon,
    tone: FeedbackTone,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(tone.background)
                .border(1.dp, tone.foreground.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, tone.foreground, Modifier.size(26.dp))
        }
        Text(
            text = title,
            color = ExitPlanColors.TextPrimary,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            color = ExitPlanColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismiss() },
        sheetState = sheetState,
        sheetGesturesEnabled = dismissible,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = dismissible,
            shouldDismissOnClickOutside = dismissible,
        ),
        containerColor = ExitPlanColors.Surface,
        contentColor = ExitPlanColors.TextPrimary,
        dragHandle = {
            if (dismissible) {
                Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(30.dp, 3.dp).background(ExitPlanColors.TextMuted, CircleShape))
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

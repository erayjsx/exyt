package app.exitplan.mobile.ui.components

import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.R
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanShapes
import app.exitplan.mobile.ui.theme.RubikFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class LineIcon(
    val data: String,
    val filledData: String? = null,
    val alwaysFilled: Boolean = false,
) {
    Star("M12 3L14.7 8.5L21 9.4L16.5 13.8L17.6 20L12 17.1L6.4 20L7.5 13.8L3 9.4L9.3 8.5Z"),
    Wallet("M19 6H5Q3 6 3 8V16Q3 18 5 18H19Q21 18 21 16V8Q21 6 19 6ZM16 13H18"),
    Eye("M2 12S5.5 5 12 5S22 12 22 12S18.5 19 12 19S2 12 2 12ZM15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12Z"),
    EyeOff("M3 3L21 21M10 5.3Q11 5 12 5C18.5 5 22 12 22 12Q20.9 14 19 15.7M6.2 6.2Q3.6 8.2 2 12S5.5 19 12 19Q15 19 17.6 17.6"),
    ArrowUp("M6 11L12 5L18 11M12 5V19"),
    ArrowLeft("M11 6L5 12L11 18M5 12H19"),
    Plus("M5 12H19M12 5V19"),
    Close("M6 6L18 18M18 6L6 18"),
    ChevronDown("M7 10L12 15L17 10"),
    ChevronRight("M10 7L15 12L10 17"),
    Warning("M12 3L22 21H2ZM12 9V13M12 17H12.1"),
    Shield("M12 3L19 6V11C19 16 15.8 19.6 12 21C8.2 19.6 5 16 5 11V6L12 3Z"),
    Check("M5 13L9.5 17.5L19 7"),
    Refresh("M20 12A8 8 0 1 1 17.6 6.3M20 4V9H15"),
    Home(
        data = "M4 10L12 3L20 10V19Q20 20 19 20H15V13H9V20H5Q4 20 4 19Z",
        filledData = "M12 3L4 10V19Q4 20 5 20H9.5V14.5Q9.5 13.5 10.5 13.5H13.5Q14.5 13.5 14.5 14.5V20H19Q20 20 20 19V10L12 3Z",
    ),
    Bell(
        data = "M18 8A6 6 0 0 0 6 8C6 14 4 16 2 17H22C20 16 18 14 18 8ZM10 21H14",
        filledData = "M18 8A6 6 0 0 0 6 8C6 14 4 16 2.5 17.2Q2 17.7 2.8 18H21.2Q22 17.7 21.5 17.2C20 16 18 14 18 8ZM9.6 19.6A2.4 2.4 0 0 0 14.4 19.6H9.6Z",
    ),
    Person(
        data = "M16 8A4 4 0 1 1 8 8A4 4 0 1 1 16 8ZM4.5 20A8 8 0 0 1 19.5 20",
        filledData = "M12 4A4 4 0 1 0 12 12A4 4 0 1 0 12 4ZM4.5 20.2C4.5 16.3 7.9 14 12 14C16.1 14 19.5 16.3 19.5 20.2Q19.5 21 18.7 21H5.3Q4.5 21 4.5 20.2Z",
    ),
    Sliders("M4 7H20M4 17H20M9 4V10M15 14V20"),
    More(
        data = "M3.2 12A1.8 1.8 0 1 0 6.8 12A1.8 1.8 0 1 0 3.2 12ZM10.2 12A1.8 1.8 0 1 0 13.8 12A1.8 1.8 0 1 0 10.2 12ZM17.2 12A1.8 1.8 0 1 0 20.8 12A1.8 1.8 0 1 0 17.2 12Z",
        alwaysFilled = true,
    ),
    ExternalLink("M14 4H20V10M10 14L20 4M18 13V19Q18 20 17 20H5Q4 20 4 19V7Q4 6 5 6H11"),
    Copy("M9 9H19Q20 9 20 10V19Q20 20 19 20H9Q8 20 8 19V10Q8 9 9 9ZM5 15H4Q3 15 3 14V5Q3 4 4 4H14Q15 4 15 5V6"),
}

@Composable
fun Glyph(
    icon: LineIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 1.8f,
    filled: Boolean = false,
) {
    val filledPath = icon.filledData
    val useFill = icon.alwaysFilled || (filled && filledPath != null)
    val pathData = if (filled && filledPath != null) filledPath else icon.data
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            drawPath(
                path = path,
                color = tint,
                style = if (useFill) {
                    Fill
                } else {
                    Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                },
            )
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = ExitPlanColors.TextPrimary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        trailing?.invoke()
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ExitPlanShapes.Card)
            .background(ExitPlanColors.Surface),
        content = content,
    )
}

@Composable
fun SheetListItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: LineIcon? = null,
    iconTint: Color = ExitPlanColors.SoftButtonText,
    titleColor: Color = ExitPlanColors.TextPrimary,
    showDivider: Boolean = true,
    hapticStyle: HapticStyle = HapticStyle.Tap,
    titleContent: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    view.triggerHaptic(hapticStyle)
                    onClick()
                }
                .heightIn(min = 54.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
            } else if (icon != null) {
                Glyph(icon, iconTint, Modifier.size(19.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    Text(
                        text = title,
                        color = titleColor,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = ExitPlanColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Glyph(LineIcon.ChevronRight, ExitPlanColors.TextMuted, Modifier.size(14.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = ExitPlanColors.Divider.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
fun RowItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = ExitPlanColors.TextPrimary,
    subtitle: String? = null,
    showDivider: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = label,
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = ExitPlanColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
            Text(
                text = value,
                color = valueColor,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = ExitPlanColors.Divider)
        }
    }
}

enum class HapticStyle { Tap, Confirm, Tick }

fun View.triggerHaptic(style: HapticStyle = HapticStyle.Tap) {
    val constant = when (style) {
        HapticStyle.Tap -> HapticFeedbackConstants.CONTEXT_CLICK
        HapticStyle.Confirm -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        HapticStyle.Tick -> HapticFeedbackConstants.CLOCK_TICK
    }
    performHapticFeedback(constant)
}

enum class ExitPlanButtonVariant { Primary, Secondary, Destructive }

@Composable
fun ExitPlanButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ExitPlanButtonVariant = ExitPlanButtonVariant.Secondary,
    icon: LineIcon? = null,
    enabled: Boolean = true,
    fullWidth: Boolean = false,
    uppercase: Boolean = false,
) {
    val view = LocalView.current
    val background = when {
        !enabled -> ExitPlanColors.SurfaceElevated
        variant == ExitPlanButtonVariant.Primary -> ExitPlanColors.Primary
        variant == ExitPlanButtonVariant.Destructive -> ExitPlanColors.RedSoftBg
        else -> ExitPlanColors.SoftButtonBg
    }
    val tint = when {
        !enabled -> ExitPlanColors.TextMuted
        variant == ExitPlanButtonVariant.Primary -> Color.White
        variant == ExitPlanButtonVariant.Destructive -> ExitPlanColors.Red
        else -> ExitPlanColors.SoftButtonText
    }
    val hapticStyle = when (variant) {
        ExitPlanButtonVariant.Primary, ExitPlanButtonVariant.Destructive -> HapticStyle.Confirm
        ExitPlanButtonVariant.Secondary -> HapticStyle.Tap
    }

    Row(
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .height(38.dp)
            .clip(ExitPlanShapes.Button)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button) {
                view.triggerHaptic(hapticStyle)
                onClick()
            }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Glyph(icon, tint, Modifier.size(14.dp))
        }
        Text(
            text = if (uppercase) label.uppercase(Locale.US) else label,
            color = tint,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = if (uppercase) 0.6.sp else 0.sp,
            fontWeight = if (uppercase || variant == ExitPlanButtonVariant.Primary) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private object TokenImageCache {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun get(url: String): ImageBitmap? = synchronized(cache) { cache.get(url) }

    fun put(url: String, bitmap: ImageBitmap) = synchronized(cache) { cache.put(url, bitmap) }
}

private suspend fun loadTokenBitmap(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    TokenImageCache.get(url)?.let { return@withContext it }
    runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "image/*")
            setRequestProperty("User-Agent", "exyt-android/1.0")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val bytes = conn.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sampleSize > 160) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?.asImageBitmap()
            if (bmp != null) {
                TokenImageCache.put(url, bmp)
            }
            bmp
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

@Composable
fun TokenBadge(
    symbol: String,
    mark: String,
    backgroundColor: Color,
    imageUrl: String? = null,
    size: Dp = 28.dp,
) {
    var bitmap by remember(imageUrl) {
        mutableStateOf(imageUrl?.let { TokenImageCache.get(it) })
    }

    LaunchedEffect(imageUrl) {
        if (!imageUrl.isNullOrBlank() && bitmap == null) {
            bitmap = loadTokenBitmap(imageUrl)
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = symbol,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = mark,
                color = ExitPlanColors.TextPrimary,
                fontSize = if (mark.length > 2) (size.value * 0.31f).sp else (size.value * 0.56f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(ExitPlanShapes.SmallBadge)
            .background(background)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun TabTopBar(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ExitPlanColors.Background)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = ExitPlanColors.TextPrimary,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
fun AppBarIconButton(
    icon: LineIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = ExitPlanColors.TextPrimary,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(24.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 20.dp),
                onClickLabel = contentDescription,
                role = Role.Button,
            ) {
                view.triggerHaptic(HapticStyle.Tap)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, tint, Modifier.size(24.dp))
    }
}

@Composable
fun TopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ExitPlanColors.Background)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppBarIconButton(
            icon = LineIcon.ArrowLeft,
            contentDescription = "Back",
            onClick = onBack,
        )
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = ExitPlanColors.TextPrimary,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SplitUsdAmount(
    amountUsd: Double,
    hidden: Boolean = false,
    fontSize: TextUnit = 40.sp,
    lineHeight: TextUnit = 46.sp,
    modifier: Modifier = Modifier,
) {
    val formatted = remember(amountUsd) {
        val parts = String.format(Locale.US, "%,.2f", amountUsd).split(".")
        parts[0] to ".${parts[1]}"
    }
    Text(
        text = buildAnnotatedString {
            if (hidden) {
                append("$••••")
            } else {
                append("$${formatted.first}")
                withStyle(SpanStyle(color = ExitPlanColors.TextSecondary)) {
                    append(formatted.second)
                }
            }
        },
        modifier = modifier,
        color = ExitPlanColors.TextPrimary,
        fontSize = fontSize,
        lineHeight = lineHeight,
        letterSpacing = (-0.8).sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun ExytLogo(
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
    showName: Boolean = true,
) {
    val name = stringResource(R.string.app_name)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(height * 0.3f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.exyt_mark),
            contentDescription = if (showName) null else name,
            modifier = Modifier.size(width = height * (52f / 47f), height = height),
        )
        if (showName) {
            Text(
                text = name,
                color = Color.White,
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (height.value * 1.15f).sp,
                lineHeight = (height.value * 1.25f).sp,
                letterSpacing = 0.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun CoinGeckoApiLogo(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
) {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Image(
        painter = painterResource(R.drawable.coingecko_logo),
        contentDescription = "CoinGecko API",
        modifier = modifier.height(height).clickable { links.openUri("https://www.coingecko.com/en/api") },
        contentScale = ContentScale.Fit,
    )
}

@Composable
fun GeckoTerminalLogo(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
) {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Image(
        painter = painterResource(R.drawable.geckoterminal_logo),
        contentDescription = "GeckoTerminal",
        modifier = modifier.height(height).clickable { links.openUri("https://www.geckoterminal.com/") },
        contentScale = ContentScale.Fit,
    )
}

@Composable
fun PoweredByFooter(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    val imageWidth = modifier.clickable(onClickLabel = "CoinGecko API") {
        links.openUri("https://www.coingecko.com/en/api")
    }.widthIn(max = 200.dp).fillMaxWidth()
    Image(
        painter = painterResource(R.drawable.ic_splash_branding),
        contentDescription = "Powered by CoinGecko API and Seeker",
        modifier = if (compact) imageWidth.height(48.dp) else imageWidth.aspectRatio(2.5f),
        // The splash artwork has more transparent padding above the wordmarks.
        alignment = if (compact) BiasAlignment(0f, 0.3f) else Alignment.Center,
        contentScale = if (compact) ContentScale.Crop else ContentScale.Fit,
    )
}

@Composable
fun ContentPoweredByFooter(modifier: Modifier = Modifier) {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PoweredByFooter(compact = true)
        Text("On-chain data by GeckoTerminal ↗", fontSize = 12.sp, color = ExitPlanColors.TextSecondary,
            modifier = Modifier.clickable { links.openUri("https://www.geckoterminal.com/") }.padding(8.dp))
    }
}

fun exitCostColor(costPct: Double): Color = when {
    costPct >= 10.0 -> ExitPlanColors.Red
    costPct >= 5.0 -> ExitPlanColors.Orange
    else -> ExitPlanColors.Green
}

fun formatUsd(value: Double): String = String.format(Locale.US, "$%,.2f", value)

fun formatCompactUsd(value: Double): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "$%.2fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "$%.1fK", value / 1_000.0)
    else -> String.format(Locale.US, "$%.0f", value)
}

fun formatPctSigned(value: Double): String =
    if (value >= 0) String.format(Locale.US, "+%.1f%%", value)
    else String.format(Locale.US, "−%.1f%%", kotlin.math.abs(value))

fun formatExitCost(costPct: Double): String =
    String.format(Locale.US, "−%.1f%%", kotlin.math.abs(costPct))

fun formatLastUpdated(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (epochMs == null) return ""
    val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 15 -> "Updated just now"
        diffSec < 60 -> "Updated ${diffSec}s ago"
        diffSec < 3600 -> "Updated ${diffSec / 60}m ago"
        else -> "Updated ${diffSec / 3600}h ago"
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = ExitPlanShapes.SmallBadge,
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_x",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        ExitPlanColors.Surface,
                        ExitPlanColors.SurfaceElevated,
                        ExitPlanColors.Surface,
                    ),
                    start = Offset(progress * 320f, 0f),
                    end = Offset((progress + 1f) * 320f, 80f),
                ),
            ),
    )
}

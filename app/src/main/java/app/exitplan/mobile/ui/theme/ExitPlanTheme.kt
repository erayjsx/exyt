package app.exitplan.mobile.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.R

object ExitPlanColors {
    val Background = Color(0xFF15161B)
    val Surface = Color(0xFF1F2129)
    val SurfaceElevated = Color(0xFF252834)
    val Navigation = Color(0xFF181920)
    val Divider = Color(0xFF2A2D37)

    val Primary = Color(0xFF6C7BFF)
    val SoftButtonBg = Color(0xFF232843)
    val SoftButtonText = Color(0xFF8F9BFF)

    val TextPrimary = Color(0xFFF2F3F7)
    val TextSecondary = Color(0xFF8B8F9C)
    val TextMuted = Color(0xFF636877)

    val Red = Color(0xFFF0605D)
    val RedSoftBg = Color(0xFF2E1E24)
    val Orange = Color(0xFFF5A04A)
    val OrangeSoftBg = Color(0xFF2E261D)
    val Green = Color(0xFF3CCF8E)
    val GreenSoftBg = Color(0xFF1B2B27)
}

object ExitPlanShapes {
    val Card = RoundedCornerShape(14.dp)
    val Button = RoundedCornerShape(999.dp)
    val Pill = RoundedCornerShape(999.dp)
    val SmallBadge = RoundedCornerShape(6.dp)
}

val RubikFontFamily = FontFamily(
    Font(
        resId = R.font.rubik,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(300)),
    ),
    Font(
        resId = R.font.rubik,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.rubik,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.rubik,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.rubik,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        resId = R.font.rubik,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

private val ExitPlanColorScheme = darkColorScheme(
    primary = ExitPlanColors.Primary,
    onPrimary = Color.White,
    secondary = ExitPlanColors.SoftButtonText,
    onSecondary = ExitPlanColors.TextPrimary,
    background = ExitPlanColors.Background,
    onBackground = ExitPlanColors.TextPrimary,
    surface = ExitPlanColors.Surface,
    onSurface = ExitPlanColors.TextPrimary,
    surfaceVariant = ExitPlanColors.SurfaceElevated,
    onSurfaceVariant = ExitPlanColors.TextSecondary,
    outline = ExitPlanColors.Divider,
    error = ExitPlanColors.Red,
    onError = Color.White,
)

private val ExitPlanTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = RubikFontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = RubikFontFamily),
        displaySmall = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = 46.sp,
            letterSpacing = (-0.6).sp,
        ),
        headlineLarge = base.headlineLarge.copy(fontFamily = RubikFontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = RubikFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = RubikFontFamily),
        titleLarge = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        ),
        titleSmall = base.titleSmall.copy(fontFamily = RubikFontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = RubikFontFamily),
        bodyMedium = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelLarge = base.labelLarge.copy(fontFamily = RubikFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = RubikFontFamily),
        labelSmall = TextStyle(
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp,
        ),
    )
}

@Composable
fun ExitPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ExitPlanColorScheme,
        typography = ExitPlanTypography,
    ) {
        ProvideTextStyle(
            value = TextStyle(
                fontFamily = RubikFontFamily,
                color = ExitPlanColors.TextPrimary,
            ),
            content = content,
        )
    }
}

package app.exitplan.mobile.ui.onboarding

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.R
import app.exitplan.mobile.WalletUiState
import app.exitplan.mobile.ui.components.AnimatedAuraBackdrop
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.PoweredByFooter
import app.exitplan.mobile.ui.theme.ExitPlanColors
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import app.exitplan.mobile.ui.theme.RubikFontFamily

// The 288 dp system splash icon has 15% insets on both sides.
private val StartupLogoSize = 201.6.dp

@Composable
fun OnboardingScreen(
    walletState: WalletUiState,
    onConnectWallet: () -> Unit,
    onExploreDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
    ) {
        val logoCenter = maxHeight / 2 - WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        AnimatedAuraBackdrop(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                val top = (logoCenter - StartupLogoSize / 2)
                    .coerceIn(0.dp, (maxHeight - StartupLogoSize).coerceAtLeast(0.dp))
                StartupLogo(
                    showName = true,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = top),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Know your real exit.",
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 30.sp,
                    lineHeight = 35.sp,
                    letterSpacing = (-0.8).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "Real sell quotes, liquidity alerts, and 1-tap exits on Seeker.",
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp, bottom = 26.dp, start = 12.dp, end = 12.dp),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExitPlanButton(
                        label = if (walletState.isLoading) "Connecting…" else "Connect Seeker Wallet",
                        icon = LineIcon.Wallet,
                        variant = ExitPlanButtonVariant.Primary,
                        fullWidth = true,
                        uppercase = true,
                        enabled = !walletState.isLoading,
                        onClick = onConnectWallet,
                    )

                    ExitPlanButton(
                        label = "Explore demo wallet",
                        icon = LineIcon.Eye,
                        variant = ExitPlanButtonVariant.Secondary,
                        fullWidth = true,
                        enabled = !walletState.isLoading,
                        onClick = onExploreDemo,
                    )
                }

                PoweredByFooter(modifier = Modifier.padding(bottom = dimensionResource(R.dimen.splash_branding_bottom)))
            }
        }
    }
}

@Composable
fun SessionRestoreSplash(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ExitPlanColors.Background),
        contentAlignment = Alignment.Center,
    ) {
        StartupLogo()
        PoweredByFooter(
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = dimensionResource(R.dimen.splash_branding_bottom)),
        )
    }
}

@Composable
private fun StartupLogo(modifier: Modifier = Modifier, showName: Boolean = false) {
    val legacySplash = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val name = stringResource(R.string.app_name)
    Box(
        modifier = modifier.size(StartupLogoSize),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(if (legacySplash) R.drawable.exyt_mark else R.drawable.ic_launcher_foreground),
            contentDescription = if (showName) null else name,
            modifier = if (legacySplash) Modifier.size(width = 62.dp, height = 56.dp)
                else Modifier.fillMaxSize(),
        )
        if (showName) {
            Text(
                text = name,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                color = ExitPlanColors.TextPrimary,
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    ExitPlanTheme {
        OnboardingScreen(
            walletState = WalletUiState(isRestored = true),
            onConnectWallet = {},
            onExploreDemo = {},
        )
    }
}

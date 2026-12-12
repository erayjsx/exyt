package app.exitplan.mobile.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import app.exitplan.mobile.widget.ExitWidget
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.BuildConfig
import app.exitplan.mobile.WalletUiState
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.RowItem
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SheetListItem
import app.exitplan.mobile.ui.components.StatusBadge
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.theme.ExitPlanColors
import java.util.Locale

@Composable
fun ProfileTabContent(
    walletState: WalletUiState,
    isDemoMode: Boolean,
    hasSgt: Boolean,
    skrDomain: String?,
    skrBalance: Double,
    hasUnlimitedPlans: Boolean,
    armedPlansCount: Int,
    maxPlansFree: Int,
    minSkrForPro: Int,
    backendUrl: String,
    backendOnline: Boolean?,
    onOpenWallet: () -> Unit,
    onOpenServerSheet: () -> Unit,
    verified: Boolean,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
    onSendTestNotification: () -> Unit,
    onSimulateAlert: () -> Unit,
    modifier: Modifier = Modifier,
    onRegisterPush: (() -> Unit)? = null,
    pushNotice: String? = null,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier.fillMaxSize().background(ExitPlanColors.Background),
        contentPadding = PaddingValues(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ProfileWalletCard(
                state = walletState,
                isDemoMode = isDemoMode,
                skrDomain = skrDomain,
                onOpenWallet = onOpenWallet,
                verified = verified,
                onSignMessage = onSignMessage,
                onDisconnect = onDisconnect,
            )
        }

        item {
            SectionLabel("Seeker & SKR", modifier = Modifier.padding(bottom = 8.dp))
            SurfaceCard {
                RowItem(
                    label = "Seeker ID",
                    value = skrDomain ?: "Not linked",
                    valueColor = if (!skrDomain.isNullOrBlank()) ExitPlanColors.SoftButtonText else ExitPlanColors.TextMuted,
                )
                RowItem(
                    label = "Genesis Token",
                    value = if (isDemoMode) "Simulated" else if (hasSgt) "Verified" else "Not detected",
                    valueColor = if (hasSgt) ExitPlanColors.Green else ExitPlanColors.TextMuted,
                )
                RowItem(
                    label = "SKR balance",
                    value = formatSkrBalance(skrBalance) + if (isDemoMode) " (demo)" else "",
                    valueColor = if (skrBalance >= minSkrForPro) ExitPlanColors.TextPrimary else ExitPlanColors.TextSecondary,
                )
                RowItem(
                    label = "Exit plans",
                    subtitle = when {
                        hasSgt -> "Unlocked via Seeker Genesis Token"
                        hasUnlimitedPlans -> "Unlocked via $minSkrForPro+ SKR holdings"
                        else -> "Hold SGT or $minSkrForPro+ SKR for unlimited"
                    },
                    value = if (hasUnlimitedPlans) "Unlimited" else "$armedPlansCount / $maxPlansFree free",
                    valueColor = if (hasUnlimitedPlans) ExitPlanColors.Green else ExitPlanColors.TextPrimary,
                    showDivider = false,
                )
            }
        }

        if (onRegisterPush != null) {
            item {
                SurfaceCard {
                    SheetListItem(
                        title = "Enable push alerts",
                        subtitle = pushNotice ?: "Receive plan alerts on this device.",
                        icon = LineIcon.Bell,
                        onClick = onRegisterPush,
                        showDivider = false,
                    )
                }
            }
        }

        item {
            SectionLabel("Phone tools", modifier = Modifier.padding(bottom = 8.dp))
            SurfaceCard {
                SheetListItem(
                    title = "Test push delivery",
                    subtitle = "Receive a demo notification through Firebase.",
                    icon = LineIcon.Bell,
                    onClick = onSendTestNotification,
                )
                SheetListItem(
                    title = "Add home screen widget",
                    subtitle = "Starts with demo balances. Tap Refresh for new quotes.",
                    icon = LineIcon.Home,
                    onClick = {
                        if (!ExitWidget.pin(context)) {
                            Toast.makeText(context, "Long press Home → Widgets → exyt", Toast.LENGTH_LONG).show()
                        }
                    },
                    showDivider = !isDemoMode && walletState.address != null,
                )
                if (!isDemoMode && walletState.address != null) {
                    WidgetAccountChoice(walletState.address)
                }
            }
        }

        if (BuildConfig.DEBUG) {
            item {
                SectionLabel("Developer tools", modifier = Modifier.padding(bottom = 8.dp))
                SurfaceCard {
                    SheetListItem(
                        title = "Preview sell alert",
                        icon = LineIcon.ExternalLink,
                        onClick = onSimulateAlert,
                    )
                    SheetListItem(
                        title = "Backend API",
                        subtitle = backendUrl.removePrefix("https://").removePrefix("http://").ifBlank { null },
                        icon = LineIcon.Sliders,
                        showDivider = false,
                        onClick = onOpenServerSheet,
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                when (backendOnline) {
                                    true -> StatusBadge("Online", ExitPlanColors.Green, ExitPlanColors.GreenSoftBg)
                                    false -> StatusBadge("Offline", ExitPlanColors.Orange, ExitPlanColors.OrangeSoftBg)
                                    null -> Unit
                                }
                                Glyph(LineIcon.ChevronRight, ExitPlanColors.TextSecondary, Modifier.size(14.dp))
                            }
                        },
                    )
                }
            }
        }
        item { ContentPoweredByFooter() }
    }
}

@Composable
private fun ProfileWalletCard(
    state: WalletUiState,
    isDemoMode: Boolean,
    skrDomain: String?,
    onOpenWallet: () -> Unit,
    verified: Boolean,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val address = state.address
    val liveWallet = address != null && !isDemoMode

    SurfaceCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = !state.isLoading,
                    role = Role.Button,
                    onClickLabel = "Manage wallet",
                    onClick = onOpenWallet,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(42.dp).background(ExitPlanColors.SoftButtonBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(LineIcon.Wallet, ExitPlanColors.SoftButtonText, Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = when {
                        isDemoMode -> "Demo wallet"
                        liveWallet && !skrDomain.isNullOrBlank() -> skrDomain
                        liveWallet -> "Seeker wallet"
                        else -> "Connect wallet"
                    },
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        state.isLoading -> "Working…"
                        isDemoMode -> "demo.skr · Read-only"
                        address != null -> "${address.take(6)}…${address.takeLast(6)}"
                        else -> "Connect with Seeker"
                    },
                    color = ExitPlanColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            if (liveWallet) {
                Box(Modifier.size(7.dp).background(ExitPlanColors.Green, CircleShape))
            }
            Glyph(LineIcon.ChevronRight, ExitPlanColors.TextSecondary, Modifier.size(14.dp))
        }

        if (liveWallet) {
            HorizontalDivider(color = ExitPlanColors.Divider)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExitPlanButton(
                    label = if (verified) "Verified" else "Verify wallet",
                    enabled = !state.isLoading && !verified,
                    modifier = Modifier.weight(1f),
                    onClick = onSignMessage,
                )
                ExitPlanButton(
                    label = "Disconnect",
                    variant = ExitPlanButtonVariant.Destructive,
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f),
                    onClick = onDisconnect,
                )
            }
        }
    }
}

private fun formatSkrBalance(amount: Double): String = when {
    amount <= 0.0 -> "0 SKR"
    amount >= 1_000_000 -> String.format(Locale.US, "%.2fM SKR", amount / 1_000_000.0)
    amount >= 100 -> String.format(Locale.US, "%,.0f SKR", amount)
    else -> String.format(Locale.US, "%,.2f SKR", amount)
}

@Composable
private fun WidgetAccountChoice(wallet: String) {
    val context = LocalContext.current
    var usingWallet by remember(wallet) { mutableStateOf(ExitWidget.owner(context) == wallet) }
    SheetListItem(
        title = if (usingWallet) "Hide balances on widget" else "Show my balances on widget",
        subtitle = if (usingWallet) "Switch every exyt widget back to demo." else "Visible to anyone who can see your home screen.",
        icon = LineIcon.Eye,
        onClick = {
            val installed = ExitWidget.installed(context)
            val reset = ExitWidget.owner(context) == wallet
            if (installed) {
                ExitWidget.select(context, if (reset) null else wallet)
                usingWallet = !reset
            }
            val message = when {
                !installed -> "Add the widget first"
                reset -> "Demo widget enabled"
                else -> "Widget now shows your wallet"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        },
        showDivider = false,
    )
}

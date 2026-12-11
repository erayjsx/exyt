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
import androidx.compose.runtime.Composable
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
import app.exitplan.mobile.ui.components.SectionLabel
import app.exitplan.mobile.ui.components.SheetListItem
import app.exitplan.mobile.ui.components.StatusBadge
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.theme.ExitPlanColors

@Composable
fun ProfileTabContent(
    walletState: WalletUiState,
    isDemoMode: Boolean,
    backendUrl: String,
    backendOnline: Boolean?,
    onOpenWallet: () -> Unit,
    onOpenServerSheet: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
    onSendTestNotification: () -> Unit,
    onSimulateAlert: () -> Unit,
    modifier: Modifier = Modifier,
    onRegisterPush: (() -> Unit)? = null,
    pushNotice: String? = null,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(ExitPlanColors.Background),
        contentPadding = PaddingValues(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            ProfileWalletCard(
                state = walletState,
                isDemoMode = isDemoMode,
                onOpenWallet = onOpenWallet,
                onSignMessage = onSignMessage,
                onDisconnect = onDisconnect,
            )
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

        if (BuildConfig.DEBUG) {
            item {
                SectionLabel("Developer tools", modifier = Modifier.padding(bottom = 8.dp))
                SurfaceCard {
                    SheetListItem(
                        title = "Send test notification",
                        subtitle = "Sends a notification that opens the Sell screen.",
                        icon = LineIcon.Bell,
                        onClick = onSendTestNotification,
                    )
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
    onOpenWallet: () -> Unit,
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
                        isDemoMode -> "Read-only"
                        address != null -> "${address.take(4)}…${address.takeLast(4)}"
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
                if (BuildConfig.DEBUG) {
                    ExitPlanButton(
                        label = "Sign message",
                        enabled = !state.isLoading,
                        modifier = Modifier.weight(1f),
                        onClick = onSignMessage,
                    )
                }
                ExitPlanButton(
                    label = "Disconnect",
                    variant = ExitPlanButtonVariant.Destructive,
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f),
                    onClick = onDisconnect,
                )
            }
        }

        state.message?.let { message ->
            Text(
                text = message,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                color = ExitPlanColors.TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

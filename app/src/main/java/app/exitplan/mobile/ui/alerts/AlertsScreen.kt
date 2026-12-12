package app.exitplan.mobile.ui.alerts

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.exitplan.mobile.ui.components.ContentPoweredByFooter
import app.exitplan.mobile.ui.components.ExitPlanButton
import app.exitplan.mobile.ui.components.ExitPlanButtonVariant
import app.exitplan.mobile.ui.components.FeedbackCard
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.feedbackTone
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.theme.ExitPlanColors

@Composable
fun AlertsTabContent(
    alerts: List<ExitAlert>,
    locked: Boolean = false,
    onOpenToken: (mint: String) -> Unit,
    onQuickSell: (alert: ExitAlert) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(ExitPlanColors.Background),
        contentPadding = PaddingValues(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (alerts.isEmpty()) {
            item {
                FeedbackCard(
                    title = if (locked) "Private alerts" else "No alerts yet",
                    message = if (locked) "Open Profile and tap Verify wallet to load your plans and alerts." else "You’ll see alerts here when an active plan reaches a threshold.",
                    icon = LineIcon.Bell,
                    tone = FeedbackTone.Info,
                )
            }
        } else {
            items(alerts, key = { it.id }) { alert ->
                AlertCard(
                    alert = alert,
                    onInspect = { onOpenToken(alert.mint) },
                    onQuickSell = { onQuickSell(alert) },
                )
            }
        }

        item {
            ContentPoweredByFooter(Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun AlertCard(
    alert: ExitAlert,
    onInspect: () -> Unit,
    onQuickSell: () -> Unit,
) {
    val tone = alert.severity.feedbackTone()

    SurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open token details", onClick = onInspect)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).background(tone.foreground, CircleShape))
                    Text(
                        text = "${alert.symbol} · ${alert.severity.name}",
                        color = tone.foreground,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = alert.timeAgo,
                    color = ExitPlanColors.TextMuted,
                    fontSize = 11.sp,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = alert.title,
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (alert.detail.isNotBlank()) {
                    Text(
                        text = alert.detail,
                        color = ExitPlanColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Inspect token",
                        color = ExitPlanColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Glyph(LineIcon.ChevronRight, ExitPlanColors.TextMuted, Modifier.size(12.dp))
                }
                ExitPlanButton(
                    label = "Sell ${alert.suggestedSellPct}%",
                    icon = LineIcon.ArrowUp,
                    variant = if (alert.severity == AlertSeverity.Critical) {
                        ExitPlanButtonVariant.Primary
                    } else {
                        ExitPlanButtonVariant.Secondary
                    },
                    onClick = onQuickSell,
                )
            }
        }
    }
}

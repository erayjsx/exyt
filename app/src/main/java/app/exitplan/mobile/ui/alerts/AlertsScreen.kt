package app.exitplan.mobile.ui.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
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
import app.exitplan.mobile.ui.components.FeedbackIcon
import app.exitplan.mobile.ui.components.FeedbackTone
import app.exitplan.mobile.ui.components.Glyph
import app.exitplan.mobile.ui.components.LineIcon
import app.exitplan.mobile.ui.components.StatusBadge
import app.exitplan.mobile.ui.components.SurfaceCard
import app.exitplan.mobile.ui.components.feedbackTone
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.theme.ExitPlanColors

@Composable
fun AlertsTabContent(
    alerts: List<ExitAlert>,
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
                    title = "No alerts yet",
                    message = "You’ll see alerts here when an active plan reaches a threshold.",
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
        Row(
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open token details", onClick = onInspect)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FeedbackIcon(if (alert.severity == AlertSeverity.Info) LineIcon.Bell else LineIcon.Warning, tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge("${alert.symbol} · ${alert.severity.name}", tint = tone.foreground, background = tone.background)
                Text(
                    text = alert.title,
                    color = ExitPlanColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (alert.detail.isNotBlank()) {
                    Text(alert.detail, color = ExitPlanColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
            Glyph(LineIcon.ChevronRight, ExitPlanColors.TextMuted, Modifier.align(Alignment.CenterVertically).size(14.dp))
        }
        HorizontalDivider(color = ExitPlanColors.Divider)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = alert.timeAgo,
                modifier = Modifier.weight(1f),
                color = ExitPlanColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            ExitPlanButton(
                label = "Review ${alert.suggestedSellPct}% sale",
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

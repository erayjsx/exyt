package app.exitplan.mobile.widget

import app.exitplan.mobile.data.PositionsResponse
import java.util.Locale

data class WidgetSummary(val amount: String, val cost: String, val risk: String)

fun summarize(response: PositionsResponse): WidgetSummary {
    val quoted = response.positions.filter { it.hasQuote }
    val count = "${quoted.size}/${response.eligibleCount} quoted"
    val worst = quoted.maxByOrNull { it.exitCost100Pct }
        ?: return WidgetSummary(if (response.positions.isEmpty()) "No eligible tokens" else "No quotes", count, "Open exyt for details")
    val spot = quoted.sumOf { it.coinGeckoValueUsd }
    val exit = quoted.sumOf { it.exitProceedsUsd }
    val percent = if (spot > 0) (100 * (spot - exit) / spot).coerceAtLeast(0.0) else 0.0
    return WidgetSummary(
        String.format(Locale.US, "$%,.2f", exit),
        String.format(Locale.US, "Spot $%,.2f  ·  Cost %.1f%%", spot, percent),
        String.format(Locale.US, "%s  ·  %s %.1f%% cost", count, worst.symbol.take(10), worst.exitCost100Pct),
    )
}

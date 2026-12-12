package app.exitplan.mobile.widget

import app.exitplan.mobile.data.PositionsResponse
import java.util.Locale
import kotlin.math.roundToInt

data class WidgetSummary(
    val amount: String,
    val coverage: String,
    val spot: String = "",
    val cost: String = "",
    val proceedsPermille: Int? = null,
    val risk: String = "",
)

fun summarize(response: PositionsResponse): WidgetSummary {
    val quoted = response.positions.filter { it.hasQuote }
    val count = "${quoted.size}/${response.eligibleCount} quoted"
    val worst = quoted.maxByOrNull { it.exitCost100Pct }
        ?: return WidgetSummary(if (response.positions.isEmpty()) "No eligible tokens" else "No quotes", count, risk = "Open exyt for details")
    val spot = quoted.sumOf { it.coinGeckoValueUsd }
    val exit = quoted.sumOf { it.exitProceedsUsd }
    val percent = if (spot > 0) (100 * (spot - exit) / spot).coerceAtLeast(0.0) else 0.0
    return WidgetSummary(
        amount = String.format(Locale.US, "$%,.2f", exit),
        coverage = count,
        spot = String.format(Locale.US, "Spot $%,.2f", spot),
        cost = if (spot > 0) String.format(Locale.US, "Cost $%,.2f (%.1f%%)", (spot - exit).coerceAtLeast(0.0), percent) else "",
        proceedsPermille = if (spot > 0) ((exit / spot).coerceIn(0.0, 1.0) * 1000).roundToInt() else null,
        risk = String.format(Locale.US, "%s %.1f%% cost", worst.symbol.take(10), worst.exitCost100Pct),
    )
}

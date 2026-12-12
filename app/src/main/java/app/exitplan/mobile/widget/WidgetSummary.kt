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
    val exit = quoted.sumOf { it.exitProceedsUsd }
    val amount = String.format(Locale.US, "$%,.2f", exit)
    // A partial spot total is not comparable to the full quoted proceeds.
    if (quoted.any { !it.coinGeckoValueUsd.isFinite() || it.coinGeckoValueUsd <= 0 }) {
        return WidgetSummary(amount, count, risk = "Spot unavailable")
    }
    val spot = quoted.sumOf { it.coinGeckoValueUsd }
    val percent = (100 * (spot - exit) / spot).coerceAtLeast(0.0)
    return WidgetSummary(
        amount = amount,
        coverage = count,
        spot = String.format(Locale.US, "Spot $%,.2f", spot),
        cost = String.format(Locale.US, "Cost $%,.2f (%.1f%%)", (spot - exit).coerceAtLeast(0.0), percent),
        proceedsPermille = ((exit / spot).coerceIn(0.0, 1.0) * 1000).roundToInt(),
        risk = String.format(Locale.US, "%s %.1f%% cost", worst.symbol.take(10), worst.exitCost100Pct),
    )
}

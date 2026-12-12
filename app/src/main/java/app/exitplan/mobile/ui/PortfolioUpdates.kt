package app.exitplan.mobile.ui

import app.exitplan.mobile.data.TokenDetailResponse
import app.exitplan.mobile.ui.model.TokenPosition

internal fun PortfolioUiState.withTokenDetail(
    requested: TokenPosition?,
    detail: TokenDetailResponse,
): PortfolioUiState {
    val token = detail.position
    val current = positions.firstOrNull { it.mint == token.mint }
    // A portfolio refresh or simulated sale can finish while the detail request is in flight.
    if (current !== requested || (isDemoMode && current == null)) return this
    val updated = if (current == null) positions + token else positions.map {
        if (it.mint == token.mint) token else it
    }
    return copy(
        positions = updated,
        plans = if (detail.plan != null && token.mint !in plans) plans + (token.mint to detail.plan) else plans,
        // A single token cannot establish freshness for the entire portfolio.
        isStale = isStale || detail.stale,
    )
}

internal fun PortfolioUiState.afterDemoSale(reviewed: TokenPosition, pct: Int): PortfolioUiState? {
    if (!isDemoMode || pct !in 1..100) return null
    val token = positions.firstOrNull { it.mint == reviewed.mint } ?: return null
    if (token.rawBalance != reviewed.rawBalance || token.decimals != reviewed.decimals) return null
    val total = token.rawBalance.toBigIntegerOrNull() ?: return null
    val sold = token.rawAmountForPct(pct).toBigInteger()
    if (sold.signum() <= 0) return null
    // Subtract the exact quoted amount. Rounding the remaining fraction loses a raw unit.
    val remaining = total - sold
    val balance = remaining.toBigDecimal().movePointLeft(token.decimals).toDouble()
    val updated = positions.mapNotNull {
        when {
            it.mint != token.mint -> it
            remaining.signum() == 0 -> null
            else -> it.copy(
                rawBalance = remaining.toString(),
                balanceTokens = balance,
                coinGeckoValueUsd = balance * it.coinGeckoPriceUsd,
                exitProceedsUsd = 0.0,
                exitCost100Pct = 0.0,
                ladder = emptyList(),
                history = emptyList(),
                hasActiveAlert = false,
            )
        }
    }
    return copy(
        positions = updated,
        eligibleCount = updated.size,
        plans = if (remaining.signum() == 0) plans - token.mint else plans,
        alerts = alerts.filterNot { it.mint == token.mint },
    )
}

internal fun PortfolioUiState.lockPrivateData(): PortfolioUiState = copy(
    verified = false,
    plans = emptyMap(),
    alerts = emptyList(),
    positions = positions.map { it.copy(history = emptyList(), hasActiveAlert = false) },
    isRefreshing = false,
    isInitialLoading = false,
    statusNotice = "Session expired. Verify your wallet in Profile to access plans and alerts.",
)

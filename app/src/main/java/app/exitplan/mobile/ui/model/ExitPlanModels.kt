package app.exitplan.mobile.ui.model

import androidx.compose.ui.graphics.Color
import app.exitplan.mobile.ui.theme.ExitPlanColors
import java.math.BigInteger

enum class TriggerMode(val title: String, val description: String) {
    AlertAndSell(
        title = "Alert + 1-tap sell",
        description = "Notification opens Sell pre-filled for Seeker Wallet signing",
    ),
    AlertOnly(
        title = "Alert only",
        description = "Push warning without opening a pre-filled swap",
    ),
}

data class TakeProfitStep(
    val multiplier: Double,
    val sellPct: Int,
    val enabled: Boolean = true,
)

data class ExitPlanConfig(
    val mint: String,
    val armed: Boolean = true,
    val maxExitCostPct: Int = 10,
    val liquidityDropPct: Int = 25,
    val whaleAlertEnabled: Boolean = true,
    val takeProfitSteps: List<TakeProfitStep> = listOf(
        TakeProfitStep(multiplier = 2.0, sellPct = 25, enabled = true),
        TakeProfitStep(multiplier = 3.0, sellPct = 50, enabled = false),
    ),
    val defaultSellPct: Int = 25,
    val triggerMode: TriggerMode = TriggerMode.AlertAndSell,
)

data class ExitLadderSlice(
    val pct: Int,
    val exitCostPct: Double,
    val proceedsUsd: Double,
)

data class TokenSecurityInfo(
    val mintAuthorityActive: Boolean,
    val freezeAuthorityActive: Boolean,
    val isHoneypot: Boolean,
    val gtScore: Int,
) {
    val isRisky: Boolean
        get() = mintAuthorityActive || freezeAuthorityActive || isHoneypot || gtScore < 55
}

data class TokenPosition(
    val mint: String,
    val symbol: String,
    val name: String,
    val mark: String,
    val markColor: Color,
    val imageUrl: String? = null,
    val decimals: Int,
    val rawBalance: String,
    val balanceTokens: Double,
    val coinGeckoPriceUsd: Double,
    val coinGeckoValueUsd: Double,
    val exitProceedsUsd: Double,
    val exitCost100Pct: Double,
    val poolLiquidityUsd: Double,
    val liquidityChange6hPct: Double,
    val buys1h: Int,
    val sells1h: Int,
    val top10HoldersPct: Double,
    val security: TokenSecurityInfo,
    val ladder: List<ExitLadderSlice>,
    val exitCostHistory24h: List<Double>,
    val hasActiveAlert: Boolean = false,
) {
    fun rawAmountForPct(pct: Int): String {
        val total = rawBalance.toBigIntegerOrNull() ?: BigInteger.ZERO
        if (total <= BigInteger.ZERO) return "0"
        val clamped = pct.coerceIn(1, 100).toBigInteger()
        return total.multiply(clamped).divide(BigInteger.valueOf(100)).toString()
    }
}

enum class AlertSeverity { Critical, Warning, Info }

data class ExitAlert(
    val id: String,
    val mint: String,
    val symbol: String,
    val title: String,
    val detail: String,
    val timeAgo: String,
    val severity: AlertSeverity,
    val suggestedSellPct: Int,
)

object SampleExitPlanData {
    val positions: List<TokenPosition> = listOf(
        TokenPosition(
            mint = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU",
            symbol = "SAMO",
            name = "Samoyedcoin",
            mark = "S",
            markColor = Color(0xFF33284A),
            imageUrl = "https://coin-images.coingecko.com/coins/images/15051/large/IXeEj5e.png?1696514710",
            decimals = 9,
            rawBalance = "218400000000000",
            balanceTokens = 218_400.0,
            coinGeckoPriceUsd = 0.005819,
            coinGeckoValueUsd = 1270.88,
            exitProceedsUsd = 1113.29,
            exitCost100Pct = 12.4,
            poolLiquidityUsd = 142_400.0,
            liquidityChange6hPct = -31.0,
            buys1h = 19,
            sells1h = 68,
            top10HoldersPct = 43.8,
            security = TokenSecurityInfo(
                mintAuthorityActive = false,
                freezeAuthorityActive = true,
                isHoneypot = false,
                gtScore = 48,
            ),
            ladder = listOf(
                ExitLadderSlice(10, 1.9, 124.67),
                ExitLadderSlice(25, 4.6, 303.11),
                ExitLadderSlice(50, 7.8, 585.88),
                ExitLadderSlice(100, 12.4, 1113.29),
            ),
            exitCostHistory24h = listOf(4.8, 5.1, 5.0, 5.4, 6.2, 6.0, 6.9, 7.5, 8.3, 9.6, 11.2, 12.4),
            hasActiveAlert = true,
        ),
        TokenPosition(
            mint = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263",
            symbol = "BONK",
            name = "Bonk",
            mark = "B",
            markColor = Color(0xFF473316),
            imageUrl = "https://coin-images.coingecko.com/coins/images/28600/large/bonk.jpg?1696527587",
            decimals = 5,
            rawBalance = "16820000000000",
            balanceTokens = 168_200_000.0,
            coinGeckoPriceUsd = 0.00002251,
            coinGeckoValueUsd = 3786.90,
            exitProceedsUsd = 3518.03,
            exitCost100Pct = 7.1,
            poolLiquidityUsd = 1_840_000.0,
            liquidityChange6hPct = -8.4,
            buys1h = 142,
            sells1h = 129,
            top10HoldersPct = 24.5,
            security = TokenSecurityInfo(
                mintAuthorityActive = false,
                freezeAuthorityActive = false,
                isHoneypot = false,
                gtScore = 89,
            ),
            ladder = listOf(
                ExitLadderSlice(10, 0.9, 375.28),
                ExitLadderSlice(25, 2.2, 925.90),
                ExitLadderSlice(50, 4.3, 1812.03),
                ExitLadderSlice(100, 7.1, 3518.03),
            ),
            exitCostHistory24h = listOf(4.2, 4.5, 4.8, 4.7, 5.3, 5.9, 6.1, 6.4, 6.8, 6.6, 6.9, 7.1),
            hasActiveAlert = false,
        ),
        TokenPosition(
            mint = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
            symbol = "SKR",
            name = "Seeker",
            mark = "SKR",
            markColor = Color(0xFF232843),
            imageUrl = "https://coin-images.coingecko.com/coins/images/70974/large/seeker-logo.jpg?1764922774",
            decimals = 6,
            rawBalance = "4120000000",
            balanceTokens = 4_120.0,
            coinGeckoPriceUsd = 0.0445,
            coinGeckoValueUsd = 183.28,
            exitProceedsUsd = 181.08,
            exitCost100Pct = 1.2,
            poolLiquidityUsd = 3_420_000.0,
            liquidityChange6hPct = 4.2,
            buys1h = 96,
            sells1h = 54,
            top10HoldersPct = 19.1,
            security = TokenSecurityInfo(
                mintAuthorityActive = false,
                freezeAuthorityActive = false,
                isHoneypot = false,
                gtScore = 92,
            ),
            ladder = listOf(
                ExitLadderSlice(10, 0.2, 18.29),
                ExitLadderSlice(25, 0.4, 45.64),
                ExitLadderSlice(50, 0.7, 91.00),
                ExitLadderSlice(100, 1.2, 181.08),
            ),
            exitCostHistory24h = listOf(1.4, 1.3, 1.5, 1.3, 1.2, 1.1, 1.2, 1.3, 1.2, 1.1, 1.2, 1.2),
            hasActiveAlert = false,
        ),
    )

    val initialPlans: Map<String, ExitPlanConfig> = mapOf(
        positions[0].mint to ExitPlanConfig(
            mint = positions[0].mint,
            armed = true,
            maxExitCostPct = 10,
            liquidityDropPct = 25,
            whaleAlertEnabled = true,
            defaultSellPct = 25,
        ),
        positions[1].mint to ExitPlanConfig(
            mint = positions[1].mint,
            armed = true,
            maxExitCostPct = 10,
            liquidityDropPct = 20,
            whaleAlertEnabled = false,
            defaultSellPct = 25,
        ),
    )

    val alerts: List<ExitAlert> = listOf(
        ExitAlert(
            id = "alert-samo-liq",
            mint = positions[0].mint,
            symbol = "SAMO",
            title = "SAMO liquidity fell 31% in 6h",
            detail = "Exit cost reached 12.4% (above your 10% limit) · 68 sells vs 19 buys in 1h",
            timeAgo = "12 min ago",
            severity = AlertSeverity.Critical,
            suggestedSellPct = 25,
        ),
        ExitAlert(
            id = "alert-samo-whale",
            mint = positions[0].mint,
            symbol = "SAMO",
            title = "Top 10 holders rose to 43.8%",
            detail = "Freeze authority active · CoinGecko GT score 48/100",
            timeAgo = "48 min ago",
            severity = AlertSeverity.Warning,
            suggestedSellPct = 25,
        ),
        ExitAlert(
            id = "alert-bonk-cost",
            mint = positions[1].mint,
            symbol = "BONK",
            title = "BONK exit cost moved to 7.1%",
            detail = "Still below your 10% limit · 2× take-profit step armed for 25%",
            timeAgo = "3h ago",
            severity = AlertSeverity.Info,
            suggestedSellPct = 25,
        ),
    )

    fun severityColor(severity: AlertSeverity): Color = when (severity) {
        AlertSeverity.Critical -> ExitPlanColors.Red
        AlertSeverity.Warning -> ExitPlanColors.Orange
        AlertSeverity.Info -> ExitPlanColors.SoftButtonText
    }
}

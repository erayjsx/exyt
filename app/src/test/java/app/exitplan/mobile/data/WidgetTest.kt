package app.exitplan.mobile.data

import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.widget.summarize
import org.junit.Assert.*
import org.junit.Test

class WidgetTest {
    private val quoted = SampleExitPlanData.positions.first()
    private val unavailable = quoted.copy(ladder = emptyList(), exitProceedsUsd = 90000.0)
    private val payload = PositionsResponse(
        owner = "demo", hasSgt = false, positions = listOf(quoted, unavailable),
        eligibleCount = 28, plans = emptyMap(), stale = false,
    )

    @Test fun missingQuotesAreExcludedAndCoverageIsVisible() {
        val summary = summarize(payload)
        assertEquals("$1,113.29", summary.amount)
        assertEquals("1/28 quoted", summary.coverage)
        assertTrue(summary.risk.startsWith(quoted.symbol))
        assertTrue(summary.spot.startsWith("Spot $"))
        assertEquals("Cost $157.59 (12.4%)", summary.cost)
        assertEquals(876, summary.proceedsPermille)
    }

    @Test fun noSpotReferenceHidesTheBarAndCost() {
        val summary = summarize(payload.copy(positions = listOf(quoted.copy(coinGeckoValueUsd = 0.0))))
        assertNull(summary.proceedsPermille)
        assertTrue(summary.cost.isEmpty())
    }

    @Test fun partialSpotDataNeverProducesAnAggregateCost() {
        val other = quoted.copy(mint = "other", coinGeckoValueUsd = 0.0, exitProceedsUsd = 10.0)
        val summary = summarize(payload.copy(positions = listOf(quoted, other)))
        assertEquals("$1,123.29", summary.amount)
        assertEquals("2/28 quoted", summary.coverage)
        assertTrue(summary.spot.isEmpty() && summary.cost.isEmpty())
        assertNull(summary.proceedsPermille)
        assertEquals("Spot unavailable", summary.risk)
    }

    @Test fun missingDataIsDistinctFromAnEmptyWallet() {
        val missing = summarize(payload.copy(positions = listOf(unavailable)))
        assertEquals("No quotes", missing.amount)
        assertEquals("0/28 quoted", missing.coverage)
        assertTrue(missing.cost.isEmpty() && missing.spot.isEmpty())
        assertEquals("No eligible tokens", summarize(payload.copy(positions = emptyList())).amount)
    }
}

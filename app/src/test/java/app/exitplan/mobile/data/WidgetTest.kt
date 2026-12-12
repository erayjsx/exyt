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
        assertTrue(summary.risk.startsWith("1/28 quoted"))
        assertTrue(summary.cost.contains("12.4%"))
    }

    @Test fun missingDataIsDistinctFromAnEmptyWallet() {
        assertEquals("No quotes", summarize(payload.copy(positions = listOf(unavailable))).amount)
        assertEquals("No eligible tokens", summarize(payload.copy(positions = emptyList())).amount)
    }
}

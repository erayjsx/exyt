package app.exitplan.mobile.ui

import app.exitplan.mobile.data.TokenDetailResponse
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.SampleExitPlanData
import org.junit.Assert.*
import org.junit.Test

class PortfolioUpdatesTest {
    private val token = SampleExitPlanData.positions.first().copy(
        decimals = 1, rawBalance = "101", balanceTokens = 10.1, coinGeckoPriceUsd = 2.0,
    )
    private val demo = PortfolioUiState(
        positions = listOf(token), isDemoMode = true, lastUpdatedMs = 123,
        plans = mapOf(token.mint to ExitPlanConfig(token.mint)),
    )
    private val detail = TokenDetailResponse(token.copy(name = "Updated"), null, false)

    @Test fun saleSubtractsOnlyTheQuotedRawUnits() {
        val next = demo.afterDemoSale(token, 25)!!
        val remaining = next.positions.single()
        assertEquals("76", remaining.rawBalance)
        assertEquals(7.6, remaining.balanceTokens, 0.00001)
        assertEquals(15.2, remaining.coinGeckoValueUsd, 0.00001)
        assertFalse(remaining.hasQuote)
        assertEquals(demo.lastUpdatedMs, next.lastUpdatedMs)
        assertSame(next, next.withTokenDetail(token, detail))
    }

    @Test fun fullSaleRemovesPlanAndLateResponseCannotRestoreTheBalance() {
        val next = demo.afterDemoSale(token, 100)!!
        assertTrue(next.positions.isEmpty())
        assertTrue(next.plans.isEmpty())
        assertEquals(0, next.eligibleCount)
        assertSame(next, next.withTokenDetail(token, detail))
    }

    @Test fun onlyAnUnchangedDemoBalanceCanBeSold() {
        assertNull(demo.copy(isDemoMode = false).afterDemoSale(token, 25))
        assertNull(demo.afterDemoSale(token.copy(rawBalance = "100"), 25))
        assertNull(demo.afterDemoSale(token, 0))
        val dust = token.copy(rawBalance = "1")
        assertNull(demo.copy(positions = listOf(dust)).afterDemoSale(dust, 25))
    }

    @Test fun detailCannotMarkCachedPortfolioFresh() {
        val refreshed = demo.copy(isStale = true, backendOnline = false).withTokenDetail(token, detail)
        assertTrue(refreshed.isStale)
        assertEquals(false, refreshed.backendOnline)
        assertEquals(demo.lastUpdatedMs, refreshed.lastUpdatedMs)
        assertEquals("Updated", refreshed.positions.single().name)
        assertTrue(demo.withTokenDetail(token, detail.copy(stale = true)).isStale)
    }
}

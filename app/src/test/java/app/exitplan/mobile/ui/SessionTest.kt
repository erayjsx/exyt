package app.exitplan.mobile.ui

import app.exitplan.mobile.push.acceptsPush
import app.exitplan.mobile.push.walletTag
import app.exitplan.mobile.ui.model.SampleExitPlanData
import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    @Test fun expiryLocksPrivateStateButRetainsPublicQuotes() {
        val before = PortfolioUiState(
            positions = SampleExitPlanData.positions, plans = SampleExitPlanData.initialPlans,
            alerts = SampleExitPlanData.alerts, verified = true, positionsOwner = "wallet",
        )
        val after = before.lockPrivateData()
        assertFalse(after.verified)
        assertTrue(after.plans.isEmpty() && after.alerts.isEmpty())
        assertTrue(after.positions.all { it.history.isEmpty() && !it.hasActiveAlert })
        assertEquals(before.positions.map { it.ladder }, after.positions.map { it.ladder })
        assertEquals("wallet", after.positionsOwner)
    }

    @Test fun livePushMustMatchTheConnectedWallet() {
        val a = walletTag("a")
        assertEquals("ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb", a)
        assertTrue(acceptsPush(false, a, a))
        assertFalse(acceptsPush(false, a, walletTag("b")))
        assertFalse(acceptsPush(false, a, null))
        assertFalse(acceptsPush(false, null, null))
        assertTrue(acceptsPush(true, null, null))
    }
}

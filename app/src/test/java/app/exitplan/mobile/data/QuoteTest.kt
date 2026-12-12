package app.exitplan.mobile.data

import app.exitplan.mobile.ui.model.CostPoint
import app.exitplan.mobile.ui.model.inWindow
import app.exitplan.mobile.ui.model.TokenSecurityInfo
import org.junit.Assert.*
import org.junit.Test

class QuoteTest {
    private val terms = SwapTerms("mint", "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "120", "wallet", 1_100_000, 1_000_000, 0)

    @Test fun windowUsesTimestampsAndIgnoresFutureMeasurements() {
        val now = 86400000L
        val points = (0..287).map { CostPoint(now - it * 300000L, 5.0) } + CostPoint(now + 1, 1.0)
        assertEquals(12, points.inWindow(60, now).size)
        assertEquals(72, points.inWindow(360, now).size)
        assertEquals(288, points.inWindow(1440, now).size)
        assertEquals(now, points.inWindow(60, now).last().ts)
        assertTrue(points.drop(12).inWindow(60, now).isEmpty())
    }

    @Test fun orderBindsAmountWalletAndMint() {
        assertTrue(terms.matches("mint", "120", "wallet"))
        assertFalse(terms.matches("mint", "120", "other"))
        assertFalse(terms.matches("mint", "100", "wallet"))
        assertFalse(terms.copy(outputMint = "other").matches("mint", "120", "wallet"))
        assertFalse(terms.copy(minimum = 0).matches("mint", "120", "wallet"))
        assertEquals(1.1, terms.expectedUsdc, 0.0)
        assertEquals(1.0, terms.minimumUsdc, 0.0)
    }

    @Test fun orderExpiresEvenWhenProviderOmitsExpiry() {
        assertTrue(terms.isFresh(null, 1000))
        assertFalse(terms.isFresh(null, 45000))
        assertFalse(terms.isFresh("invalid", 10))
        assertFalse(terms.isFresh("1970-01-01T00:00:01Z", 1000))
    }

    @Test fun absentSecurityDataRemainsUnknown() {
        val info = TokenSecurityInfo(null, null, null, null)
        assertNull(info.mintAuthorityActive)
        assertNull(info.freezeAuthorityActive)
        assertTrue(info.copy(freezeAuthorityActive = true).isRisky)
    }
}

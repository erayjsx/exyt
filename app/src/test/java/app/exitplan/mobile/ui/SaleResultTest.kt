package app.exitplan.mobile.ui

import app.exitplan.mobile.data.JupiterExecuteResponse
import app.exitplan.mobile.ui.sell.SellExecutionState
import app.exitplan.mobile.ui.sell.saleResult
import org.junit.Assert.*
import org.junit.Test

class SaleResultTest {
    @Test fun uncertainOutcomesDoNotOfferImmediateRetry() {
        for (state in listOf("unknown", "processing", "Success", "confirmed")) {
            val response = JupiterExecuteResponse(state, null, null, null)
            assertEquals(SellExecutionState.SubmissionUnknown, response.saleResult())
        }
    }

    @Test fun explicitFailureAndSignedSuccessRemainDistinct() {
        val response = JupiterExecuteResponse("Success", "fixture", null, 42.0)
        assertEquals(SellExecutionState.Confirmed("fixture", "Success", 42.0), response.saleResult())
        assertTrue(response.copy(state = "Rejected").saleResult() is SellExecutionState.Failed)
    }
}

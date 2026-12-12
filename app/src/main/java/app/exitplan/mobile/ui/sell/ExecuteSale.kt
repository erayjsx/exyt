package app.exitplan.mobile.ui.sell

import app.exitplan.mobile.data.ExitPlanApi
import app.exitplan.mobile.data.JupiterOrderResponse
import app.exitplan.mobile.data.JupiterExecuteResponse
import app.exitplan.mobile.data.signedMessageMatches

internal suspend fun executeReviewedSale(
    api: ExitPlanApi,
    order: JupiterOrderResponse,
    sign: suspend (String) -> Result<String>,
    onStep: (SellExecutionState) -> Unit,
) {
    if (!order.terms.isFresh(order.expireAt)) {
        onStep(SellExecutionState.Failed("Quote expired", "Review a new quote before signing."))
        return
    }
    onStep(SellExecutionState.AwaitingSignature)
    val signedTx = sign(order.transactionBase64).getOrElse { err ->
        onStep(SellExecutionState.Failed("Signature unavailable", err.message ?: "The wallet did not return a signature."))
        return
    }
    if (!signedMessageMatches(order.transactionBase64, signedTx)) {
        onStep(SellExecutionState.Failed("Transaction changed", "Try a wallet that keeps the original swap transaction."))
        return
    }
    if (!order.terms.isFresh(order.expireAt)) {
        onStep(SellExecutionState.Failed("Quote expired", "The quote expired while signing. Review the sale again."))
        return
    }

    onStep(SellExecutionState.Executing)
    val execution = api.executeOrder(
        requestId = order.requestId,
        signedTransactionBase64 = signedTx,
        lastValidBlockHeight = order.lastValidBlockHeight,
    ).getOrElse {
        onStep(SellExecutionState.SubmissionUnknown)
        return
    }

    onStep(execution.saleResult())
}

internal fun JupiterExecuteResponse.saleResult(): SellExecutionState = when (state.lowercase()) {
    "failed", "rejected" -> SellExecutionState.Failed("Sale failed", error ?: "Swap returned state: $state")
    "accepted" -> SellExecutionState.Confirmed(signature, state, outputUsdc)
    "confirmed", "success" -> if (signature.isNullOrBlank()) {
        SellExecutionState.SubmissionUnknown
    } else {
        SellExecutionState.Confirmed(signature, state, outputUsdc)
    }
    else -> SellExecutionState.SubmissionUnknown
}

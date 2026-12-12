package app.exitplan.mobile.data

import java.time.Instant

data class SwapTerms(
    val inputMint: String,
    val outputMint: String,
    val amount: String,
    val taker: String,
    val output: Long,
    val minimum: Long,
    val receivedAt: Long,
) {
    val expectedUsdc get() = output / 1_000_000.0
    val minimumUsdc get() = minimum / 1_000_000.0

    fun matches(mint: String, raw: String, wallet: String?) =
        inputMint == mint && amount == raw && taker == wallet &&
            outputMint == "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v" &&
            minimum in 1..output && (raw.toBigIntegerOrNull()?.signum() == 1)

    fun isFresh(expiry: String?, now: Long = System.currentTimeMillis()): Boolean {
        if (now - receivedAt !in 0L until 45_000L) return false
        return expiry == null || runCatching { Instant.ofEpochMilli(now).isBefore(Instant.parse(expiry)) }.getOrDefault(false)
    }
}

package app.exitplan.mobile.data

import java.net.UnknownHostException
import kotlinx.coroutines.delay

// Only the already signed verification request may be repeated, and only
// when host lookup failed before the request could reach the server.
internal suspend fun <T> verifyAfterWalletReturn(
    pause: suspend () -> Unit = { delay(2_500) },
    send: suspend () -> T,
): T = try {
    send()
} catch (_: UnknownHostException) {
    pause()
    send()
}

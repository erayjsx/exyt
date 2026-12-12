package app.exitplan.mobile.data

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class WalletVerificationTest {
    @Test fun dnsRecoveryUsesOnlyOneRetry() = runBlocking {
        var calls = 0
        var pauses = 0
        val value = verifyAfterWalletReturn({ pauses++ }) {
            if (++calls == 1) throw UnknownHostException()
            "verified"
        }
        assertEquals("verified", value)
        assertEquals(2, calls)
        assertEquals(1, pauses)
    }

    @Test fun permanentDnsFailureIsReported() = runBlocking {
        var calls = 0
        val error = UnknownHostException()
        val result = runCatching {
            verifyAfterWalletReturn({}) { calls++; throw error }
        }
        assertSame(error, result.exceptionOrNull())
        assertEquals(2, calls)
    }

    @Test fun ambiguousFailuresAndCancellationAreNeverRetried() = runBlocking {
        for (error in listOf(SocketTimeoutException(), CancellationException(), IllegalStateException())) {
            var calls = 0
            val result = runCatching {
                verifyAfterWalletReturn({}) { calls++; throw error }
            }
            assertSame(error, result.exceptionOrNull())
            assertEquals(1, calls)
        }
    }
}

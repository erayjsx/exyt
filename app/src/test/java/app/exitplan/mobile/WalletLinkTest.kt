package app.exitplan.mobile

import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerWallet
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class WalletLinkTest {
    @Test fun signInForwardsChallengeWithoutCachedAuthorization() {
        checkRequest(SeekerSignInPayload(domain = "example.com", nonce = "12345678"), null)
    }

    @Test fun ordinaryAuthorizationKeepsCachedToken() {
        checkRequest(null, "cached")
    }

    private fun checkRequest(payload: SeekerSignInPayload?, expectedToken: String?) {
        val declined = IllegalStateException("authorization failed")
        var calls = 0
        val wallet = Proxy.newProxyInstance(
            SeekerWallet::class.java.classLoader, arrayOf(SeekerWallet::class.java),
        ) { _, method, args ->
            calls++
            assertEquals("authorize", method.name)
            assertEquals("solana:mainnet", args[0])
            assertEquals(expectedToken, args[1])
            assertSame(payload, args[2])
            throw declined
        } as SeekerWallet
        val result = runCatching {
            runBlocking { SignInWallet(wallet).authorize("solana:mainnet", "cached", payload) }
        }
        assertSame(declined, result.exceptionOrNull())
        assertEquals(1, calls)
    }
}

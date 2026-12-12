package app.exitplan.mobile

import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerLink
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerWallet

/** Keep wallet routing, but request explicit authorization for each new SIWS challenge. */
internal class WalletLink<H>(private val link: SeekerLink<H>) : SeekerLink<H> by link {
    override suspend fun <T> transact(
        host: H,
        config: SeekerConnectConfig,
        walletUriBase: String?,
        block: suspend (SeekerWallet) -> T,
    ): T = link.transact(host, config, walletUriBase) { wallet ->
        block(SignInWallet(wallet))
    }
}

internal class SignInWallet(private val wallet: SeekerWallet) : SeekerWallet by wallet {
    override suspend fun authorize(chain: String?, authToken: String?, signInPayload: SeekerSignInPayload?) =
        wallet.authorize(chain, authToken.takeIf { signInPayload == null }, signInPayload)
}

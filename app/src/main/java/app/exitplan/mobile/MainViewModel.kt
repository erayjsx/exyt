package app.exitplan.mobile

import android.app.Application
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.withResumed
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import app.exitplan.mobile.data.EXYT_IDENTITY_URI
import app.exitplan.mobile.data.WalletSignInProof
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectPresenter
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletUiState(
    val address: String? = null,
    val isRestored: Boolean = false,
    val isLoading: Boolean = false,
    val message: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("exyt", EXYT_IDENTITY_URI, "exyt.png"),
            chain = "solana:mainnet",
        ),
        WalletLink(MwaSeekerLink(application)),
        SharedPreferencesAuthorizationCache(application),
        object : SeekerConnectPresenter by dialogs {
            override fun interactionFailed(error: SeekerConnectException) {
                // Authorization failure does not establish whether a prompt was shown.
                if (error.code != SeekerConnectException.Code.AUTHORIZATION_DECLINED) {
                    dialogs.interactionFailed(error)
                }
            }
        },
    )

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        seekerConnect.authorization
            .onEach { authorization ->
                _uiState.update { it.copy(address = authorization?.accounts?.firstOrNull()?.address) }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch {
            try {
                seekerConnect.restore()
            } finally {
                _uiState.update { it.copy(isRestored = true) }
            }
        }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        perform { seekerConnect.connect(host); null }
    }

    private suspend fun awaitWalletReturn(host: ComponentActivity, owner: String) {
        // MWA can deliver a signature before Android restores foreground networking.
        host.lifecycle.withResumed { }
        delay(450)
        host.lifecycle.withResumed {
            check(_uiState.value.address == owner) { "The connected wallet changed." }
        }
    }

    suspend fun verifyWallet(host: ComponentActivity, payload: SeekerSignInPayload): WalletSignInProof {
        val owner = checkNotNull(payload.address)
        check(_uiState.value.address == owner) { "Select the wallet you want to verify." }
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val result = seekerConnect.signIn(host, payload)
            check(result.address == owner) { "The signing wallet changed. Try again." }
            awaitWalletReturn(host, owner)
            return WalletSignInProof(
                signedMessageBase64 = Base64.encodeToString(result.signedMessage, Base64.NO_WRAP),
                signatureBase64 = Base64.encodeToString(result.signature, Base64.NO_WRAP),
            )
        } catch (error: SeekerConnectException) {
            if (error.code == SeekerConnectException.Code.AUTHORIZATION_DECLINED) {
                throw IllegalStateException("Wallet authorization failed. Reconnect your wallet and try again.", error)
            }
            if (error.code.name == "CANCELLED") throw IllegalStateException("Wallet verification canceled.")
            throw error
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    /**
     * Signs a base64-encoded unsigned Solana transaction (e.g., from Jupiter Swap v2 /order)
     * without broadcasting, returning the signed transaction encoded as base64 for /execute.
     */
    suspend fun signTransactionBase64(
        host: ComponentActivity,
        unsignedTxBase64: String,
    ): Result<String> {
        _uiState.update { it.copy(isLoading = true, message = null) }
        return try {
            val owner = checkNotNull(_uiState.value.address) { "Connect your wallet first." }
            val unsignedBytes = Base64.decode(unsignedTxBase64, Base64.DEFAULT)
            val signedBytes = seekerConnect.signTransactions(host, listOf(unsignedBytes)).single()
            awaitWalletReturn(host, owner)
            val signedBase64 = Base64.encodeToString(signedBytes, Base64.NO_WRAP)
            Result.success(signedBase64)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SeekerConnectException) {
            if (e.code.name != "CANCELLED") {
                _uiState.update { it.copy(message = "Signing failed: ${e.code}") }
            }
            Result.failure(e)
        } catch (e: Exception) {
            _uiState.update { it.copy(message = "Signing failed: ${e.message ?: "unknown error"}") }
            Result.failure(e)
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun disconnect() = viewModelScope.launch {
        perform { seekerConnect.disconnect(); null }
    }

    private suspend fun perform(action: suspend () -> String?) {
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SeekerConnectException) {
            if (e.code.name != "CANCELLED") {
                _uiState.update { it.copy(message = "Failed: ${e.code}") }
            }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}

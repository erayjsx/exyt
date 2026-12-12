package app.exitplan.mobile.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object ExitPlanMessaging {
    private val currentToken = MutableStateFlow<String?>(null)
    val token = currentToken.asStateFlow()

    fun refreshToken(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener(::updateToken)
    }

    internal fun updateToken(token: String) {
        currentToken.value = token
    }
}

class ExitPlanMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        ExitPlanMessaging.updateToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val preview = data["preview"] == "true"
        if (!acceptsPush(preview, data["walletTag"], WalletPushBinding(this).activeTag)) return
        val mint = data["mint"]?.takeIf(addressPattern::matches) ?: return
        val pct = data["pct"]?.toIntOrNull()?.takeIf { it in 1..100 } ?: return
        val title = data["title"]?.takeIf { it.isNotBlank() } ?: return
        ExitPlanNotifications.showAlertNotification(
            context = this,
            mint = mint,
            symbol = data["symbol"].orEmpty().ifBlank { mint.take(4) },
            pct = pct,
            title = title,
            detail = data["detail"].orEmpty(),
            openSell = data["openSell"] != "false",
            demo = preview,
        )
    }

    private companion object {
        val addressPattern = Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")
    }
}

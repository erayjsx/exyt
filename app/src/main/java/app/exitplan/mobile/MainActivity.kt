package app.exitplan.mobile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.exitplan.mobile.push.ExitPlanMessaging
import app.exitplan.mobile.push.ExitPlanNotifications
import app.exitplan.mobile.ui.ExitPlanApp
import app.exitplan.mobile.ui.PendingDeepLink
import app.exitplan.mobile.ui.theme.ExitPlanTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    private var pendingDeepLink by mutableStateOf<PendingDeepLink?>(null)
    private var notificationsAllowed by mutableStateOf(false)
    private var onNotificationPermissionResult: ((Boolean) -> Unit)? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted && ExitPlanNotifications.hasPermission(this)
        onNotificationPermissionResult?.invoke(notificationsAllowed)
        onNotificationPermissionResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                splashView.animate()
                    .alpha(0f)
                    .setDuration(280L)
                    .withEndAction { splashView.remove() }
                    .start()
            }
        }
        ExitPlanNotifications.ensureChannel(this)
        if (savedInstanceState == null) pendingDeepLink = parseDeepLink(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            ExitPlanTheme {
                val viewModel: MainViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                ExitPlanApp(
                    walletState = state,
                    onConnect = { viewModel.connect(this) },
                    onVerifyWallet = { payload -> viewModel.verifyWallet(this, payload) },
                    onSignTransaction = { unsignedTx -> viewModel.signTransactionBase64(this, unsignedTx) },
                    onDisconnect = { viewModel.disconnect() },
                    notificationsAllowed = notificationsAllowed,
                    onRequestNotificationPermission = { callback ->
                        requestNotificationPermission(callback)
                    },
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = { pendingDeepLink = null },
                )
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        notificationsAllowed = ExitPlanNotifications.hasPermission(this)
        ExitPlanMessaging.refreshToken(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDeepLink(intent)?.let { pendingDeepLink = it }
    }

    private fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        if (ExitPlanNotifications.hasPermission(this)) {
            onResult(true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onNotificationPermissionResult = onResult
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onResult(true)
        }
    }

    private fun parseDeepLink(intent: Intent?): PendingDeepLink? {
        if (intent?.hasExtra("widgetDemo") == true) {
            return PendingDeepLink.Widget(intent.getBooleanExtra("widgetDemo", true))
        }
        val uri: Uri? = intent?.data
        if (uri != null && (uri.scheme == "exyt" || uri.scheme == "exitplan")) {
            if (uri.host == "alerts") return PendingDeepLink.Alerts(intent.getBooleanExtra("demoPreview", false))
            if (uri.host == "sell") {
                val mint = uri.getQueryParameter("mint")
                val pct = uri.getQueryParameter("pct")?.toIntOrNull() ?: 25
                val reason = uri.getQueryParameter("reason")
                if (!mint.isNullOrBlank()) return PendingDeepLink.Sell(mint, pct, reason, intent.getBooleanExtra("demoPreview", false))
            }
        }
        val extraMint = intent?.getStringExtra("mint")
        if (!extraMint.isNullOrBlank()) {
            val pct = intent.getStringExtra("pct")?.toIntOrNull() ?: 25
            val reason = intent.getStringExtra("reason")
            return PendingDeepLink.Sell(extraMint, pct, reason)
        }
        return null
    }
}

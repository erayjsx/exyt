package app.exitplan.mobile.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.exitplan.mobile.data.BackendConfig
import app.exitplan.mobile.data.ExitPlanApi
import app.exitplan.mobile.data.HealthStatus
import app.exitplan.mobile.data.WalletSignIn
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.model.ExitLadderSlice
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.SampleExitPlanData
import app.exitplan.mobile.ui.model.TokenPosition
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.math.BigInteger
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import kotlin.math.abs

data class PortfolioUiState(
    val positions: List<TokenPosition> = SampleExitPlanData.positions,
    val plans: Map<String, ExitPlanConfig> = SampleExitPlanData.initialPlans,
    val alerts: List<ExitAlert> = SampleExitPlanData.alerts,
    val hasSgt: Boolean = true,
    val isSampleData: Boolean = true,
    val isDemoMode: Boolean = false,
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingDetail: Boolean = false,
    val isStale: Boolean = false,
    val lastUpdatedMs: Long? = null,
    val backendUrl: String = "",
    val backendOnline: Boolean? = null,
    val statusNotice: String? = null,
    val positionsOwner: String? = null,
)

class PortfolioViewModel(
    val api: ExitPlanApi = ExitPlanApi(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(PortfolioUiState(backendUrl = api.baseUrl))
    val uiState: StateFlow<PortfolioUiState> = _uiState.asStateFlow()

    private var lastLoadedOwner: String? = null
    private var backendInitialized = false
    private var refreshJob: Job? = null

    fun initBackendConfig(context: Context) {
        if (backendInitialized) return
        backendInitialized = true
        val savedUrl = BackendConfig.getBaseUrl(context)
        api.updateBaseUrl(savedUrl)
        _uiState.update { it.copy(backendUrl = savedUrl) }
    }

    suspend fun testAndSaveBackendUrl(context: Context, rawUrl: String): Result<HealthStatus> {
        val normalized = BackendConfig.normalizeUrl(rawUrl)
        val result = api.pingHealth(overrideUrl = normalized)
        result.onSuccess {
            val saved = BackendConfig.setBaseUrl(context, normalized)
            api.updateBaseUrl(saved)
            refreshJob?.cancel()
            _uiState.update {
                it.copy(
                    backendUrl = saved,
                    backendOnline = true,
                    isRefreshing = false,
                    positionsOwner = null,
                    statusNotice = null,
                )
            }
            refresh(lastLoadedOwner)
        }.onFailure {
            _uiState.update { it.copy(backendOnline = false) }
        }
        return result
    }

    fun resetBackendUrl(context: Context) {
        val defaultUrl = BackendConfig.resetBaseUrl(context)
        api.updateBaseUrl(defaultUrl)
        refreshJob?.cancel()
        _uiState.update {
            it.copy(backendUrl = defaultUrl, backendOnline = null, isRefreshing = false, positionsOwner = null)
        }
        refresh(lastLoadedOwner)
    }

    fun onWalletChanged(owner: String?) {
        if (owner == lastLoadedOwner) return
        api.clearWalletSession()
        lastLoadedOwner = owner
        refreshJob?.cancel()
        _uiState.update {
            PortfolioUiState(
                isInitialLoading = owner != null,
                backendUrl = it.backendUrl,
                backendOnline = it.backendOnline,
            )
        }
        if (owner != null) refresh(owner)
    }

    fun refresh(owner: String?) {
        if (_uiState.value.isDemoMode) {
            refreshDemo()
            return
        }
        if (_uiState.value.isRefreshing) return
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, statusNotice = null) }
            try {
                if (owner == null) {
                    delay(400)
                    return@launch
                }
                val posDeferred = async { api.fetchPositions(owner) }
                val alertsDeferred = async { api.fetchAlerts(owner) }
                val posResult = posDeferred.await()
                val alertsResult = alertsDeferred.await()
                ensureActive()

                posResult.onSuccess { resp ->
                    _uiState.update { state ->
                        state.copy(
                            positions = resp.positions,
                            positionsOwner = owner,
                            plans = resp.plans,
                            alerts = alertsResult.getOrDefault(emptyList()),
                            hasSgt = resp.hasSgt,
                            isSampleData = false,
                            isDemoMode = false,
                            isInitialLoading = false,
                            isStale = resp.stale,
                            lastUpdatedMs = resp.fetchedAtMs,
                            backendOnline = true,
                            statusNotice = null,
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            backendOnline = false,
                            statusNotice = friendlyError(err, isDemo = false),
                        )
                    }
                }
            } finally {
                if (isActive) _uiState.update { it.copy(isRefreshing = false, isInitialLoading = false) }
            }
        }
    }

    private fun refreshDemo() {
        if (_uiState.value.isRefreshing) return
        refreshJob = viewModelScope.launch {
            val showSkeleton = _uiState.value.lastUpdatedMs == null
            _uiState.update { it.copy(isRefreshing = true, isInitialLoading = showSkeleton, statusNotice = null) }
            try {
                val result = api.fetchDemoPositions()
                ensureActive()
                result
                    .onSuccess { resp ->
                        if (resp.positions.isNotEmpty()) {
                            _uiState.update { state ->
                                if (!state.isDemoMode) return@update state
                                state.copy(
                                    positions = resp.positions,
                                    plans = resp.plans + state.plans.filterKeys { k -> resp.positions.any { it.mint == k } },
                                    alerts = resp.alerts.ifEmpty { state.alerts },
                                    hasSgt = resp.hasSgt,
                                    isSampleData = false,
                                    isDemoMode = true,
                                    isInitialLoading = false,
                                    isStale = resp.stale,
                                    lastUpdatedMs = resp.fetchedAtMs,
                                    backendOnline = true,
                                    statusNotice = null,
                                )
                            }
                        }
                    }
                    .onFailure { err ->
                        _uiState.update { state ->
                            if (!state.isDemoMode) return@update state
                            state.copy(
                                isSampleData = true,
                                isInitialLoading = false,
                                backendOnline = false,
                                statusNotice = friendlyError(err, isDemo = true),
                            )
                        }
                    }
            } finally {
                if (isActive) _uiState.update { it.copy(isRefreshing = false, isInitialLoading = false) }
            }
        }
    }

    fun loadTokenDetail(mint: String, owner: String?) {
        val stateNow = _uiState.value
        val isDemo = stateNow.isDemoMode
        if (!isDemo && stateNow.isSampleData) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true) }
            try {
                val existing = _uiState.value.positions.firstOrNull { it.mint == mint }
                api.fetchTokenDetail(
                    mint = mint,
                    owner = if (isDemo) null else owner,
                    existing = existing,
                    isDemo = isDemo,
                )
                    .onSuccess { detail ->
                        _uiState.update { state ->
                            if (state.isDemoMode != isDemo || state.backendUrl != stateNow.backendUrl ||
                                (!isDemo && (state.positionsOwner != owner || lastLoadedOwner != owner))
                            ) return@update state
                            val replaced = state.positions.map {
                                if (it.mint == mint) detail.position else it
                            }
                            val updatedPositions = if (replaced.any { it.mint == mint }) replaced else replaced + detail.position
                            val updatedPlans = if (detail.plan != null && !state.plans.containsKey(mint)) {
                                state.plans + (mint to detail.plan)
                            } else {
                                state.plans
                            }
                            state.copy(
                                positions = updatedPositions,
                                plans = updatedPlans,
                                isSampleData = false,
                                isStale = detail.stale,
                                lastUpdatedMs = System.currentTimeMillis(),
                                backendOnline = true,
                            )
                        }
                    }
                    .onFailure { err ->
                        if (!isDemo) {
                            _uiState.update {
                                it.copy(statusNotice = friendlyError(err, isDemo = false))
                            }
                        }
                    }
            } finally {
                _uiState.update { it.copy(isLoadingDetail = false) }
            }
        }
    }

    /**
     * Saves an exit plan. In Demo mode, evaluates thresholds locally against live metrics
     * and immediately surfaces a simulated alert if a rule is already breached.
     * Returns the newly generated alert (if any) so the UI can fire a local notification preview.
     */
    suspend fun savePlan(
        owner: String?,
        plan: ExitPlanConfig,
        entryPriceUsd: Double,
        signIn: WalletSignIn,
        fcmToken: String? = null,
    ): Result<ExitAlert?> {
        if (!_uiState.value.isDemoMode) {
            if (owner == null) return Result.failure(IllegalStateException("Connect your wallet first."))
            return api.savePlan(owner, plan, entryPriceUsd, signIn, fcmToken).map {
                if (lastLoadedOwner == owner && !_uiState.value.isDemoMode) {
                    _uiState.update { it.copy(plans = it.plans + (plan.mint to plan), statusNotice = null) }
                }
                null
            }
        }

        var triggeredAlert: ExitAlert? = null
        _uiState.update { state ->
            val updatedPlans = state.plans + (plan.mint to plan)
            val position = state.positions.firstOrNull { it.mint == plan.mint }
            var updatedAlerts = state.alerts
            if (state.isDemoMode && plan.armed && position != null) {
                val alert = evaluateLocalPlanAlert(position, plan)
                if (alert != null) {
                    triggeredAlert = alert
                    updatedAlerts = listOf(alert) + state.alerts.filterNot { it.id == alert.id }
                }
            }
            state.copy(
                plans = updatedPlans,
                alerts = updatedAlerts,
                statusNotice = null,
            )
        }
        return Result.success(triggeredAlert)
    }

    suspend fun deletePlan(owner: String?, mint: String, signIn: WalletSignIn): Result<Unit> {
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(plans = it.plans - mint, statusNotice = null) }
            return Result.success(Unit)
        }
        if (owner == null) return Result.failure(IllegalStateException("Connect your wallet first."))
        return api.deletePlan(owner, mint, signIn).onSuccess {
            if (lastLoadedOwner == owner && !_uiState.value.isDemoMode) {
                _uiState.update { it.copy(plans = it.plans - mint, statusNotice = null) }
            }
        }
    }

    /**
     * Applies a simulated sell in Demo mode so balances, spot/exit proceeds, and exit cost
     * update realistically after the simulated confirmation.
     */
    fun applySimulatedDemoSell(mint: String, pct: Int) {
        val clamped = pct.coerceIn(1, 100)
        val remainingFraction = (100 - clamped) / 100.0
        _uiState.update { state ->
            if (!state.isDemoMode) return@update state
            val updatedPositions = state.positions.mapNotNull { pos ->
                if (pos.mint != mint) return@mapNotNull pos
                if (clamped >= 100) return@mapNotNull null
                val rawTotal = pos.rawBalance.toBigIntegerOrNull() ?: BigInteger.ZERO
                val nextRaw = rawTotal.multiply(BigInteger.valueOf((100 - clamped).toLong()))
                    .divide(BigInteger.valueOf(100))
                val nextCost = (pos.exitCost100Pct * (0.45 + 0.55 * remainingFraction)).coerceAtLeast(0.1)
                val nextCgVal = pos.coinGeckoValueUsd * remainingFraction
                val nextProceeds = nextCgVal * (1.0 - nextCost / 100.0)
                val nextLadder = pos.ladder.map { slice ->
                    val sliceCost = (slice.exitCostPct * (0.45 + 0.55 * remainingFraction)).coerceAtLeast(0.1)
                    val sliceRef = nextCgVal * (slice.pct / 100.0)
                    ExitLadderSlice(
                        pct = slice.pct,
                        exitCostPct = (sliceCost * 10).toInt() / 10.0,
                        proceedsUsd = sliceRef * (1.0 - sliceCost / 100.0),
                    )
                }
                pos.copy(
                    rawBalance = nextRaw.toString(),
                    balanceTokens = pos.balanceTokens * remainingFraction,
                    coinGeckoValueUsd = nextCgVal,
                    exitProceedsUsd = nextProceeds,
                    exitCost100Pct = (nextCost * 10).toInt() / 10.0,
                    ladder = nextLadder,
                )
            }
            state.copy(
                positions = updatedPositions,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        }
    }

    fun enterDemoMode() {
        val prev = _uiState.value
        refreshJob?.cancel()
        _uiState.value = PortfolioUiState(
            isSampleData = true,
            isDemoMode = true,
            isInitialLoading = true,
            backendUrl = prev.backendUrl,
            backendOnline = prev.backendOnline,
            statusNotice = null,
        )
        refreshDemo()
    }

    fun exitDemoMode(owner: String?) {
        refreshJob?.cancel()
        _uiState.update {
            PortfolioUiState(
                isInitialLoading = owner != null,
                backendUrl = it.backendUrl,
                backendOnline = it.backendOnline,
            )
        }
        if (owner != null) {
            refresh(owner)
        }
    }

    private fun evaluateLocalPlanAlert(position: TokenPosition, plan: ExitPlanConfig): ExitAlert? {
        val costBreached = position.exitCost100Pct >= plan.maxExitCostPct
        val liqBreached = position.liquidityChange6hPct <= -plan.liquidityDropPct
        return when {
            costBreached -> ExitAlert(
                id = "demo-plan-cost-${position.mint}",
                mint = position.mint,
                symbol = position.symbol,
                title = "${position.symbol} exit cost hit ${String.format(Locale.US, "%.1f%%", position.exitCost100Pct)}",
                detail = "Above your ${plan.maxExitCostPct}% limit · Tap to sell ${plan.defaultSellPct}%",
                timeAgo = "Just now",
                severity = AlertSeverity.Critical,
                suggestedSellPct = plan.defaultSellPct,
            )
            liqBreached -> ExitAlert(
                id = "demo-plan-liq-${position.mint}",
                mint = position.mint,
                symbol = position.symbol,
                title = "${position.symbol} liquidity dropped ${String.format(Locale.US, "%.0f%%", abs(position.liquidityChange6hPct))} in 6h",
                detail = "Exceeded your ${plan.liquidityDropPct}% drop limit · Tap to sell ${plan.defaultSellPct}%",
                timeAgo = "Just now",
                severity = AlertSeverity.Critical,
                suggestedSellPct = plan.defaultSellPct,
            )
            else -> null
        }
    }

    private fun friendlyError(err: Throwable, isDemo: Boolean): String {
        val msg = err.message.orEmpty()
        val cause = err.cause
        return when {
            err is SocketTimeoutException || cause is SocketTimeoutException || msg.contains("timeout", ignoreCase = true) ->
                "Server timed out · pull to retry or check Profile → Backend API"
            err is ConnectException || cause is ConnectException || err is UnknownHostException || cause is UnknownHostException ->
                if (isDemo) {
                    "Backend unreachable · showing offline demo data (set LAN/HTTPS URL in Profile)"
                } else {
                    "Can't reach backend · set your LAN/HTTPS URL in Profile → Backend API"
                }
            msg.contains("HTTP 429") ->
                "Provider rate limit hit · retrying automatically in a moment"
            msg.contains("HTTP 5") ->
                "Backend returned a temporary error · pull to retry"
            else ->
                if (isDemo) "Offline demo mode · pull to retry live quotes" else "Couldn't refresh quotes · pull to retry"
        }
    }
}

package app.exitplan.mobile.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.exitplan.mobile.data.BackendConfig
import app.exitplan.mobile.data.ExitPlanApi
import app.exitplan.mobile.data.HealthStatus
import app.exitplan.mobile.data.PortfolioCache
import app.exitplan.mobile.data.WalletSignIn
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.TokenPosition
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import app.exitplan.mobile.push.WalletPushBinding
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import kotlin.math.abs

data class PortfolioUiState(
    val positions: List<TokenPosition> = emptyList(),
    val plans: Map<String, ExitPlanConfig> = emptyMap(),
    val alerts: List<ExitAlert> = emptyList(),
    val hasSgt: Boolean = false,
    val skrDomain: String? = null,
    val skrBalance: Double = 0.0,
    val hasUnlimitedPlans: Boolean = false,
    val maxPlansFree: Int = 2,
    val minSkrForPro: Int = 100,
    val isSampleData: Boolean = true,
    val isDemoMode: Boolean = false,
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingDetail: Boolean = false,
    val eligibleCount: Int = positions.size,
    val verified: Boolean = false,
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
    private var appContext: Context? = null
    private var refreshJob: Job? = null
    private var detailJob: Job? = null
    private val detailFetchedAtMs = mutableMapOf<String, Long>()

    init {
        viewModelScope.launch {
            api.sessionExpiry.collectLatest { deadline ->
                if (deadline != null) {
                    delay((deadline - System.currentTimeMillis()).coerceAtLeast(0))
                    checkSession()
                }
            }
        }
    }

    fun checkSession() {
        val deadline = api.sessionExpiry.value ?: return
        if (System.currentTimeMillis() < deadline) return
        api.clearWalletSession()
        if (_uiState.value.isDemoMode) return
        refreshJob?.cancel()
        clearDetailRequests()
        _uiState.update { it.lockPrivateData() }
    }

    fun syncDevice() {
        viewModelScope.launch { api.flushRevocations() }
    }

    fun initBackendConfig(context: Context) {
        appContext = context.applicationContext
        if (backendInitialized) return
        backendInitialized = true
        api.binding = WalletPushBinding(context.applicationContext)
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
            api.binding?.select(lastLoadedOwner, saved)
            clearDetailRequests()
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
        api.binding?.select(lastLoadedOwner, defaultUrl)
        clearDetailRequests()
        refreshJob?.cancel()
        _uiState.update {
            it.copy(backendUrl = defaultUrl, backendOnline = null, isRefreshing = false, positionsOwner = null)
        }
        refresh(lastLoadedOwner)
    }

    fun onWalletChanged(owner: String?) {
        api.binding?.select(owner, api.baseUrl)
        syncDevice()
        if (owner == lastLoadedOwner) return
        api.clearWalletSession()
        lastLoadedOwner = owner
        clearDetailRequests()
        refreshJob?.cancel()
        val cached = if (owner != null) {
            appContext?.let { ctx ->
                PortfolioCache.load(ctx, api.baseUrl, owner)?.let { api.parseCachedPositions(owner, it) }
            }
        } else {
            null
        }
        _uiState.update {
            if (cached != null) {
                PortfolioUiState(
                    positions = cached.positions,
                    eligibleCount = cached.eligibleCount,
                    isStale = true,
                    plans = cached.plans,
                    alerts = cached.alerts,
                    hasSgt = cached.hasSgt,
                    skrDomain = cached.skrDomain,
                    skrBalance = cached.skrBalance,
                    hasUnlimitedPlans = cached.hasUnlimitedPlans,
                    maxPlansFree = cached.maxPlansFree,
                    minSkrForPro = cached.minSkrForPro,
                    isSampleData = false,
                    isDemoMode = false,
                    isInitialLoading = false,
                    lastUpdatedMs = cached.fetchedAtMs,
                    backendUrl = it.backendUrl,
                    backendOnline = true,
                    positionsOwner = owner,
                )
            } else {
                PortfolioUiState(
                    isInitialLoading = owner != null,
                    backendUrl = it.backendUrl,
                    backendOnline = it.backendOnline,
                )
            }
        }
        if (owner != null) refresh(owner)
    }

    suspend fun verifyOwnership(owner: String, signIn: WalletSignIn) {
        api.verifyOwnership(owner, signIn)
        check(lastLoadedOwner == owner && !_uiState.value.isDemoMode)
        refreshJob?.cancel()
        _uiState.update { it.copy(isRefreshing = false) }
        refresh(owner)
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
                    if (resp.verified && !api.sessionActive(owner)) {
                        _uiState.update { it.lockPrivateData() }
                        return@onSuccess
                    }
                    resp.rawJson?.let { raw ->
                        appContext?.let { ctx -> PortfolioCache.save(ctx, api.baseUrl, owner, raw) }
                    }
                    _uiState.update { state ->
                        state.copy(
                            positions = resp.positions,
                            positionsOwner = owner,
                            eligibleCount = resp.eligibleCount,
                            verified = resp.verified,
                            plans = resp.plans,
                            alerts = alertsResult.getOrDefault(emptyList()),
                            hasSgt = resp.hasSgt,
                            skrDomain = resp.skrDomain,
                            skrBalance = resp.skrBalance,
                            hasUnlimitedPlans = resp.hasUnlimitedPlans,
                            maxPlansFree = resp.maxPlansFree,
                            minSkrForPro = resp.minSkrForPro,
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
                            isStale = state.lastUpdatedMs != null,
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
                            resp.rawJson?.let { raw ->
                                appContext?.let { ctx -> PortfolioCache.save(ctx, api.baseUrl, "demo", raw) }
                            }
                            _uiState.update { state ->
                                if (!state.isDemoMode) return@update state
                                state.copy(
                                    positions = resp.positions,
                                    plans = resp.plans + state.plans.filterKeys { k -> resp.positions.any { it.mint == k } },
                                    alerts = resp.alerts,
                                    eligibleCount = resp.positions.size,
                                    hasSgt = resp.hasSgt,
                                    skrDomain = resp.skrDomain ?: "demo.skr",
                                    skrBalance = resp.skrBalance,
                                    hasUnlimitedPlans = resp.hasUnlimitedPlans,
                                    maxPlansFree = resp.maxPlansFree,
                                    minSkrForPro = resp.minSkrForPro,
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
                                isSampleData = state.lastUpdatedMs == null,
                                isStale = state.lastUpdatedMs != null,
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

    private fun clearDetailRequests() {
        detailJob?.cancel()
        detailFetchedAtMs.clear()
        _uiState.update { it.copy(isLoadingDetail = false) }
    }

    fun loadTokenDetail(mint: String, owner: String?, force: Boolean = false) {
        val stateNow = _uiState.value
        val isDemo = stateNow.isDemoMode
        if (!isDemo && stateNow.isSampleData) return
        val detailKey = "${if (isDemo) "demo" else owner.orEmpty()}:$mint"
        val existing = stateNow.positions.firstOrNull { it.mint == mint }
        val lastFetched = detailFetchedAtMs[detailKey] ?: 0L
        if (!force && existing != null && existing.ladder.size >= 4 && System.currentTimeMillis() - lastFetched < 15_000L) {
            return
        }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true) }
            try {
                val result = api.fetchTokenDetail(
                    mint = mint,
                    owner = if (isDemo) null else owner,
                    existing = existing,
                    isDemo = isDemo,
                )
                ensureActive()
                result.onSuccess { detail ->
                    val state = _uiState.value
                    if (state.isDemoMode != isDemo || state.backendUrl != stateNow.backendUrl ||
                        (!isDemo && (state.positionsOwner != owner || lastLoadedOwner != owner))
                    ) return@onSuccess
                    val updated = state.withTokenDetail(existing, detail)
                    if (updated !== state) {
                        detailFetchedAtMs[detailKey] = System.currentTimeMillis()
                        _uiState.value = updated
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(statusNotice = friendlyError(err, isDemo)) }
                }
            } finally {
                if (isActive) _uiState.update { it.copy(isLoadingDetail = false) }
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

    fun applySimulatedDemoSell(position: TokenPosition, pct: Int): Boolean {
        val state = _uiState.value
        val updated = state.afterDemoSale(position, pct) ?: return false
        refreshJob?.cancel()
        detailJob?.cancel()
        detailFetchedAtMs.remove("demo:${position.mint}")
        _uiState.value = updated.copy(isLoadingDetail = false, isRefreshing = false, isInitialLoading = false)
        return true
    }

    fun enterDemoMode() {
        clearDetailRequests()
        val prev = _uiState.value
        refreshJob?.cancel()
        val cached = appContext?.let { ctx ->
            PortfolioCache.load(ctx, api.baseUrl, "demo")?.let { api.parseCachedPositions("demo", it) }
        }
        _uiState.value = if (cached != null && cached.positions.isNotEmpty()) {
            PortfolioUiState(
                positions = cached.positions,
                plans = cached.plans,
                alerts = cached.alerts,
                isStale = true,
                hasSgt = cached.hasSgt,
                skrDomain = cached.skrDomain ?: "demo.skr",
                skrBalance = cached.skrBalance,
                hasUnlimitedPlans = cached.hasUnlimitedPlans,
                maxPlansFree = cached.maxPlansFree,
                minSkrForPro = cached.minSkrForPro,
                isSampleData = false,
                isDemoMode = true,
                isInitialLoading = false,
                lastUpdatedMs = cached.fetchedAtMs,
                backendUrl = prev.backendUrl,
                backendOnline = true,
                statusNotice = null,
            )
        } else {
            PortfolioUiState(
                hasSgt = true,
                skrDomain = "demo.skr",
                skrBalance = 2_500.0,
                hasUnlimitedPlans = true,
                isSampleData = true,
                isDemoMode = true,
                isInitialLoading = true,
                backendUrl = prev.backendUrl,
                backendOnline = prev.backendOnline,
                statusNotice = null,
            )
        }
        refreshDemo()
    }

    fun exitDemoMode(owner: String?) {
        clearDetailRequests()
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
        val costBreached = position.hasQuote && position.exitCost100Pct >= plan.maxExitCostPct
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
                "Server timed out · pull to retry"
            err is ConnectException || cause is ConnectException || err is UnknownHostException || cause is UnknownHostException ->
                if (isDemo) {
                    "Demo unavailable · check your connection and try again"
                } else {
                    "Can’t connect · check your network and try again"
                }
            msg.contains("HTTP 429") ->
                "Too many requests · try again in a minute"
            msg.contains("HTTP 5") ->
                "Backend returned a temporary error · pull to retry"
            else ->
                if (isDemo) "Offline demo mode · pull to retry live quotes" else "Couldn't refresh quotes · pull to retry"
        }
    }
}

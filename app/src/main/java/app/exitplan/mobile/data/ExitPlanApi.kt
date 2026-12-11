package app.exitplan.mobile.data

import androidx.compose.ui.graphics.Color
import app.exitplan.mobile.BuildConfig
import app.exitplan.mobile.ui.model.AlertSeverity
import app.exitplan.mobile.ui.model.ExitAlert
import app.exitplan.mobile.ui.model.ExitLadderSlice
import app.exitplan.mobile.ui.model.ExitPlanConfig
import app.exitplan.mobile.ui.model.TakeProfitStep
import app.exitplan.mobile.ui.model.TokenPosition
import app.exitplan.mobile.ui.model.TokenSecurityInfo
import app.exitplan.mobile.ui.model.TriggerMode
import com.solanamobile.seekerconnect.SeekerSignInPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

const val EXYT_IDENTITY_URI = "https://exyt.app"

data class WalletSignInProof(val signedMessageBase64: String, val signatureBase64: String)
typealias WalletSignIn = suspend (SeekerSignInPayload) -> WalletSignInProof

data class JupiterOrderResponse(
    val requestId: String,
    val transactionBase64: String,
    val outAmountRaw: String,
    val expireAt: String?,
    val lastValidBlockHeight: String?,
)

data class JupiterExecuteResponse(
    val state: String,
    val signature: String?,
    val error: String?,
    val outputUsdc: Double?,
) {
    val isSuccess: Boolean
        get() = state.equals("confirmed", ignoreCase = true) ||
            state.equals("accepted", ignoreCase = true) ||
            state.equals("Success", ignoreCase = true)
}

data class PositionsResponse(
    val owner: String,
    val hasSgt: Boolean,
    val positions: List<TokenPosition>,
    val plans: Map<String, ExitPlanConfig>,
    val stale: Boolean,
    val alerts: List<ExitAlert> = emptyList(),
    val fetchedAtMs: Long = System.currentTimeMillis(),
)

data class TokenDetailResponse(
    val position: TokenPosition,
    val plan: ExitPlanConfig?,
    val stale: Boolean,
)

data class HealthStatus(
    val ok: Boolean,
    val coingeckoPlan: String,
    val fcmConfigured: Boolean,
    val armedPlans: Int,
)

private val badgePalette = listOf(
    Color(0xFF33284A),
    Color(0xFF473316),
    Color(0xFF232843),
    Color(0xFF1F3633),
    Color(0xFF3E2431),
    Color(0xFF243046),
)

class ExitPlanApi(
    initialBaseUrl: String = BuildConfig.API_BASE_URL.trimEnd('/'),
) {
    private data class WalletSession(val url: String, val owner: String, val token: String, val expiresAt: Long)

    private class HttpStatusException(val status: Int, message: String) : IllegalStateException(message)

    private val sessionLock = Mutex()

    @Volatile
    private var walletSession: WalletSession? = null

    @Volatile
    var baseUrl: String = initialBaseUrl.trimEnd('/')
        private set

    fun updateBaseUrl(newUrl: String) {
        val normalized = newUrl.trim().trimEnd('/')
        if (baseUrl != normalized) {
            baseUrl = normalized
            clearWalletSession()
        }
    }

    fun clearWalletSession() {
        walletSession = null
    }

    suspend fun pingHealth(overrideUrl: String? = null): Result<HealthStatus> = runCatching {
        val target = (overrideUrl ?: baseUrl).trim().trimEnd('/')
        val json = requestJson("GET", "$target/health", null)
        HealthStatus(
            ok = json.optBoolean("ok", false),
            coingeckoPlan = json.optString("coingeckoPlan", "unknown"),
            fcmConfigured = json.optBoolean("fcmConfigured", false),
            armedPlans = json.optInt("armedPlans", 0),
        )
    }

    suspend fun fetchPositions(owner: String): Result<PositionsResponse> = runCatching {
        val encoded = URLEncoder.encode(owner, "UTF-8")
        val json = requestJson("GET", "$baseUrl/positions?owner=$encoded", null, readTimeoutMs = 40_000)
        parsePositionsPayload(owner, json)
    }

    suspend fun fetchDemoPositions(): Result<PositionsResponse> = runCatching {
        val json = requestJson("GET", "$baseUrl/demo/positions", null)
        parsePositionsPayload("demo", json)
    }

    private fun parsePositionsPayload(owner: String, json: JSONObject): PositionsResponse {
        val hasSgt = json.optBoolean("hasSgt", false)
        val arr = json.optJSONArray("positions") ?: JSONArray()
        val positions = mutableListOf<TokenPosition>()
        val plans = mutableMapOf<String, ExitPlanConfig>()
        var anyStale = false

        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val mint = item.getString("mint")
            val symbol = item.optString("symbol", mint.take(4))
            val name = item.optString("name", symbol)
            val imageUrl = item.optString("imageUrl").takeIf { it.startsWith("http") }
            val decimals = item.optInt("decimals", 6)
            val rawBalance = item.optString("rawBalance", "0")
            val balanceTokens = item.optDouble("balanceTokens", 0.0)
            val priceUsd = item.optDouble("coinGeckoPriceUsd", 0.0)
            val cgValue = item.optDouble("coinGeckoValueUsd", balanceTokens * priceUsd)
            val proceeds = item.optDouble("exitProceedsUsd", 0.0)
            val cost100 = item.optDouble("exitCost100Pct", 0.0)
            if (item.optBoolean("stale", false)) anyStale = true

            val planObj = item.optJSONObject("plan")
            if (planObj != null) {
                plans[mint] = parsePlan(mint, planObj)
            }

            val ladderArr = item.optJSONArray("ladder")
            val parsedLadder = mutableListOf<ExitLadderSlice>()
            if (ladderArr != null) {
                for (j in 0 until ladderArr.length()) {
                    val s = ladderArr.getJSONObject(j)
                    parsedLadder.add(
                        ExitLadderSlice(
                            pct = s.optInt("pct", 100),
                            exitCostPct = s.optDouble("exitCostPct", cost100),
                            proceedsUsd = s.optDouble("proceedsUsd", proceeds),
                        ),
                    )
                }
            }

            val historyArr = item.optJSONArray("exitCostHistory24h")
            val parsedHistory = mutableListOf<Double>()
            if (historyArr != null) {
                for (j in 0 until historyArr.length()) {
                    parsedHistory.add(historyArr.optDouble(j, cost100))
                }
            }

            val secObj = item.optJSONObject("security")
            val security = if (secObj != null) {
                TokenSecurityInfo(
                    mintAuthorityActive = secObj.optBoolean("mintAuthorityActive", false),
                    freezeAuthorityActive = secObj.optBoolean("freezeAuthorityActive", false),
                    isHoneypot = secObj.optBoolean("isHoneypot", false),
                    gtScore = secObj.optInt("gtScore", 70),
                )
            } else {
                TokenSecurityInfo(
                    mintAuthorityActive = false,
                    freezeAuthorityActive = false,
                    isHoneypot = false,
                    gtScore = 70,
                )
            }

            positions.add(
                TokenPosition(
                    mint = mint,
                    symbol = symbol,
                    name = name,
                    mark = symbol.take(3),
                    markColor = badgePalette[abs(mint.hashCode()) % badgePalette.size],
                    imageUrl = imageUrl,
                    decimals = decimals,
                    rawBalance = rawBalance,
                    balanceTokens = balanceTokens,
                    coinGeckoPriceUsd = priceUsd,
                    coinGeckoValueUsd = cgValue,
                    exitProceedsUsd = proceeds,
                    exitCost100Pct = cost100,
                    poolLiquidityUsd = item.optDouble("poolLiquidityUsd", 0.0),
                    liquidityChange6hPct = item.optDouble("liquidityChange6hPct", 0.0),
                    buys1h = item.optInt("buys1h", 0),
                    sells1h = item.optInt("sells1h", 0),
                    top10HoldersPct = item.optDouble("top10HoldersPct", 0.0),
                    security = security,
                    ladder = if (parsedLadder.isNotEmpty()) parsedLadder else synthesizeFallbackLadder(proceeds, cost100),
                    exitCostHistory24h = if (parsedHistory.size >= 2) parsedHistory else listOf(cost100, cost100),
                    hasActiveAlert = item.optBoolean("hasActiveAlert", false),
                ),
            )
        }

        val parsedAlerts = json.optJSONArray("alerts")?.let { parseAlertsArray(it) } ?: emptyList()

        return PositionsResponse(
            owner = owner,
            hasSgt = hasSgt,
            positions = positions,
            plans = plans,
            stale = anyStale,
            alerts = parsedAlerts,
            fetchedAtMs = json.optLong("fetchedAt", System.currentTimeMillis()),
        )
    }

    suspend fun fetchTokenDetail(
        mint: String,
        owner: String?,
        existing: TokenPosition? = null,
        isDemo: Boolean = false,
    ): Result<TokenDetailResponse> = runCatching {
        val encodedMint = URLEncoder.encode(mint, "UTF-8")
        val query = when {
            isDemo -> "?demo=1"
            !owner.isNullOrBlank() -> "?owner=${URLEncoder.encode(owner, "UTF-8")}"
            else -> ""
        }
        val json = requestJson("GET", "$baseUrl/token/$encodedMint$query", null)

        val symbol = json.optString("symbol", existing?.symbol ?: mint.take(4))
        val name = json.optString("name", existing?.name ?: symbol)
        val imageUrl = json.optString("imageUrl").takeIf { it.startsWith("http") } ?: existing?.imageUrl
        val priceUsd = json.optDouble("coinGeckoPriceUsd", existing?.coinGeckoPriceUsd ?: 0.0)
        val balanceTokens = json.optDouble("balanceTokens", existing?.balanceTokens ?: 0.0)
        val rawBalance = json.optString("rawBalance", existing?.rawBalance ?: "0")
        val decimals = json.optInt("decimals", existing?.decimals ?: 6)
        val cgValue = balanceTokens * priceUsd

        val ladderArr = json.optJSONArray("ladder") ?: JSONArray()
        val parsedLadder = mutableListOf<ExitLadderSlice>()
        for (i in 0 until ladderArr.length()) {
            val s = ladderArr.getJSONObject(i)
            parsedLadder.add(
                ExitLadderSlice(
                    pct = s.optInt("pct", 100),
                    exitCostPct = s.optDouble("exitCostPct", 0.0),
                    proceedsUsd = s.optDouble("proceedsUsd", 0.0),
                ),
            )
        }
        val slice100 = parsedLadder.lastOrNull()
        val proceeds100 = slice100?.proceedsUsd ?: existing?.exitProceedsUsd ?: 0.0
        val cost100 = slice100?.exitCostPct ?: existing?.exitCost100Pct ?: 0.0

        val historyArr = json.optJSONArray("exitCostHistory24h") ?: JSONArray()
        val history = mutableListOf<Double>()
        for (i in 0 until historyArr.length()) {
            history.add(historyArr.optDouble(i, cost100))
        }
        if (history.size < 2) {
            history.clear()
            history.addAll(existing?.exitCostHistory24h ?: listOf(cost100, cost100))
        }

        val secObj = json.optJSONObject("security")
        val security = if (secObj != null) {
            TokenSecurityInfo(
                mintAuthorityActive = secObj.optBoolean("mintAuthorityActive", false),
                freezeAuthorityActive = secObj.optBoolean("freezeAuthorityActive", false),
                isHoneypot = secObj.optBoolean("isHoneypot", false),
                gtScore = secObj.optInt("gtScore", 70),
            )
        } else {
            existing?.security ?: TokenSecurityInfo(false, false, false, 70)
        }

        val planObj = json.optJSONObject("plan")
        val plan = planObj?.let { parsePlan(mint, it) }

        val updated = TokenPosition(
            mint = mint,
            symbol = symbol,
            name = name,
            mark = existing?.mark ?: symbol.take(3),
            markColor = existing?.markColor ?: badgePalette[abs(mint.hashCode()) % badgePalette.size],
            imageUrl = imageUrl,
            decimals = decimals,
            rawBalance = rawBalance,
            balanceTokens = balanceTokens,
            coinGeckoPriceUsd = priceUsd,
            coinGeckoValueUsd = if (cgValue > 0) cgValue else existing?.coinGeckoValueUsd ?: 0.0,
            exitProceedsUsd = proceeds100,
            exitCost100Pct = cost100,
            poolLiquidityUsd = json.optDouble("poolLiquidityUsd", existing?.poolLiquidityUsd ?: 0.0),
            liquidityChange6hPct = json.optDouble("liquidityChange6hPct", existing?.liquidityChange6hPct ?: 0.0),
            buys1h = json.optInt("buys1h", existing?.buys1h ?: 0),
            sells1h = json.optInt("sells1h", existing?.sells1h ?: 0),
            top10HoldersPct = json.optDouble("top10HoldersPct", existing?.top10HoldersPct ?: 0.0),
            security = security,
            ladder = if (parsedLadder.isNotEmpty()) parsedLadder else existing?.ladder ?: synthesizeFallbackLadder(proceeds100, cost100),
            exitCostHistory24h = history,
            hasActiveAlert = existing?.hasActiveAlert ?: false,
        )

        TokenDetailResponse(
            position = updated,
            plan = plan,
            stale = json.optBoolean("stale", false),
        )
    }

    suspend fun fetchAlerts(owner: String): Result<List<ExitAlert>> = runCatching {
        val encoded = URLEncoder.encode(owner, "UTF-8")
        val json = requestJson("GET", "$baseUrl/alerts?owner=$encoded", null)
        val arr = json.optJSONArray("alerts") ?: JSONArray()
        parseAlertsArray(arr)
    }

    private fun parseAlertsArray(arr: JSONArray): List<ExitAlert> {
        val alerts = mutableListOf<ExitAlert>()
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val severity = when (item.optString("severity")) {
                "Critical" -> AlertSeverity.Critical
                "Warning" -> AlertSeverity.Warning
                else -> AlertSeverity.Info
            }
            val ts = item.optLong("ts", now)
            alerts.add(
                ExitAlert(
                    id = item.optString("id", "alert-$i"),
                    mint = item.optString("mint"),
                    symbol = item.optString("symbol", "TOKEN"),
                    title = item.optString("title", "Exit alert"),
                    detail = item.optString("detail", ""),
                    timeAgo = formatTimeAgo(now - ts),
                    severity = severity,
                    suggestedSellPct = item.optInt("suggestedSellPct", 25),
                ),
            )
        }
        return alerts
    }

    suspend fun createOrder(
        inputMint: String,
        amountRaw: String,
        taker: String,
    ): Result<JupiterOrderResponse> = runCatching {
        val body = JSONObject().apply {
            put("inputMint", inputMint)
            put("amount", amountRaw)
            put("taker", taker)
        }
        val json = requestJson("POST", "$baseUrl/order", body)
        val requestId = json.nonBlankString("requestId")
        val tx = json.nonBlankString("transaction")
        if (requestId == null || tx == null) {
            throw IllegalStateException(
                json.nonBlankString("errorMessage") ?: json.nonBlankString("error")
                    ?: "Jupiter could not prepare a swap for this amount.",
            )
        }
        JupiterOrderResponse(
            requestId = requestId,
            transactionBase64 = tx,
            outAmountRaw = json.optString("outAmount", json.optString("outputAmount", "0")),
            expireAt = json.nonBlankString("expireAt"),
            lastValidBlockHeight = json.nonBlankString("lastValidBlockHeight"),
        )
    }

    suspend fun executeOrder(
        requestId: String,
        signedTransactionBase64: String,
        lastValidBlockHeight: String?,
    ): Result<JupiterExecuteResponse> = runCatching {
        val body = JSONObject().apply {
            put("requestId", requestId)
            put("signedTransaction", signedTransactionBase64)
            if (lastValidBlockHeight != null) put("lastValidBlockHeight", lastValidBlockHeight)
        }
        val json = requestJson("POST", "$baseUrl/execute", body)
        val state = json.optString("state", json.optString("status", "unknown"))
        val signature = json.nonBlankString("signature")
        val error = json.nonBlankString("error")
        JupiterExecuteResponse(
            state = state,
            signature = signature,
            error = error,
            outputUsdc = (json.nonBlankString("outputAmountResult") ?: json.nonBlankString("totalOutputAmount"))
                ?.toLongOrNull()?.takeIf { it >= 0 }?.div(1_000_000.0),
        )
    }

    private fun JSONObject.nonBlankString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    suspend fun savePlan(
        owner: String,
        plan: ExitPlanConfig,
        entryPriceUsd: Double = 0.0,
        signIn: WalletSignIn,
        fcmToken: String? = null,
    ): Result<Unit> = runCatching {
        val stepsArray = JSONArray().apply {
            plan.takeProfitSteps.forEach { step ->
                put(
                    JSONObject().apply {
                        put("multiplier", step.multiplier)
                        put("sellPct", step.sellPct)
                        put("enabled", step.enabled)
                    },
                )
            }
        }
        val body = JSONObject().apply {
            put("owner", owner)
            put("armed", plan.armed)
            put("maxExitCostPct", plan.maxExitCostPct)
            put("liquidityDropPct", plan.liquidityDropPct)
            put("whaleAlertEnabled", plan.whaleAlertEnabled)
            put("defaultSellPct", plan.defaultSellPct)
            put("triggerMode", plan.triggerMode.name)
            put("entryPriceUsd", entryPriceUsd)
            put("takeProfitSteps", stepsArray)
            if (fcmToken != null) put("fcmToken", fcmToken)
        }
        val encodedMint = URLEncoder.encode(plan.mint, "UTF-8")
        walletRequest(owner, signIn, "PUT", "/plans/$encodedMint", body)
    }

    suspend fun deletePlan(owner: String, mint: String, signIn: WalletSignIn): Result<Unit> = runCatching {
        val encodedMint = URLEncoder.encode(mint, "UTF-8")
        val encodedOwner = URLEncoder.encode(owner, "UTF-8")
        walletRequest(owner, signIn, "DELETE", "/plans/$encodedMint?owner=$encodedOwner", null)
    }

    suspend fun registerDevice(owner: String, fcmToken: String, signIn: WalletSignIn): Result<Unit> = runCatching {
        walletRequest(owner, signIn, "POST", "/devices", deviceRegistration(owner, fcmToken))
    }

    suspend fun refreshDeviceRegistration(owner: String, fcmToken: String) {
        val session = walletSession?.takeIf {
            it.url == baseUrl && it.owner == owner && it.expiresAt > System.currentTimeMillis()
        } ?: return
        try {
            requestJson(
                "POST", "${session.url}/devices", deviceRegistration(owner, fcmToken),
                sessionToken = session.token, followRedirects = false,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A network error or expired session can be retried from Profile or the next plan save.
        }
    }

    private fun deviceRegistration(owner: String, fcmToken: String) =
        JSONObject().put("owner", owner).put("fcmToken", fcmToken)

    private suspend fun walletRequest(
        owner: String,
        signIn: WalletSignIn,
        method: String,
        path: String,
        body: JSONObject?,
    ): JSONObject {
        val url = baseUrl
        val session = getWalletSession(url, owner, signIn)
        check(baseUrl == url) { "Backend address changed. Try again." }
        try {
            return requestJson(method, "$url$path", body, sessionToken = session.token)
        } catch (error: HttpStatusException) {
            if (error.status != 401) throw error
            if (walletSession == session) clearWalletSession()
            val refreshed = getWalletSession(url, owner, signIn)
            check(baseUrl == url) { "Backend address changed. Try again." }
            return requestJson(method, "$url$path", body, sessionToken = refreshed.token)
        }
    }

    private suspend fun getWalletSession(url: String, owner: String, signIn: WalletSignIn): WalletSession =
        sessionLock.withLock {
            check(baseUrl == url) { "Backend address changed. Try again." }
            walletSession?.takeIf {
                it.url == url && it.owner == owner && it.expiresAt > System.currentTimeMillis() + 30_000
            }?.let { return@withLock it }

            val challenge = requestJson(
                "POST", "$url/auth/challenge", JSONObject().put("owner", owner), followRedirects = false,
            )
            val payload = challenge.getJSONObject("payload")
            val domain = payload.getString("domain")
            val uri = payload.getString("uri")
            val chain = payload.getString("chainId")
            val version = payload.getString("version")
            val statement = payload.getString("statement")
            check(payload.getString("address") == owner && uri == EXYT_IDENTITY_URI &&
                domain == "exyt.app" && chain == "solana:mainnet" && version == "1" &&
                statement == "Sign in to exyt to manage your exit plans and notifications."
            ) { "Unexpected wallet verification request." }

            val proof = signIn(
                SeekerSignInPayload(
                    address = owner,
                    domain = domain,
                    uri = uri,
                    chainId = chain,
                    version = version,
                    statement = statement,
                    nonce = payload.getString("nonce"),
                    issuedAt = payload.getString("issuedAt"),
                    expirationTime = payload.getString("expirationTime"),
                ),
            )
            check(baseUrl == url) { "Backend address changed. Try again." }
            val verification = JSONObject()
                .put("challenge", challenge.getString("challenge"))
                .put("signature", proof.signatureBase64)
                .put("signedMessage", proof.signedMessageBase64)
            val response = requestJson("POST", "$url/auth/verify", verification, followRedirects = false)
            check(baseUrl == url) { "Backend address changed. Try again." }
            WalletSession(url, owner, response.getString("token"), response.getLong("expiresAt"))
                .also { walletSession = it }
    }

    private fun parsePlan(mint: String, obj: JSONObject): ExitPlanConfig {
        val stepsArr = obj.optJSONArray("takeProfitSteps") ?: JSONArray()
        val steps = mutableListOf<TakeProfitStep>()
        for (i in 0 until stepsArr.length()) {
            val s = stepsArr.getJSONObject(i)
            steps.add(
                TakeProfitStep(
                    multiplier = s.optDouble("multiplier", 2.0),
                    sellPct = s.optInt("sellPct", 25),
                    enabled = s.optBoolean("enabled", true),
                ),
            )
        }
        val mode = if (obj.optString("triggerMode") == TriggerMode.AlertOnly.name) {
            TriggerMode.AlertOnly
        } else {
            TriggerMode.AlertAndSell
        }
        return ExitPlanConfig(
            mint = mint,
            armed = obj.optBoolean("armed", true),
            maxExitCostPct = obj.optInt("maxExitCostPct", 10),
            liquidityDropPct = obj.optInt("liquidityDropPct", 25),
            whaleAlertEnabled = obj.optBoolean("whaleAlertEnabled", true),
            takeProfitSteps = if (steps.isNotEmpty()) steps else ExitPlanConfig(mint).takeProfitSteps,
            defaultSellPct = obj.optInt("defaultSellPct", 25),
            triggerMode = mode,
        )
    }

    private fun synthesizeFallbackLadder(proceeds100: Double, cost100: Double): List<ExitLadderSlice> =
        listOf(
            ExitLadderSlice(10, (cost100 * 0.2).coerceAtLeast(0.0), proceeds100 * 0.10),
            ExitLadderSlice(25, (cost100 * 0.4).coerceAtLeast(0.0), proceeds100 * 0.25),
            ExitLadderSlice(50, (cost100 * 0.65).coerceAtLeast(0.0), proceeds100 * 0.50),
            ExitLadderSlice(100, cost100, proceeds100),
        )

    private fun formatTimeAgo(deltaMs: Long): String {
        val mins = (deltaMs.coerceAtLeast(0L) / 60_000L)
        return when {
            mins < 1 -> "Just now"
            mins < 60 -> "$mins min ago"
            mins < 24 * 60 -> "${mins / 60}h ago"
            else -> "${mins / (24 * 60)}d ago"
        }
    }

    private suspend fun requestJson(
        method: String,
        urlString: String,
        body: JSONObject?,
        sessionToken: String? = null,
        followRedirects: Boolean = sessionToken == null,
        readTimeoutMs: Int = 20_000,
    ): JSONObject = withContext(Dispatchers.IO) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = followRedirects
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (sessionToken != null) setRequestProperty("Authorization", "Bearer $sessionToken")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            val json = if (text.isNotBlank()) JSONObject(text) else JSONObject()
            if (code !in 200..299) {
                val msg = json.optString("error").ifBlank { "HTTP $code" }
                throw HttpStatusException(code, msg)
            }
            json
        } finally {
            conn.disconnect()
        }
    }
}

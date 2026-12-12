package app.exitplan.mobile.data

import android.content.Context

/**
 * Lightweight SharedPreferences cache for last-known portfolio JSON payloads.
 * Enables 0ms cold-start / wallet-switch rendering while live quotes refresh in the background.
 */
object PortfolioCache {
    private const val PREFS_NAME = "exyt_public_quotes_v2"
    private const val MAX_AGE_MS = 15 * 60_000L

    private fun dataKey(baseUrl: String, scope: String): String = "json:${baseUrl.hashCode()}:$scope"
    private fun timeKey(baseUrl: String, scope: String): String = "ts:${baseUrl.hashCode()}:$scope"

    fun save(context: Context, baseUrl: String, scope: String, rawJson: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(dataKey(baseUrl, scope), rawJson)
            .putLong(timeKey(baseUrl, scope), System.currentTimeMillis())
            .apply()
    }

    fun load(context: Context, baseUrl: String, scope: String): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedAt = prefs.getLong(timeKey(baseUrl, scope), 0L)
        if (savedAt <= 0L || System.currentTimeMillis() - savedAt > MAX_AGE_MS) return null
        return prefs.getString(dataKey(baseUrl, scope), null)?.takeIf { it.isNotBlank() }
    }
}

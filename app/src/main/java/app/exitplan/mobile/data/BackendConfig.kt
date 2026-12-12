package app.exitplan.mobile.data

import android.content.Context
import app.exitplan.mobile.BuildConfig

// These production URLs share a Worker and device registry. Leave custom servers alone.
internal fun migrateBackend(url: String): String = when (url) {
    "https://exyt-api.erayjs.workers.dev", EXYT_IDENTITY_URI -> "$EXYT_IDENTITY_URI/api"
    else -> url
}

object BackendConfig {
    private const val PREFS_NAME = "exyt_backend_prefs"
    private const val KEY_API_BASE_URL = "api_base_url"

    fun getBaseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_API_BASE_URL, null)?.trim()?.trimEnd('/')
        return if (!saved.isNullOrBlank() && (saved.startsWith("http://") || saved.startsWith("https://"))) {
            migrateBackend(saved)
        } else {
            BuildConfig.API_BASE_URL.trimEnd('/')
        }
    }

    fun setBaseUrl(context: Context, rawUrl: String): String {
        val normalized = normalizeUrl(rawUrl)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_API_BASE_URL, normalized)
            .apply()
        return normalized
    }

    fun resetBaseUrl(context: Context): String {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_API_BASE_URL)
            .apply()
        return BuildConfig.API_BASE_URL.trimEnd('/')
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return BuildConfig.API_BASE_URL.trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            migrateBackend(trimmed)
        } else {
            "http://$trimmed"
        }
    }
}

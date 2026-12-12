package app.exitplan.mobile.push

import android.app.NotificationManager
import app.exitplan.mobile.data.migrateBackend
import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

internal fun walletTag(owner: String): String =
    MessageDigest.getInstance("SHA-256").digest(owner.toByteArray()).toHexString()

internal fun acceptsPush(preview: Boolean, tag: String?, active: String?): Boolean =
    preview || (!active.isNullOrBlank() && active == tag)

internal class WalletPushBinding(context: Context) {
    private val prefs = context.getSharedPreferences("exyt_push_binding", Context.MODE_PRIVATE)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    val activeTag get() = prefs.getString("owner", null)?.let(::walletTag)

    fun select(owner: String?, url: String) {
        val previous = prefs.getString("owner", null)
        val backend = prefs.getString("url", null)
        if (owner == previous && backend != null && migrateBackend(backend) == url) {
            if (backend != url) prefs.edit { putString("url", url) }
            return
        }
        val oldKey = prefs.getString("key", null)
        prefs.edit {
            if (previous != null && oldKey != null && backend != null) {
                putString("revoke:$oldKey", "$backend\n$previous")
            }
            putString("url", url)
            putString("owner", owner)
            putString("key", owner?.let { SecureRandom().generateSeed(32).toHexString() })
        }
        if (previous != null || owner == null) notifications.cancelAll()
    }

    fun key(owner: String, url: String): String {
        check(owner == prefs.getString("owner", null) && url == prefs.getString("url", null)) {
            "Wallet changed. Reopen the profile."
        }
        return checkNotNull(prefs.getString("key", null))
    }

    suspend fun flush(url: String, revoke: suspend (String, String) -> Unit) {
        for ((name, value) in prefs.all) {
            if (!name.startsWith("revoke:") || value !is String || migrateBackend(value.substringBefore('\n')) != url) continue
            revoke(value.substringAfter('\n'), name.removePrefix("revoke:"))
            prefs.edit { remove(name) }
        }
    }
}

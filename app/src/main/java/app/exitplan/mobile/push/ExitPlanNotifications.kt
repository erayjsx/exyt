package app.exitplan.mobile.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.exitplan.mobile.MainActivity
import app.exitplan.mobile.R

object ExitPlanNotifications {
    const val CHANNEL_ID = "exit_plan_alerts"
    private const val CHANNEL_NAME = "exyt Alerts"
    private const val CHANNEL_DESC = "Liquidity drops, exit cost thresholds, and take-profit triggers"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = CHANNEL_DESC
            enableVibration(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun showAlertNotification(
        context: Context,
        mint: String,
        symbol: String,
        pct: Int,
        title: String,
        detail: String,
        openSell: Boolean = true,
        demo: Boolean = false,
    ): Boolean {
        ensureChannel(context)
        if (!hasPermission(context)) return false

        val deepLinkUri = if (openSell) {
            Uri.Builder().scheme("exyt").authority("sell")
                .appendQueryParameter("mint", mint)
                .appendQueryParameter("pct", pct.toString())
                .appendQueryParameter("reason", title)
                .build()
        } else {
            Uri.parse("exyt://alerts")
        }

        val launchIntent = Intent(Intent.ACTION_VIEW, deepLinkUri, context, MainActivity::class.java).apply {
            putExtra("demoPreview", demo)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val requestCode = (mint.hashCode() * 31) + pct
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_exyt_fg)
            .setContentTitle(if (demo) "Demo · $title" else title)
            .setContentText("$detail · Powered by CoinGecko API")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$detail · Powered by CoinGecko API"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        if (openSell) notification.addAction(0, "Sell $pct% $symbol", pendingIntent)

        NotificationManagerCompat.from(context).notify(requestCode, notification.build())
        return true
    }
}

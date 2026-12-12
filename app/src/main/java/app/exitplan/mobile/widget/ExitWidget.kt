package app.exitplan.mobile.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.edit
import android.view.View
import android.widget.RemoteViews
import app.exitplan.mobile.MainActivity
import app.exitplan.mobile.R
import app.exitplan.mobile.data.ExitPlanApi
import app.exitplan.mobile.data.PositionsResponse
import kotlinx.coroutines.*
import android.text.format.DateUtils

class ExitWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        schedule(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == REFRESH) schedule(context) else super.onReceive(context, intent)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(JobScheduler::class.java).cancel(JOB)
        prefs(context).edit { clear() }
    }

    companion object {
        private const val JOB = 21012
        private const val REFRESH = "app.exitplan.mobile.WIDGET_REFRESH"
        private fun provider(context: Context) = ComponentName(context, ExitWidget::class.java)
        private fun prefs(context: Context) = context.getSharedPreferences("widget_source", Context.MODE_PRIVATE)
        fun owner(context: Context): String? = prefs(context).getString("owner", null)
        fun installed(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(provider(context)).isNotEmpty()

        fun pin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(provider(context), null, null)
        }

        fun select(context: Context, wallet: String?) {
            prefs(context).edit { putString("owner", wallet) }
            render(context, wallet, null, "Updating…")
            schedule(context)
        }

        private fun schedule(context: Context) {
            if (!installed(context)) return
            val job = JobInfo.Builder(JOB, ComponentName(context, WidgetRefreshJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(0).build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun render(context: Context, wallet: String?, response: PositionsResponse?, status: String = "Refresh failed") {
            if (owner(context) != wallet || !installed(context)) return
            val views = RemoteViews(context.packageName, R.layout.exit_widget)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val launch = Intent(context, MainActivity::class.java).putExtra("widgetDemo", wallet == null)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(R.id.widget_panel, PendingIntent.getActivity(context, JOB, launch, flags))
            val refresh = Intent(context, ExitWidget::class.java).setAction(REFRESH)
            views.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(context, JOB, refresh, flags))
            val link = Intent(Intent.ACTION_VIEW, "https://www.coingecko.com/en/api".toUri())
            val source = PendingIntent.getActivity(context, JOB + 1, link, flags)
            views.setOnClickPendingIntent(R.id.widget_source, source)
            views.setOnClickPendingIntent(R.id.widget_spot, source)
            val summary = response?.let(::summarize)
            views.setTextViewText(R.id.widget_scope, context.getString(if (wallet == null) R.string.widget_demo_title else R.string.widget_title))
            views.setTextViewText(R.id.widget_amount, summary?.amount ?: status)
            val spot = summary?.spot.orEmpty()
            views.setViewVisibility(R.id.widget_spot, if (spot.isBlank()) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_spot, spot)
            views.setContentDescription(R.id.widget_spot, context.getString(R.string.widget_spot_source, spot))
            views.setTextViewText(R.id.widget_coverage, summary?.coverage.orEmpty())
            val share = summary?.proceedsPermille
            views.setViewVisibility(R.id.widget_split, if (share == null) View.GONE else View.VISIBLE)
            views.setProgressBar(R.id.widget_split, 1000, share ?: 0, false)
            views.setTextViewText(R.id.widget_cost, summary?.cost.orEmpty())
            views.setTextViewText(R.id.widget_risk, summary?.risk.orEmpty())
            val time = response?.let {
                val format = if (DateUtils.isToday(it.fetchedAtMs)) DateUtils.FORMAT_SHOW_TIME
                    else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                DateUtils.formatDateTime(context, it.fetchedAtMs, format)
            }
            val stamp = if (time == null) "" else if (response.stale) "Cached · $time" else time
            views.setTextViewText(R.id.widget_time, stamp)
            AppWidgetManager.getInstance(context).updateAppWidget(provider(context), views)
        }
    }
}

class WidgetRefreshJob : JobService() {
    private var request: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val wallet = ExitWidget.owner(this)
        request = CoroutineScope(Dispatchers.Main).launch {
            val api = ExitPlanApi()
            val result = if (wallet == null) api.fetchDemoPositions() else api.fetchPositions(wallet)
            ensureActive()
            ExitWidget.render(this@WidgetRefreshJob, wallet, result.getOrNull())
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        request?.cancel()
        return false
    }
}

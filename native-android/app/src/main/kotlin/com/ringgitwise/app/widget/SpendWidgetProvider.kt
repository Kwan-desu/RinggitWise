package com.ringgitwise.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.ringgitwise.app.MainActivity
import com.ringgitwise.app.R
import com.ringgitwise.app.data.SpendSnapshot
import com.ringgitwise.app.data.WidgetBridge
import com.ringgitwise.app.data.formatDueLabel
import com.ringgitwise.app.ui.theme.AppThemeMode
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Home-screen widget: today's spend, budget left this month, and the next bill due.
 * Adapts across 4x2, 2x2, 2x1/4x1, and 1x2 grid cells and follows Dark / Light / Light Grey themes.
 */
class SpendWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEW_DAY || intent.action in CLOCK_CHANGES) WidgetBridge.requestRefresh(context)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(newDayIntent(context))
    }

    /** Redraws just after midnight, when "today" and "safe today" start over. */
    private fun scheduleNewDay(context: Context) {
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 30)
        }
        context.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC, midnight.timeInMillis, newDayIntent(context))
    }

    private fun newDayIntent(context: Context) = PendingIntent.getBroadcast(
        context, 7, Intent(context, SpendWidgetProvider::class.java).setAction(ACTION_NEW_DAY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private companion object {
        const val ACTION_NEW_DAY = "com.ringgitwise.app.action.NEW_DAY"
        val CLOCK_CHANGES = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        scheduleNewDay(context)
        val snap = WidgetBridge.snapshot(context)
        val theme = resolveThemeMode(context)
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            updateWidget(context, appWidgetManager, id, options, snap, theme)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val snap = WidgetBridge.snapshot(context)
        val theme = resolveThemeMode(context)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions, snap, theme)
    }

    private fun resolveThemeMode(context: Context): AppThemeMode = when (WidgetBridge.loadThemeMode(context)) {
        "light" -> AppThemeMode.LIGHT
        "light_grey" -> AppThemeMode.LIGHT_GREY
        "system" -> {
            val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            if (night) AppThemeMode.DARK else AppThemeMode.LIGHT
        }
        else -> AppThemeMode.DARK
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        options: Bundle,
        snap: SpendSnapshot,
        theme: AppThemeMode
    ) {
        val pct = if (snap.budget > 0) ((snap.monthSpent / snap.budget) * 100).toInt().coerceIn(0, 100) else 0
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val quickAdd = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_ADD, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews(
                mapOf(
                    SizeF(40f, 85f) to build1x2Views(context, snap, pct, openApp, quickAdd, compactHeight = true, theme = theme),
                    SizeF(40f, 120f) to build1x2Views(context, snap, pct, openApp, quickAdd, compactHeight = false, theme = theme),
                    SizeF(125f, 50f) to buildRegularViews(context, snap, pct, openApp, quickAdd, widthDp = 150, heightDp = 75, theme = theme),
                    SizeF(125f, 115f) to buildRegularViews(context, snap, pct, openApp, quickAdd, widthDp = 160, heightDp = 130, theme = theme),
                    SizeF(215f, 50f) to buildRegularViews(context, snap, pct, openApp, quickAdd, widthDp = 250, heightDp = 75, theme = theme),
                    SizeF(215f, 115f) to buildRegularViews(context, snap, pct, openApp, quickAdd, widthDp = 250, heightDp = 135, theme = theme)
                )
            )
        } else {
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130)
            if (minWidth < 125) {
                build1x2Views(context, snap, pct, openApp, quickAdd, compactHeight = minHeight < 115, theme = theme)
            } else {
                buildRegularViews(context, snap, pct, openApp, quickAdd, minWidth, minHeight, theme = theme)
            }
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun build1x2Views(
        context: Context,
        snap: SpendSnapshot,
        pct: Int,
        openApp: PendingIntent,
        quickAdd: PendingIntent,
        compactHeight: Boolean,
        theme: AppThemeMode
    ): RemoteViews {
        val layout = if (theme == AppThemeMode.DARK) R.layout.widget_spend_1x2 else R.layout.widget_spend_1x2_light
        val views = RemoteViews(context.packageName, layout)
        if (theme == AppThemeMode.LIGHT_GREY) {
            views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_light_grey)
        }
        views.setTextViewText(R.id.widget_1x2_today, compactRm(snap.todaySpent))
        views.setProgressBar(R.id.widget_1x2_progress, 100, pct, false)
        views.setTextViewText(R.id.widget_1x2_pct, "$pct%")

        val leftLabel = if (snap.remaining >= 0) {
            "${compactRm(snap.remaining)} left"
        } else {
            "${compactRm(abs(snap.remaining))} over"
        }
        views.setTextViewText(R.id.widget_1x2_left, leftLabel)
        views.setViewVisibility(R.id.widget_1x2_left, if (compactHeight) View.GONE else View.VISIBLE)

        views.setOnClickPendingIntent(R.id.widget_root, openApp)
        views.setOnClickPendingIntent(R.id.widget_add, quickAdd)
        return views
    }

    private fun buildRegularViews(
        context: Context,
        snap: SpendSnapshot,
        pct: Int,
        openApp: PendingIntent,
        quickAdd: PendingIntent,
        widthDp: Int,
        heightDp: Int,
        theme: AppThemeMode
    ): RemoteViews {
        val layout = if (theme == AppThemeMode.DARK) R.layout.widget_spend else R.layout.widget_spend_light
        val views = RemoteViews(context.packageName, layout)
        if (theme == AppThemeMode.LIGHT_GREY) {
            views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_light_grey)
            views.setInt(R.id.widget_bill_value, "setBackgroundResource", R.drawable.widget_chip_bg_light_grey)
        }
        val narrow = widthDp < 200
        views.setTextViewText(
            R.id.widget_today_value,
            if (narrow) compactRm(snap.todaySpent) else rm(snap.todaySpent)
        )
        views.setTextViewText(
            R.id.widget_left_value,
            if (narrow) compactRm(abs(snap.remaining)) else rm(abs(snap.remaining))
        )
        views.setTextViewText(
            R.id.widget_left_caption,
            when {
                snap.remaining < 0 -> if (narrow) "over budget" else "over your ${rm(snap.budget)} budget"
                narrow -> "left • $pct% used"
                else -> "left of ${rm(snap.budget)} • $pct% used"
            }
        )
        views.setProgressBar(R.id.widget_progress, 100, pct, false)
        views.setTextViewText(
            R.id.widget_safe_value,
            if (narrow) "Safe: ${compactRm(snap.dailySafe)}" else "Safe today: ${rm(snap.dailySafe)}"
        )

        val billText = if (snap.nextBillName != null && snap.nextBillDays != null) {
            "${snap.nextBillName} • ${formatDueLabel(snap.nextBillDays)}"
        } else "No upcoming bills"
        views.setTextViewText(R.id.widget_bill_value, billText)

        views.setViewVisibility(R.id.widget_bill_value, if (heightDp < 110) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.widget_safe_value, if (heightDp < 88) View.GONE else View.VISIBLE)

        views.setOnClickPendingIntent(R.id.widget_root, openApp)
        views.setOnClickPendingIntent(R.id.widget_add, quickAdd)
        return views
    }

    private fun rm(v: Double) = String.format(Locale.US, "RM %,.2f", v)

    private fun compactRm(v: Double): String {
        val sign = if (v < 0) "-" else ""
        val a = abs(v)
        return when {
            a >= 1000.0 -> String.format(Locale.US, "%sRM %.1fk", sign, a / 1000.0)
            a >= 100.0 -> String.format(Locale.US, "%sRM %.0f", sign, a)
            a == a.toLong().toDouble() -> String.format(Locale.US, "%sRM %d", sign, a.toLong())
            else -> String.format(Locale.US, "%sRM %.1f", sign, a)
        }
    }
}

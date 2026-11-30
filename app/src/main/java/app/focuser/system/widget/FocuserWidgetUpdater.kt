package app.focuser.system.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.focuser.LOG_TAG
import app.focuser.MainActivity
import app.focuser.R
import app.focuser.core.formatHhMm
import app.focuser.data.cycle.CycleState
import app.focuser.data.cycle.Phase
import app.focuser.domain.WidgetUpdater
import app.focuser.ui.theme.PhaseColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Real [WidgetUpdater]: rebuilds the RemoteViews of every widget instance.
 * The countdown is a system Chronometer, so no per-second updates are needed.
 * [nextStartProvider] gives the next automatic start, shown in IDLE.
 * [nowProvider] is the domain clock (epoch millis).
 */
class FocuserWidgetUpdater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val nowProvider: () -> Long,
    private val nextStartProvider: suspend () -> Long?,
) : WidgetUpdater {

    override fun update(state: CycleState) {
        scope.launch {
            try {
                updateNow(state)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "widget update failed", e)
            }
        }
    }

    suspend fun updateNow(state: CycleState) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, FocuserWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val nextStart = if (state.phase == Phase.IDLE) nextStartProvider() else null
        manager.updateAppWidget(ids, buildViews(state, nextStart))
        Log.d(LOG_TAG, "widget updated ${state.phase} (${ids.size})")
    }

    private fun buildViews(state: CycleState, nextStart: Long?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_focuser)
        val color = when (state.phase) {
            Phase.FOCUS -> PhaseColors.Focus
            Phase.BREAK -> PhaseColors.Break
            Phase.LONG_BREAK -> PhaseColors.LongBreak
            Phase.IDLE -> PhaseColors.Idle
        }.toArgb()
        views.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(color))
        views.setTextViewText(R.id.widget_phase, context.getString(phaseName(state.phase)))

        val paused = state.pausedRemainingMillis
        when {
            state.phase == Phase.IDLE -> {
                views.setViewVisibility(R.id.widget_chrono, View.GONE)
                views.setTextViewText(
                    R.id.widget_until,
                    if (nextStart != null) context.getString(R.string.widget_idle_until, formatHhMm(nextStart))
                    else context.getString(R.string.widget_idle_none),
                )
            }
            paused != null -> {
                views.setViewVisibility(R.id.widget_chrono, View.VISIBLE)
                views.setChronometerCountDown(R.id.widget_chrono, true)
                views.setChronometer(R.id.widget_chrono, SystemClock.elapsedRealtime() + paused, null, false)
                views.setTextViewText(R.id.widget_until, context.getString(R.string.dashboard_paused))
            }
            else -> {
                val remaining = (state.phaseEndsAt - nowProvider()).coerceAtLeast(0)
                views.setViewVisibility(R.id.widget_chrono, View.VISIBLE)
                views.setChronometerCountDown(R.id.widget_chrono, true)
                views.setChronometer(R.id.widget_chrono, SystemClock.elapsedRealtime() + remaining, null, true)
                views.setTextViewText(R.id.widget_until, context.getString(R.string.phase_end_until, formatHhMm(state.phaseEndsAt)))
            }
        }
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        return views
    }

    private fun phaseName(phase: Phase) = when (phase) {
        Phase.FOCUS -> R.string.notif_title_focus
        Phase.BREAK -> R.string.notif_title_break
        Phase.LONG_BREAK -> R.string.notif_title_long_break
        Phase.IDLE -> R.string.phase_idle
    }
}

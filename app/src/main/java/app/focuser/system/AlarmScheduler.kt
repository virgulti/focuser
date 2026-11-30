package app.focuser.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import app.focuser.LOG_TAG
import app.focuser.MainActivity
import app.focuser.domain.AlarmKind
import app.focuser.domain.AlarmSchedulerPort

/** Real [AlarmSchedulerPort]: a single alarm (requestCode 1001) delivered to [PhaseAlarmReceiver]. */
class AlarmScheduler(private val context: Context) : AlarmSchedulerPort {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(atMillis: Long, kind: AlarmKind) {
        val operation = operationIntent(kind, PendingIntent.FLAG_UPDATE_CURRENT)!!
        if (alarmManager.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(
                context, SHOW_REQUEST_CODE, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), operation)
        } else {
            Log.w(LOG_TAG, "Exact alarms not permitted: falling back to setAndAllowWhileIdle")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
        }
        Log.d(LOG_TAG, "alarm scheduled: $kind at $atMillis")
    }

    override fun cancel() {
        operationIntent(AlarmKind.PHASE_END, PendingIntent.FLAG_NO_CREATE)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        Log.d(LOG_TAG, "alarm cancelled")
    }

    private fun operationIntent(kind: AlarmKind, flag: Int): PendingIntent? {
        val intent = Intent(context, PhaseAlarmReceiver::class.java).putExtra(EXTRA_KIND, kind.name)
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or flag)
    }

    companion object {
        const val REQUEST_CODE = 1001
        private const val SHOW_REQUEST_CODE = 1002
        const val EXTRA_KIND = "kind"
    }
}

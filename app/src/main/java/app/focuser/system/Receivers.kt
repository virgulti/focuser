package app.focuser.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.focuser.FocuserApp
import app.focuser.LOG_TAG
import app.focuser.domain.CycleController
import kotlinx.coroutines.launch

/** Runs [block] on the application scope, keeping the receiver alive with goAsync(). */
internal fun BroadcastReceiver.runAsync(context: Context, label: String, block: suspend (CycleController) -> Unit) {
    val container = (context.applicationContext as FocuserApp).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            Log.d(LOG_TAG, "receiver: $label")
            container.cycleController.loadState()
            block(container.cycleController)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "receiver $label failed", e)
        } finally {
            pending.finish()
        }
    }
}

class PhaseAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runAsync(context, "alarm ${intent.getStringExtra(AlarmScheduler.EXTRA_KIND)}") { it.handleAlarm() }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runAsync(context, "boot/replaced ${intent.action}") { it.reconcile() }
    }
}

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runAsync(context, "time change ${intent.action}") { it.reconcile() }
    }
}

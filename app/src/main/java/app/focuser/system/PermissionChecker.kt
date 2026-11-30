package app.focuser.system

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class AppPermission(val critical: Boolean) {
    NOTIFICATIONS(true),
    EXACT_ALARMS(true),
    FULL_SCREEN_INTENT(false),
    BATTERY_OPTIMIZATION(false),
}

/** Snapshot of which permissions are granted. Pure, unit-testable. */
data class PermissionState(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val fullScreenIntent: Boolean,
    val batteryUnrestricted: Boolean,
) {
    fun isGranted(p: AppPermission): Boolean = when (p) {
        AppPermission.NOTIFICATIONS -> notifications
        AppPermission.EXACT_ALARMS -> exactAlarms
        AppPermission.FULL_SCREEN_INTENT -> fullScreenIntent
        AppPermission.BATTERY_OPTIMIZATION -> batteryUnrestricted
    }

    /** All missing permissions, in display order. */
    fun missing(): List<AppPermission> = AppPermission.entries.filterNot { isGranted(it) }

    /** True if notifications or exact alarms are missing. */
    fun missingCritical(): Boolean = missing().any { it.critical }
}

/** Decides whether the app opens on the onboarding screen at launch. */
fun shouldShowOnboarding(state: PermissionState, onboardingCompleted: Boolean): Boolean =
    !onboardingCompleted || state.missingCritical()

/** Reads the real permission state from the system; reusable from Settings. */
class PermissionChecker(private val context: Context) {
    fun check(): PermissionState {
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AlarmManager::class.java)
        val pm = context.getSystemService(PowerManager::class.java)
        return PermissionState(
            notifications = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
            exactAlarms = am.canScheduleExactAlarms(),
            fullScreenIntent = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
            batteryUnrestricted = pm.isIgnoringBatteryOptimizations(context.packageName),
        )
    }

    /** System settings page for [p]; null for NOTIFICATIONS (runtime permission dialog). */
    fun settingsIntent(p: AppPermission): Intent? {
        val pkg = Uri.parse("package:${context.packageName}")
        return when (p) {
            AppPermission.NOTIFICATIONS -> null
            AppPermission.EXACT_ALARMS -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
            AppPermission.FULL_SCREEN_INTENT -> Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
            AppPermission.BATTERY_OPTIMIZATION -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
        }
    }

    /** Fallback: the app details page. */
    fun appDetailsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}

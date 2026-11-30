package app.focuser.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionStateTest {
    private val all = PermissionState(true, true, true, true)

    @Test
    fun allGranted_nothingMissing() {
        assertTrue(all.missing().isEmpty())
        assertFalse(all.missingCritical())
    }

    @Test
    fun missing_listsInOrder() {
        val s = PermissionState(false, true, false, false)
        assertEquals(
            listOf(AppPermission.NOTIFICATIONS, AppPermission.FULL_SCREEN_INTENT, AppPermission.BATTERY_OPTIMIZATION),
            s.missing(),
        )
        assertTrue(s.missingCritical())
    }

    @Test
    fun nonCriticalMissing_isNotCritical() {
        assertFalse(all.copy(fullScreenIntent = false, batteryUnrestricted = false).missingCritical())
        assertTrue(all.copy(exactAlarms = false).missingCritical())
    }

    @Test
    fun onboarding_firstLaunchOrCriticalMissing() {
        assertTrue(shouldShowOnboarding(all, onboardingCompleted = false))
        assertFalse(shouldShowOnboarding(all, onboardingCompleted = true))
        assertTrue(shouldShowOnboarding(all.copy(notifications = false), onboardingCompleted = true))
        assertFalse(shouldShowOnboarding(all.copy(batteryUnrestricted = false), onboardingCompleted = true))
    }
}

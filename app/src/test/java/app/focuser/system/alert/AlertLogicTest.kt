package app.focuser.system.alert

import app.focuser.data.cycle.Phase
import app.focuser.data.settings.AppSettings
import app.focuser.data.settings.RingMode
import app.focuser.data.settings.VibrationPatternType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AlertLogicTest {
    @Test
    fun shouldPlaySound_allCombinations() {
        val bools = listOf(true, false)
        for (sound in bools) for (silent in bools) for (follow in bools) for (ringer in RingerMode.entries) {
            val s = AppSettings(soundEnabled = sound, silentMode = silent, followRingerMode = follow)
            val expected = sound && !silent && !(follow && ringer != RingerMode.NORMAL)
            assertEquals("sound=$sound silent=$silent follow=$follow ringer=$ringer", expected, shouldPlaySound(s, ringer))
        }
    }

    @Test
    fun vibratingPhone_withFollowRinger_noSound() {
        assertFalse(shouldPlaySound(AppSettings(followRingerMode = true), RingerMode.VIBRATE))
    }

    @Test
    fun soundWhenNotFollowingRinger_evenIfPhoneSilent() {
        assertEquals(true, shouldPlaySound(AppSettings(followRingerMode = false), RingerMode.SILENT))
    }

    @Test
    fun shouldVibrate_followsSetting() {
        assertEquals(true, shouldVibrate(AppSettings(vibrationEnabled = true)))
        assertEquals(false, shouldVibrate(AppSettings(vibrationEnabled = false)))
    }

    @Test
    fun soundDuration() {
        assertEquals(5_000L, soundDurationMillis(RingMode.SHORT))
        assertEquals(60_000L, soundDurationMillis(RingMode.UNTIL_STOPPED))
    }

    @Test
    fun patterns_singleWhenFocusEnds() {
        assertArrayEquals(longArrayOf(0, 400), vibrationPattern(VibrationPatternType.SHORT, Phase.BREAK))
        assertArrayEquals(longArrayOf(0, 1200), vibrationPattern(VibrationPatternType.LONG, Phase.LONG_BREAK))
        assertArrayEquals(longArrayOf(0, 300, 200, 300, 200, 300), vibrationPattern(VibrationPatternType.TRIPLE, Phase.IDLE))
    }

    @Test
    fun patterns_doubledWhenFocusStarts() {
        assertArrayEquals(longArrayOf(0, 400, 400, 400), vibrationPattern(VibrationPatternType.SHORT, Phase.FOCUS))
        assertArrayEquals(
            longArrayOf(0, 300, 200, 300, 200, 300, 400, 300, 200, 300, 200, 300),
            vibrationPattern(VibrationPatternType.TRIPLE, Phase.FOCUS),
        )
    }

    @Test
    fun focusEndAndBreakEnd_differ() {
        for (t in VibrationPatternType.entries) {
            assertNotEquals(
                vibrationPattern(t, Phase.BREAK).toList(),
                vibrationPattern(t, Phase.FOCUS).toList(),
            )
        }
    }
}

package app.focuser.core

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeUtilsTest {
    @Test fun formatMmSs_basic() {
        assertEquals("01:05", formatMmSs(65_000))
        assertEquals("00:00", formatMmSs(0))
        assertEquals("20:00", formatMmSs(1_200_000))
    }

    @Test fun formatMmSs_negativeClampedAndOver60Minutes() {
        assertEquals("00:00", formatMmSs(-5_000))
        assertEquals("75:00", formatMmSs(75 * 60_000L))
    }

    @Test fun formatHhMm_usesZone() {
        // 2026-01-15T10:30:00Z -> 11:30 in Rome (CET)
        assertEquals("11:30", formatHhMm(1_768_473_000_000L, ZoneId.of("Europe/Rome")))
    }
}

package app.focuser.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightColorsTest {
    private val primary = Color(0xFF1E6FD9)
    private val tol = 0.01f

    private fun assertColor(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, tol)
        assertEquals(expected.green, actual.green, tol)
        assertEquals(expected.blue, actual.blue, tol)
    }

    private fun mix(a: Color, b: Color, t: Float) = Color(
        a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t,
    )

    @Test fun weightTenIsPrimary() = assertColor(primary, weightColor(10, primary))

    @Test fun weightOneIsComplementaryWithSameSV() {
        val (h, s, v) = toHsv(primary)
        val out = weightColor(1, primary)
        val (h2, s2, v2) = toHsv(out)
        assertEquals((h + 180f) % 360f, h2, 1f)
        assertEquals(s, s2, tol)
        assertEquals(v, v2, tol)
    }

    @Test fun weightZeroIsHueZeroWithSameSV() {
        val (_, s, v) = toHsv(primary)
        val (h2, s2, v2) = toHsv(weightColor(0, primary))
        assertEquals(0f, h2, 1f)
        assertEquals(s, s2, tol)
        assertEquals(v, v2, tol)
    }

    @Test fun weightSixIsTwentyPercentPrimaryOverGray() =
        assertColor(mix(NeutralGray, primary, 0.2f), weightColor(6, primary))

    @Test fun weightFiveIsTwentyPercentOrangeOverGray() =
        assertColor(mix(NeutralGray, weightColor(1, primary), 0.2f), weightColor(5, primary))

    @Test fun intermediateSteps() {
        assertColor(mix(NeutralGray, primary, 0.8f), weightColor(9, primary))
        assertColor(mix(NeutralGray, weightColor(1, primary), 0.8f), weightColor(2, primary))
    }

    @Test fun hsvRoundTrip() {
        assertColor(primary, fromHsv(toHsv(primary).first, toHsv(primary).second, toHsv(primary).third))
    }

    @Test fun strokeColorsByBand() {
        for (w in 6..10) assertColor(primary, weightStrokeColor(w, primary))
        for (w in 1..5) assertColor(weightColor(1, primary), weightStrokeColor(w, primary))
        assertColor(weightColor(0, primary), weightStrokeColor(0, primary))
    }
}

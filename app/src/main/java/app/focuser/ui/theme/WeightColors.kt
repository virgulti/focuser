package app.focuser.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

val NeutralGray = Color(0xFFE6E6E6)

/** Tiles of unassigned blocks in the Dashboard ranking: 20% black, darker than [NeutralGray] to stand out. */
val UnassignedGray = Color(0xFFCCCCCC)

/**
 * Tile color for a task weight (0..10). Pure: no android.* so it is JVM-testable.
 * 10 = primary; 9..6 = primary mixed 80/60/40/20% over gray; 5..2 = orange (primary hue + 180)
 * mixed 20/40/60/80% over gray; 1 = orange; 0 = red (primary with hue 0). S and V are kept.
 */
fun weightColor(weight: Int, primary: Color): Color {
    val w = weight.coerceIn(0, 10)
    return when (w) {
        10 -> primary
        in 6..9 -> mix(NeutralGray, primary, (w - 5) * 0.2f)
        in 2..5 -> mix(NeutralGray, complementOf(primary), (6 - w) * 0.2f)
        1 -> complementOf(primary)
        else -> withHue(primary, 0f)
    }
}

internal fun complementOf(c: Color): Color {
    val (h, _, _) = toHsv(c)
    return withHue(c, (h + 180f) % 360f)
}

internal fun withHue(c: Color, hue: Float): Color {
    val (_, s, v) = toHsv(c)
    return fromHsv(hue, s, v)
}

private fun mix(from: Color, to: Color, t: Float): Color = Color(
    red = from.red + (to.red - from.red) * t,
    green = from.green + (to.green - from.green) * t,
    blue = from.blue + (to.blue - from.blue) * t,
)

/** Returns (hue 0..360, saturation 0..1, value 0..1). */
internal fun toHsv(c: Color): Triple<Float, Float, Float> {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    val h = when {
        d == 0f -> 0f
        mx == r -> 60f * (((g - b) / d) % 6f)
        mx == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return Triple(if (h < 0f) h + 360f else h, if (mx == 0f) 0f else d / mx, mx)
}

internal fun fromHsv(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m)
}

/**
 * Stroke around the white weight number in badges: the "pure" accent of the weight band.
 * 6..10 = primary, 1..5 = orange (complement), 0 = red.
 */
fun weightStrokeColor(weight: Int, primary: Color): Color = when (weight.coerceIn(0, 10)) {
    in 6..10 -> primary
    in 1..5 -> complementOf(primary)
    else -> withHue(primary, 0f)
}

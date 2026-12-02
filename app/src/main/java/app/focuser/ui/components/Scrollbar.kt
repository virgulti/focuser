package app.focuser.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Always-visible vertical scrollbar for a [ScrollState] (Compose on Android has none built in).
 * Put it BEFORE `verticalScroll(state)` so it draws in viewport coordinates. The thumb is drawn
 * [gap] to the right of the bounds (in the page margin), so it never covers the content.
 * Nothing is drawn when the content fits.
 */
@Composable
fun Modifier.verticalScrollbar(state: ScrollState, width: Dp = 4.dp, gap: Dp = 6.dp): Modifier {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    return drawWithContent {
        drawContent()
        val max = state.maxValue
        if (max <= 0 || max == Int.MAX_VALUE) return@drawWithContent
        val viewport = size.height
        val thumb = (viewport * viewport / (viewport + max)).coerceAtLeast(24.dp.toPx())
        val top = (viewport - thumb) * state.value / max
        val w = width.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width + gap.toPx(), top),
            size = Size(w, thumb),
            cornerRadius = CornerRadius(w / 2, w / 2),
        )
    }
}

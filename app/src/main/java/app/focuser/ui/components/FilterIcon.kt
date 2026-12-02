package app.focuser.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Funnel "filter" icon (Material FilterAlt path). Defined locally because it is not in
 * material-icons-core and the extended set is not worth a dependency for one icon.
 */
val FilterIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FilterAlt",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M4.25,5.61C6.27,8.2 10,13 10,13v6c0,0.55 0.45,1 1,1h2c0.55,0 1,-0.45 1,-1v-6" +
                "c0,0 3.72,-4.8 5.74,-7.39c0.51,-0.66 0.04,-1.61 -0.79,-1.61H5.04C4.21,4 3.74,4.95 4.25,5.61z"
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

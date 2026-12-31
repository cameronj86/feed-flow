package com.prof18.feedflow.android.ui.home.components.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Dp
import com.prof18.feedflow.android.ui.style.Spacing

/** The part of a row a swipe has to cover, so that a sloppy scroll doesn't mark articles. */
private const val SWIPE_THRESHOLD_FRACTION = 0.3f

private const val DOUBLE_TAP_TIMEOUT_MILLIS = 200L

internal fun rowSwipeThreshold(rowWidth: Dp): Dp = rowWidth * SWIPE_THRESHOLD_FRACTION

/** The width of a cell in an adaptive grid whose columns are [Spacing.regular] apart. */
internal fun gridCellWidth(gridWidth: Dp, minCellWidth: Dp): Dp {
    val spacing = Spacing.regular
    val columns = ((gridWidth + spacing) / (minCellWidth + spacing)).toInt().coerceAtLeast(1)
    return (gridWidth - spacing * (columns - 1)) / columns
}

/**
 * Waits less than Android's 300 ms for the second tap of a double tap. A single tap only opens the
 * article once that wait is over.
 */
@Composable
internal fun ProvideQuickDoubleTap(content: @Composable () -> Unit) {
    val default = LocalViewConfiguration.current
    val quickDoubleTap = remember(default) {
        object : ViewConfiguration by default {
            override val doubleTapTimeoutMillis: Long = DOUBLE_TAP_TIMEOUT_MILLIS
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides quickDoubleTap, content = content)
}

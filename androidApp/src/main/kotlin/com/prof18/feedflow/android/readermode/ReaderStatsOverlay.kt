package com.prof18.feedflow.android.readermode

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/**
 * Covers the reader instead of replacing it: a reader that leaves the screen loses its WebView, and with it the place
 * in the article.
 */
@Composable
internal fun ReaderStatsOverlay(
    isVisible: Boolean,
    onClose: () -> Unit,
    content: @Composable (onClose: () -> Unit) -> Unit,
) {
    if (!isVisible) return

    content(onClose)
    BackHandler(onBack = onClose)
}

package com.prof18.feedflow.android.readermode

import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import com.prof18.feedflow.shared.domain.readingstats.ReadingViewport
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.milliseconds

/**
 * Logs the time the article is on screen, one session per visit: leaving the reader or the app ends it.
 *
 * It polls the position instead of listening to scrolls, because the page also gets taller as images load.
 *
 * @param viewport null while the page has no height yet
 */
@Composable
internal fun TrackReadingEffect(
    article: ReaderModeData,
    isLoaded: Boolean,
    viewport: () -> ReadingViewport?,
) {
    val readingLog = koinInject<ReadingLog>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentViewport by rememberUpdatedState(viewport)

    LaunchedEffect(article.id, article.content, isLoaded, lifecycle) {
        if (!isLoaded) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var start = currentViewport()
            while (start == null) {
                delay(POLL_INTERVAL)
                start = currentViewport()
            }

            val session = readingLog.startSession(article, start)
            try {
                while (true) {
                    delay(POLL_INTERVAL)
                    currentViewport()?.let(session::onViewport)
                }
            } finally {
                session.finish()
            }
        }
    }
}

internal fun WebView.readingViewport(): ReadingViewport? {
    @Suppress("DEPRECATION")
    val contentHeightPx = (contentHeight * scale).toDouble()
    if (contentHeightPx <= 0 || height <= 0) return null
    return ReadingViewport(top = scrollY / contentHeightPx, bottom = (scrollY + height) / contentHeightPx)
}

private val POLL_INTERVAL = 500.milliseconds

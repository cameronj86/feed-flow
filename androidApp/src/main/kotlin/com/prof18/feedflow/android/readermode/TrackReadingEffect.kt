package com.prof18.feedflow.android.readermode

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
 * It starts once the text can be read. Waiting for the images would leave out the time spent on the first pages.
 * It polls the position instead of listening to scrolls, because the page also gets taller as images load.
 *
 * @param isPaused while something else covers the article
 * @param viewport null until the text of the article is laid out
 */
@Composable
internal fun TrackReadingEffect(
    article: ReaderModeData,
    isPaused: Boolean,
    viewport: () -> ReadingViewport?,
) {
    val readingLog = koinInject<ReadingLog>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentViewport by rememberUpdatedState(viewport)

    LaunchedEffect(article.id, article.content, isPaused, lifecycle) {
        if (isPaused) return@LaunchedEffect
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

private val POLL_INTERVAL = 500.milliseconds

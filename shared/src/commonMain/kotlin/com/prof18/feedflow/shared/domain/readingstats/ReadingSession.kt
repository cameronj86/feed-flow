package com.prof18.feedflow.shared.domain.readingstats

import com.prof18.feedflow.core.model.ReaderModeData
import kotlin.time.TimeMark

/** One uninterrupted visit to an article. Saved to the [ReadingLog] when it ends. */
class ReadingSession internal constructor(
    private val article: ReaderModeData,
    private val startedAt: Long,
    private val start: TimeMark,
    viewport: ReadingViewport,
    private val save: (FinishedReadingSession) -> Unit,
    private val onFinish: (ReadingSession) -> Unit = {},
) {
    private val tracker = ReadingTracker(now = 0, viewport = viewport)
    private var isFinished = false

    internal val activeMs: Long get() = tracker.activeMsAt(elapsedMs())

    internal fun wordsRead(articleWords: Int): Int = tracker.wordsRead(articleWords, elapsedMs())

    fun onViewport(viewport: ReadingViewport) = tracker.onViewport(elapsedMs(), viewport)

    /** Only the first call counts. */
    fun finish() {
        if (isFinished) return
        isFinished = true
        onFinish(this)
        tracker.stop(elapsedMs())
        if (tracker.activeMs >= MIN_DURATION_MS) save(FinishedReadingSession(article, startedAt, tracker))
    }

    private fun elapsedMs(): Long = start.elapsedNow().inWholeMilliseconds

    private companion object {
        /** Anything shorter is a mis-tap or passing through to the next article. */
        const val MIN_DURATION_MS = 5_000
    }
}

internal class FinishedReadingSession(
    val article: ReaderModeData,
    val startedAt: Long,
    val tracker: ReadingTracker,
)

package com.prof18.feedflow.shared.domain.readingstats

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The part of an article that is on screen, as fractions of the article height.
 *
 * @property articleHeight in any unit, or 0 if it never changes. Articles get taller as their images load.
 */
data class ReadingViewport(val top: Double, val bottom: Double, val articleHeight: Double = 0.0)

/**
 * Works out how much of an article was read during one visit, from what was on screen and for how long.
 *
 * The article is cut into equal slices. Time spent on a screen is shared between the slices visible on it,
 * and a slice is worth no more words than could be read in the time it got. So flinging to the bottom counts
 * for next to nothing, and staying on one screen never counts for more than the words on that screen.
 *
 * Times are from any monotonic clock, in ms.
 */
internal class ReadingTracker(now: Long, viewport: ReadingViewport) {

    private val sliceMs = DoubleArray(SLICES)
    private var viewport = viewport.normalized()
    private var lastTime = now

    /** How far down the article the bottom of the screen was at the start. */
    val startProgress: Double = this.viewport.bottom

    /** How far down the article the bottom of the screen is now. */
    val progress: Double get() = viewport.bottom

    /** The furthest [progress] that stayed on screen, so scrolling back up doesn't undo reaching the end. */
    var maxProgress: Double = 0.0
        private set

    var activeMs: Long = 0
        private set

    /** Calls with an unchanged viewport are ignored, so polling doesn't look like activity. */
    fun onViewport(now: Long, newViewport: ReadingViewport) {
        val normalized = newViewport.normalized()
        if (normalized == viewport) return
        creditTime(now)
        // What was the end of the article before its images were there isn't the end anymore
        val oldHeight = viewport.articleHeight
        if (oldHeight > 0 && normalized.articleHeight > oldHeight) maxProgress *= oldHeight / normalized.articleHeight
        viewport = normalized
    }

    fun stop(now: Long) = creditTime(now)

    /** Includes the time since the last scroll, without crediting it yet. */
    fun activeMsAt(now: Long): Long = activeMs + elapsedMs(now)

    /** @param now includes the time since the last scroll, without crediting it yet */
    fun wordsRead(articleWords: Int, now: Long = lastTime): Int {
        val wordsPerSlice = articleWords / SLICES.toDouble()
        val elapsed = elapsedMs(now)
        return sliceMs.withIndex().sumOf { (slice, ms) ->
            min(wordsPerSlice, (ms + elapsed * shareOfScreen(slice)) * MAX_WORDS_PER_MINUTE / MINUTE_MS)
        }.roundToInt()
    }

    private fun elapsedMs(now: Long): Long = (now - lastTime).coerceIn(0, IDLE_LIMIT_MS)

    private fun creditTime(now: Long) {
        val elapsed = elapsedMs(now)
        lastTime = now
        activeMs += elapsed
        if (elapsed > 0) maxProgress = max(maxProgress, viewport.bottom)

        for (slice in 0 until SLICES) sliceMs[slice] += elapsed * shareOfScreen(slice)
    }

    private fun shareOfScreen(slice: Int): Double {
        val visible = viewport.bottom - viewport.top
        if (visible <= 0) return 0.0
        val overlap = min(viewport.bottom, (slice + 1.0) / SLICES) - max(viewport.top, slice / SLICES.toDouble())
        return max(0.0, overlap) / visible
    }

    private fun ReadingViewport.normalized(): ReadingViewport {
        val validTop = top.coerceIn(0.0, 1.0)
        return copy(top = validTop, bottom = max(validTop, bottom.coerceIn(0.0, 1.0)))
    }

    companion object {
        /** Generous on purpose: people skip lines, and the point is only to reject flinging. */
        const val MAX_WORDS_PER_MINUTE = 600

        /** The longest time without scrolling that still counts as reading. */
        const val IDLE_LIMIT_MS = 3 * 60 * 1000L

        private const val SLICES = 200
        private const val MINUTE_MS = 60_000.0
    }
}

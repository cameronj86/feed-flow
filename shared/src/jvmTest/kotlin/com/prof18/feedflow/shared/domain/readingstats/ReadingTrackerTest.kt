package com.prof18.feedflow.shared.domain.readingstats

import kotlin.test.Test
import kotlin.test.assertEquals

class ReadingTrackerTest {

    @Test
    fun `flinging to the bottom counts for next to nothing`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.0, 0.1))
        tracker.onViewport(now = 500, newViewport = ReadingViewport(0.9, 1.0))
        tracker.stop(now = 1_000)

        assertEquals(1.0, tracker.maxProgress)
        assertEquals(10, tracker.wordsRead(articleWords = 5_000))
    }

    @Test
    fun `staying on one screen never counts for more than its words`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.0, 0.1))
        tracker.stop(now = 120_000)

        assertEquals(100, tracker.wordsRead(articleWords = 1_000))
    }

    @Test
    fun `reading every screen counts the whole article`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.0, 0.25))
        (1..3).forEach { screen ->
            tracker.onViewport(now = screen * 60_000L, ReadingViewport(screen * 0.25, (screen + 1) * 0.25))
        }
        tracker.stop(now = 240_000)

        assertEquals(1_000, tracker.wordsRead(articleWords = 1_000))
        assertEquals(240_000, tracker.activeMs)
        assertEquals(0.25, tracker.startProgress)
    }

    @Test
    fun `time without scrolling stops counting at the idle limit, also while polled`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.0, 0.5))
        (1..1_200).forEach { tracker.onViewport(now = it * 500L, ReadingViewport(0.0, 0.5)) }
        tracker.stop(now = 600_000)

        assertEquals(ReadingTracker.IDLE_LIMIT_MS, tracker.activeMs)
    }

    @Test
    fun `scrolling back up keeps the furthest progress`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.5, 1.0))
        tracker.onViewport(now = 1_000, ReadingViewport(0.0, 0.5))
        tracker.stop(now = 2_000)

        assertEquals(1.0, tracker.maxProgress)
        assertEquals(0.5, tracker.progress)
    }

    @Test
    fun `the end of an article moves away as its images load`() {
        val tracker = ReadingTracker(now = 0, viewport = ReadingViewport(0.0, 1.0, articleHeight = 1_000.0))
        tracker.onViewport(now = 1_000, ReadingViewport(0.0, 0.25, articleHeight = 4_000.0))
        tracker.stop(now = 2_000)
        assertEquals(0.25, tracker.maxProgress)
    }

    @Test
    fun `counts words in html`() {
        assertEquals(5, countWords("<p>Don't split&nbsp;well-known words</p><p>twice</p>"))
        assertEquals(2, countWords("<style>p { color: red }</style><!-- a b c -->one<br>two"))
        assertEquals(2, countWords("this\u2014that &amp; \u2026"))
        assertEquals(3, countWords("1 < 2 but"))
        assertEquals(0, countWords(""))
    }
}

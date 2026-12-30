package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs

internal enum class ReaderTapZone { BUTTONS, PAGE_UP, PAGE_DOWN, TEXT_SETTINGS, FOOTER }

private const val TOP_ZONE_END = 0.3f
private const val BOTTOM_ZONE_START = 0.7f
private const val FOOTER_ZONE_START = 0.95f

/** The same zones as in Joey: top, left and right in the middle, bottom, and the strip of the footer. */
internal fun readerTapZone(position: Offset, size: IntSize): ReaderTapZone = when {
    position.y < size.height * TOP_ZONE_END -> ReaderTapZone.BUTTONS
    position.y > size.height * FOOTER_ZONE_START -> ReaderTapZone.FOOTER
    position.y > size.height * BOTTOM_ZONE_START -> ReaderTapZone.TEXT_SETTINGS
    position.x < size.width / 2f -> ReaderTapZone.PAGE_UP
    else -> ReaderTapZone.PAGE_DOWN
}

internal interface ReaderGestureListener {
    fun onTouchDown()

    fun onTap(position: Offset, size: IntSize)

    /** The finger moved too far for a tap. */
    fun onDrag()

    /** Whether to swipe instead of letting the article have the touch. */
    fun onSwipeStart(downX: Float, left: Boolean, size: IntSize): Boolean

    fun onSwipe(distance: Float)

    fun onSwipeEnd(cancelled: Boolean)
}

/**
 * Reports taps and sideways swipes on the article. Everything else goes to the article as usual.
 *
 * It listens on the initial pass, before the WebView gets the event. Taps are left unconsumed, so links keep
 * working. Consuming a swipe makes Compose cancel the touch for the WebView.
 */
internal fun Modifier.readerGestures(listener: ReaderGestureListener): Modifier = pointerInput(listener) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        listener.onTouchDown()

        var dragging = false
        while (true) {
            val change = awaitOnlyFinger(down) ?: return@awaitEachGesture
            if (!change.pressed) {
                val isQuick = change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                // A cancelled touch comes as a consumed one
                if (!dragging && isQuick && !change.isConsumed) listener.onTap(down.position, size)
                return@awaitEachGesture
            }

            val moved = change.position - down.position
            val dx = abs(moved.x)
            val dy = abs(moved.y)
            if (!dragging && moved.getDistance() > viewConfiguration.touchSlop) {
                dragging = true
                listener.onDrag()
            }
            if (dy > viewConfiguration.touchSlop && dy > dx / 2) return@awaitEachGesture
            if (dx > viewConfiguration.touchSlop && dx > 2 * dy) {
                if (listener.onSwipeStart(down.position.x, left = moved.x < 0, size)) {
                    change.consume()
                    trackSwipe(down, startX = change.position.x, listener)
                }
                return@awaitEachGesture
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.trackSwipe(
    down: PointerInputChange,
    startX: Float,
    listener: ReaderGestureListener,
) {
    var cancelled = true
    try {
        while (true) {
            // A second finger cancels too
            val change = awaitOnlyFinger(down) ?: return
            if (!change.pressed) {
                cancelled = change.isConsumed
                change.consume()
                return
            }
            change.consume()
            listener.onSwipe(change.position.x - startX)
        }
    } finally {
        listener.onSwipeEnd(cancelled)
    }
}

private suspend fun AwaitPointerEventScope.awaitOnlyFinger(down: PointerInputChange): PointerInputChange? =
    awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()?.takeIf { it.id == down.id }

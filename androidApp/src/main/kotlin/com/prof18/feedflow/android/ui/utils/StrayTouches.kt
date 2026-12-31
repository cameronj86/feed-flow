package com.prof18.feedflow.android.ui.utils

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput

/** A finger that comes down this soon after a scroll only grazed the screen. */
private const val AFTER_SCROLL_MILLIS = 200L

/**
 * Keeps a finger that grazes the screen during a scroll, or right after it, from tapping something.
 *
 * Every other finger is ignored while the first one is down. A finger that comes down right after a
 * scroll can still scroll, so quick flicks work, but not tap.
 *
 * @param ignoreOtherFingers false around a WebView, which would lose its own scroll when another
 * finger's touch is consumed. It doesn't tap with a second finger anyway.
 */
internal fun Modifier.ignoreStrayTouches(ignoreOtherFingers: Boolean = true): Modifier =
    pointerInput(ignoreOtherFingers) {
        var lastScrollEnd: Long? = null
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val followsScroll = lastScrollEnd?.let { first.uptimeMillis - it < AFTER_SCROLL_MILLIS } ?: false
            val downPositions = mutableMapOf<PointerId, Offset>(first.id to first.position)
            val movedFingers = mutableSetOf<PointerId>()

            do {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                val isFirstDown = changes.any { it.id == first.id }
                changes.forEach { change ->
                    val start = downPositions.getOrPut(change.id) { change.position }
                    if ((change.position - start).getDistance() > viewConfiguration.touchSlop) {
                        movedFingers += change.id
                    }
                    val isOtherFinger = ignoreOtherFingers && isFirstDown && change.id != first.id
                    val isStray = followsScroll || (ignoreOtherFingers && downPositions.size > 1)
                    // The end of a drag stays unconsumed, because consuming it would stop the fling
                    val isTap = change.changedToUpIgnoreConsumed() && change.id !in movedFingers
                    if (isOtherFinger || (isStray && isTap)) {
                        change.consume()
                    }
                }
            } while (changes.any { it.pressed })

            lastScrollEnd = currentEvent.changes.maxOf { it.uptimeMillis }.takeIf { movedFingers.isNotEmpty() }
        }
    }

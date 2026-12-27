package com.prof18.feedflow.desktop.controls

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import java.awt.event.MouseWheelEvent
import kotlin.math.abs

/**
 * Makes a touchscreen drag move [state] exactly as far as the finger.
 *
 * On Linux, JetBrains Runtime reports a finger drag as wheel events with scroll types of its own, whose rotation is
 * a distance in pixels. Compose reads that distance as a number of wheel notches and multiplies it, so a short drag
 * would fly past many articles.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.touchScroll(state: ScrollableState, onSwipe: (SwipeDirection) -> Unit = {}): Modifier {
    val latestOnSwipe by rememberUpdatedState(onSwipe)
    return pointerInput(state) {
        val drag = TouchDrag()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val wheel = (event.awtEventOrNull as? MouseWheelEvent)
                    ?.takeIf { it.scrollType in TOUCH_BEGIN..TOUCH_END }
                    ?: continue
                event.changes.forEach { it.consume() }
                when (wheel.scrollType) {
                    TOUCH_BEGIN -> drag.begin()
                    TOUCH_UPDATE -> {
                        val distance = wheel.preciseWheelRotation.toFloat()
                        if (drag.move(distance, horizontal = wheel.isShiftDown)) {
                            state.dispatchRawDelta(distance * density)
                        }
                    }
                    TOUCH_END -> drag.end()?.let(latestOnSwipe)
                }
            }
        }
    }
}

/** Follows one finger, in density-independent pixels. Positive distances are up and left. */
internal class TouchDrag {
    private var x = 0f
    private var y = 0f

    fun begin() {
        x = 0f
        y = 0f
    }

    /** Returns whether the movement scrolls: vertical ones do, unless the drag is a sideways swipe. */
    fun move(distance: Float, horizontal: Boolean): Boolean {
        if (horizontal) x += distance else y += distance
        return !horizontal && !(abs(x) > SWIPE_LOCK && isSideways())
    }

    fun end(): SwipeDirection? {
        val swipe = when {
            abs(x) < SWIPE_DISTANCE || !isSideways() -> null
            x > 0 -> SwipeDirection.Left
            else -> SwipeDirection.Right
        }
        begin()
        return swipe
    }

    private fun isSideways() = abs(x) > abs(y) * 2
}

// sun.awt.event.TouchEvent, which only JetBrains Runtime has.
internal const val TOUCH_BEGIN = 2
internal const val TOUCH_UPDATE = 3
internal const val TOUCH_END = 4

private const val SWIPE_LOCK = 12f
private const val SWIPE_DISTANCE = 80f

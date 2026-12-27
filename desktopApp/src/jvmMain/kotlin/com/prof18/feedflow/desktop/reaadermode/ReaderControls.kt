package com.prof18.feedflow.desktop.reaadermode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.IntSize
import com.prof18.feedflow.desktop.controls.ControlAction
import com.prof18.feedflow.desktop.controls.Controls
import com.prof18.feedflow.desktop.controls.SwipeDirection
import com.prof18.feedflow.desktop.controls.actionAt
import com.prof18.feedflow.desktop.controls.actionFor

/** Runs what the reader's letter keys, taps and swipes are bound to. */
internal class ReaderControls(
    private val controls: Controls,
    private val canScroll: Boolean,
    private val scroller: (Key, KeyModifiers) -> Boolean,
    private val onBack: () -> Unit,
    private val runCommand: (ControlAction) -> Boolean,
) {
    fun onKey(event: KeyEvent): Boolean {
        val action = controls.readerKeys.actionFor(event) ?: return false
        run(action)
        return true
    }

    /** Taps do nothing in the no-content fallback, which has buttons of its own. */
    fun onTap(position: Offset, size: IntSize) {
        if (canScroll) controls.readerTaps.actionAt(position, size)?.let(::run)
    }

    fun onSwipe(direction: SwipeDirection) {
        controls.readerSwipes[direction]?.let(::run)
    }

    private fun run(action: ControlAction) {
        when (action) {
            ControlAction.PageDown -> scroller(Key.PageDown, KeyModifiers())
            ControlAction.PageUp -> scroller(Key.PageUp, KeyModifiers())
            ControlAction.Back -> onBack()
            else -> runCommand(action)
        }
    }
}

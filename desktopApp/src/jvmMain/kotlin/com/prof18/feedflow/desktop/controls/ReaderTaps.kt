package com.prof18.feedflow.desktop.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.prof18.feedflow.desktop.ui.components.onPointerPress

/**
 * Runs [onTap] for a quick tap or click that nothing inside handled. Selectable text consumes plain clicks too, so
 * consumption can't tell a link from text: controls inside the article claim their taps through [ReaderTapClaims].
 */
@Composable
internal fun Modifier.readerTaps(claims: ReaderTapClaims, onTap: (Offset, IntSize) -> Unit): Modifier {
    val latestOnTap by rememberUpdatedState(onTap)
    return pointerInput(claims) {
        awaitPointerEventScope {
            while (true) {
                val tap = awaitTap(claims)
                if (tap != null) latestOnTap(tap, size)
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitTap(claims: ReaderTapClaims): Offset? {
    // Cleared before the controls inside see the press, read after they handled the release.
    val press = awaitPointerEvent(PointerEventPass.Initial)
    if (press.type != PointerEventType.Press) return null
    claims.clear()
    if (!press.buttons.isPrimaryPressed || press.buttons.isSecondaryPressed) return null
    val down = press.changes.first()
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        val change = event.changes.first()
        val moved = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
        val held = change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
        when {
            moved || event.type == PointerEventType.Scroll -> return null
            event.type == PointerEventType.Release ->
                return down.position.takeUnless { held || claims.isClaimed }
        }
    }
}

/** Lets links and buttons inside the article keep their taps from also turning the page. */
internal class ReaderTapClaims {
    var isClaimed = false
        private set

    fun claim() {
        isClaimed = true
    }

    fun clear() {
        isClaimed = false
    }
}

@Suppress("CompositionLocalAllowlist")
internal val LocalReaderTapClaims = staticCompositionLocalOf { ReaderTapClaims() }

@Composable
internal fun Modifier.claimsReaderTaps(): Modifier {
    val claims = LocalReaderTapClaims.current
    return onPointerPress(claims::claim)
}

/** The zone at [position], or null in the middle. Corners come first, unless they are set to none. */
internal fun Map<TapZone, ControlAction>.actionAt(position: Offset, size: IntSize): ControlAction? {
    val left = position.x < size.width * SIDE_FRACTION
    val right = position.x > size.width * (1 - SIDE_FRACTION)
    val cornerX = position.x < size.width * CORNER_FRACTION || position.x > size.width * (1 - CORNER_FRACTION)
    val corner = when {
        !cornerX -> null
        position.y < size.height * CORNER_FRACTION -> if (left) TapZone.TopLeft else TapZone.TopRight
        position.y > size.height * (1 - CORNER_FRACTION) -> if (left) TapZone.BottomLeft else TapZone.BottomRight
        else -> null
    }
    val side = when {
        left -> TapZone.Left
        right -> TapZone.Right
        else -> null
    }
    return this[corner]?.takeIf { it != ControlAction.None } ?: this[side]
}

private const val SIDE_FRACTION = 1f / 3
private const val CORNER_FRACTION = 0.15f

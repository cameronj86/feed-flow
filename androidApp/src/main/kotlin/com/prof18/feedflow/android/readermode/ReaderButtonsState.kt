package com.prof18.feedflow.android.readermode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.prof18.feedflow.core.model.ReaderModeState

/** With tap zones, the reader's buttons stay away until they are asked for, in every article. */
@Composable
internal fun rememberReaderButtonsState(hasTapZones: Boolean, readerModeState: ReaderModeState): ReaderButtonsState {
    val articleId = readerModeState.getId.takeIf { hasTapZones }
    val isExpanded = rememberSaveable(hasTapZones, articleId) { mutableStateOf(!hasTapZones) }
    val canHide = hasTapZones && readerModeState is ReaderModeState.Success
    return remember(isExpanded, hasTapZones, canHide) { ReaderButtonsState(isExpanded, hasTapZones, canHide) }
}

internal class ReaderButtonsState(
    isExpanded: MutableState<Boolean>,
    private val hasTapZones: Boolean,
    private val canHide: Boolean,
) {
    /** Without tap zones, the collapsed toolbar still has the buttons for the previous and the next article. */
    var isExpanded by isExpanded
        private set

    val isVisible: Boolean get() = isExpanded || !canHide

    fun onTap(
        zone: ReaderTapZone,
        turnPage: (up: Boolean) -> Unit,
        showTextSettings: () -> Unit,
        showNextFooter: () -> Unit,
    ) {
        when {
            isExpanded -> isExpanded = false
            zone == ReaderTapZone.BUTTONS -> isExpanded = true
            zone == ReaderTapZone.TEXT_SETTINGS -> showTextSettings()
            zone == ReaderTapZone.FOOTER -> showNextFooter()
            else -> turnPage(zone == ReaderTapZone.PAGE_UP)
        }
    }

    fun onScrollDown() {
        isExpanded = false
    }

    /** With tap zones, any scrolling puts the buttons away. */
    fun onScrollUp() {
        isExpanded = !hasTapZones
    }
}

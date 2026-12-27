package com.prof18.feedflow.desktop.home.drawer

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.prof18.feedflow.core.utils.getDesktopOS
import com.prof18.feedflow.core.utils.isMacOs
import com.prof18.feedflow.desktop.controls.ControlAction
import com.prof18.feedflow.desktop.home.DesktopFeedTreeProjection
import com.prof18.feedflow.desktop.home.DesktopFeedTreeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Coordinates focus across lazy tree rows without changing the article filter. */
internal class DesktopFeedTreeKeyboard(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
) {
    private var focusedKey: String? = null
    var pendingFocusKey by mutableStateOf<String?>(null)
        private set

    fun focused(key: String) {
        focusedKey = key
        if (pendingFocusKey == key) pendingFocusKey = null
    }

    fun handle(
        event: KeyEvent,
        rows: List<DesktopFeedTreeKeyboardRow>,
        treeState: DesktopFeedTreeState,
        onRangeFocus: (String, Boolean) -> Unit,
    ): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val index = rows.indexOfFirst { it.key == focusedKey }
        if (index < 0) return false
        return when (event.key) {
            Key.DirectionDown, Key.DirectionUp -> {
                val next = move(rows, index, if (event.key == Key.DirectionDown) 1 else -1)
                if (event.isShiftPressed && next.key.startsWith("feed:")) {
                    val toggle = if (getDesktopOS().isMacOs()) event.isMetaPressed else event.isCtrlPressed
                    onRangeFocus(next.key.removePrefix("feed:"), toggle)
                }
                true
            }
            Key.DirectionLeft -> collapse(rows, index, treeState)
            Key.DirectionRight -> expand(rows, index, treeState)
            else -> false
        }
    }

    /** Runs a configured key. False when nothing here has focus or the action isn't about the tree. */
    fun handle(
        action: ControlAction,
        rows: List<DesktopFeedTreeKeyboardRow>,
        treeState: DesktopFeedTreeState,
        onOpen: (String) -> Unit,
    ): Boolean {
        val index = rows.indexOfFirst { it.key == focusedKey }
        if (index < 0) return false
        when (action) {
            ControlAction.Down -> move(rows, index, 1)
            ControlAction.Up -> move(rows, index, -1)
            ControlAction.Open -> if (!expand(rows, index, treeState)) onOpen(rows[index].key)
            ControlAction.Back -> collapse(rows, index, treeState)
            else -> return false
        }
        return true
    }

    private fun move(rows: List<DesktopFeedTreeKeyboardRow>, index: Int, delta: Int): DesktopFeedTreeKeyboardRow =
        rows[(index + delta).coerceIn(rows.indices)].also(::focus)

    private fun collapse(
        rows: List<DesktopFeedTreeKeyboardRow>,
        index: Int,
        treeState: DesktopFeedTreeState,
    ): Boolean {
        val section = rows[index].sectionKey ?: rows[index].parentKey ?: return false
        rows.firstOrNull { it.key == section }?.let(::focus)
        treeState.setExpanded(section, false)
        return true
    }

    private fun expand(
        rows: List<DesktopFeedTreeKeyboardRow>,
        index: Int,
        treeState: DesktopFeedTreeState,
    ): Boolean {
        val section = rows[index].sectionKey ?: return false
        if (treeState.isExpanded(section)) {
            rows.getOrNull(index + 1)?.takeIf { it.parentKey == section }?.let(::focus)
        } else {
            treeState.setExpanded(section, true)
        }
        return true
    }

    private fun focus(row: DesktopFeedTreeKeyboardRow) {
        scope.launch {
            listState.scrollToItem(row.lazyIndex)
            pendingFocusKey = row.key
        }
    }
}

@Composable
internal fun desktopTreeRowFocusModifier(key: String, keyboard: DesktopFeedTreeKeyboard): Modifier {
    val requester = remember(key) { FocusRequester() }
    LaunchedEffect(keyboard.pendingFocusKey) {
        if (keyboard.pendingFocusKey == key) requester.requestFocus()
    }
    return Modifier.focusRequester(requester).onFocusChanged { if (it.isFocused) keyboard.focused(key) }
}

internal fun desktopTreeKeyboardRows(
    tree: DesktopFeedTreeProjection,
    state: DesktopFeedTreeState,
    retainedCollapsedSections: Set<String> = emptySet(),
): List<DesktopFeedTreeKeyboardRow> = buildList {
    var lazyIndex = 0
    listOf("timeline", "read", "bookmarks").forEach { add(DesktopFeedTreeKeyboardRow(it, lazyIndex++)) }
    if (tree.pinned.isNotEmpty()) {
        lazyIndex += 2 // Divider and pinned heading are not focusable rows.
        tree.pinned.forEach { add(DesktopFeedTreeKeyboardRow("feed:${it.feedSource.id}", lazyIndex++)) }
    }
    lazyIndex++ // Feeds heading and its actions are not focusable tree rows.
    tree.sections.forEach { section ->
        add(DesktopFeedTreeKeyboardRow(section.id, lazyIndex++, sectionKey = section.id))
        if (state.isExpanded(section.id)) {
            section.visibleFeeds.forEach {
                add(DesktopFeedTreeKeyboardRow("feed:${it.feedSource.id}", lazyIndex++, parentKey = section.id))
            }
        } else if (section.id in retainedCollapsedSections) {
            lazyIndex += section.visibleFeeds.size
        }
    }
}

internal data class DesktopFeedTreeKeyboardRow(
    val key: String,
    val lazyIndex: Int,
    val sectionKey: String? = null,
    val parentKey: String? = null,
)

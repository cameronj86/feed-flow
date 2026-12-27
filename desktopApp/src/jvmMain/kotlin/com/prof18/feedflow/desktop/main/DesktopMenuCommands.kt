package com.prof18.feedflow.desktop.main

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.prof18.feedflow.desktop.controls.ControlAction

/**
 * Commands the native menu bar triggers on the main window content. Screens register what they can do
 * while they are shown and clear it when they leave, so menu items are enabled only when meaningful.
 */
@Stable
internal class DesktopMenuCommands {
    var article by mutableStateOf<ArticleMenuCommands?>(null)
    var search by mutableStateOf<(() -> Unit)?>(null)
    var toggleSidebar by mutableStateOf<(() -> Unit)?>(null)
    var isSidebarVisible by mutableStateOf(false)
    var focusSidebar by mutableStateOf<(() -> Unit)?>(null)
    var refreshAll by mutableStateOf<(() -> Unit)?>(null)
    var refreshFeed by mutableStateOf<(() -> Unit)?>(null)

    /** Runs an action that means the same in every pane; false for the ones each pane handles itself. */
    fun run(action: ControlAction): Boolean {
        when (action) {
            ControlAction.NextArticle -> article?.takeIf { it.canNavigateNext }?.onNext?.invoke()
            ControlAction.PreviousArticle -> article?.takeIf { it.canNavigatePrevious }?.onPrevious?.invoke()
            ControlAction.RefreshAll -> refreshAll?.invoke()
            ControlAction.RefreshFeed -> refreshFeed?.invoke()
            ControlAction.ToggleBookmark -> article?.onToggleBookmark?.invoke()
            ControlAction.ToggleRead -> article?.onToggleRead?.invoke()
            ControlAction.DeleteArticle -> article?.onDelete?.invoke()
            ControlAction.OpenInBrowser -> article?.onOpenInBrowser?.invoke()
            ControlAction.OpenInAlternativeBrowser -> article?.onOpenInAlternativeBrowser?.invoke()
            else -> return false
        }
        return true
    }
}

/** Actions on the article currently open in the reader. */
@Immutable
internal data class ArticleMenuCommands(
    val articleId: String,
    val isBookmarked: Boolean,
    val isRead: Boolean?,
    val isReaderFullscreen: Boolean,
    val canNavigatePrevious: Boolean,
    val canNavigateNext: Boolean,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onToggleBookmark: (() -> Unit)?,
    val onToggleRead: (() -> Unit)?,
    val onOpenInBrowser: (() -> Unit)?,
    val onCopyLink: (() -> Unit)?,
    val onToggleReaderFullscreen: (() -> Unit)?,
    val onOpenInAlternativeBrowser: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
)

// Secondary content and the menu bar share the main-window command holder.
@Suppress("CompositionLocalAllowlist")
internal val LocalDesktopMenuCommands = staticCompositionLocalOf { DesktopMenuCommands() }

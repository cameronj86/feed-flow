package com.prof18.feedflow.android.readermode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.android.R
import com.prof18.feedflow.android.components.rememberConfirmedBookmarkAction
import com.prof18.feedflow.android.ui.icons.BookmarkIcon
import com.prof18.feedflow.android.ui.icons.BookmarkOffIcon
import com.prof18.feedflow.android.ui.readermode.ReaderTextSettingsSheetContent
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.exposeTestTagsAsResourceIds
import com.prof18.feedflow.core.model.ArticleReportUiState
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderFontFamily
import com.prof18.feedflow.core.model.ReaderModeState
import com.prof18.feedflow.core.model.ShownContentSource
import com.prof18.feedflow.i18n.FeedFlowStrings
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private data class ToolbarAction(
    val icon: ImageVector,
    val label: String,
    val testTag: String? = null,
    val isSelected: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

private fun contentSourceToolbarAction(
    shownContentSource: ShownContentSource,
    strings: FeedFlowStrings,
    onClick: () -> Unit,
): ToolbarAction = ToolbarAction(
    icon = Icons.Default.RssFeed,
    label = strings.readerContentSourceFeed,
    testTag = ReaderModeE2eIds.CONTENT_SOURCE_BUTTON,
    isSelected = shownContentSource == ShownContentSource.FEED,
    onClick = onClick,
)

private fun speechToolbarAction(
    isPreparingSpeech: Boolean,
    isSpeechPlaying: Boolean,
    strings: FeedFlowStrings,
    onClick: () -> Unit,
): ToolbarAction {
    val (icon, label) = when {
        isPreparingSpeech -> Icons.Default.Stop to strings.readerModeTtsStop
        isSpeechPlaying -> Icons.Default.Pause to strings.audioPause
        else -> Icons.Default.Headphones to strings.readerModeTtsListen
    }
    return ToolbarAction(icon = icon, label = label, testTag = ReaderModeE2eIds.TTS_BUTTON, onClick = onClick)
}

@Composable
fun ReaderModeFloatingToolbar(
    readerModeState: ReaderModeState,
    fontSize: Int,
    expanded: Boolean,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigateToPrevious: () -> Unit,
    onNavigateToNext: () -> Unit,
    onBookmarkClick: (FeedItemId, Boolean) -> Unit,
    openInBrowser: (String) -> Unit,
    onShareClick: (String, String?) -> Unit,
    onArchiveClick: (String) -> Unit,
    onCommentsClick: (String) -> Unit,
    onToggleContentSource: () -> Unit,
    onListenClick: () -> Unit,
    isPreparingSpeech: Boolean,
    isSpeechPlaying: Boolean,
    showTextSettings: Boolean,
    onShowTextSettingsChange: (Boolean) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    lineHeight: Int,
    onLineHeightChange: (Int) -> Unit,
    titleFontSize: Int,
    onTitleFontSizeChange: (Int) -> Unit,
    headlineFont: ReaderFontFamily,
    bodyFont: ReaderFontFamily,
    onFontFamiliesChange: (headline: ReaderFontFamily, body: ReaderFontFamily) -> Unit,
    articleReportState: ArticleReportUiState,
    onReportArticle: () -> Unit,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    audioContent: (@Composable () -> Unit)? = null,
    onSaveToWallabagClick: ((String) -> Unit)? = null,
    showTextSettingsInMenu: Boolean = true,
) {
    val strings = LocalFeedFlowStrings.current
    val isDarkTheme = isSystemInDarkTheme()
    val toolbarContainerColor = if (isDarkTheme) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val toolbarBorder = if (isDarkTheme) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else {
        null
    }

    // URL-less items (shown from feed content) have a blank url; hide URL-dependent actions.
    val url = readerModeState.getUrl?.takeIf { it.isNotBlank() }
    val id = readerModeState.getId
    val latestOpenInBrowser by rememberUpdatedState(openInBrowser)
    val latestOnShareClick by rememberUpdatedState(onShareClick)
    val latestOnSaveToWallabagClick by rememberUpdatedState(onSaveToWallabagClick)
    val canSaveToWallabag = onSaveToWallabagClick != null
    val joeyIcon = ImageVector.vectorResource(R.drawable.ic_joey)
    val latestOnArchiveClick by rememberUpdatedState(onArchiveClick)
    val latestOnCommentsClick by rememberUpdatedState(onCommentsClick)
    val latestOnToggleContentSource by rememberUpdatedState(onToggleContentSource)
    val latestOnListenClick by rememberUpdatedState(onListenClick)
    val latestOnShowTextSettingsChange by rememberUpdatedState(onShowTextSettingsChange)
    val latestOnReportArticle by rememberUpdatedState(onReportArticle)
    var isBookmarked by remember(readerModeState) {
        mutableStateOf(readerModeState.getIsBookmarked)
    }
    val confirmedBookmarkAction = rememberConfirmedBookmarkAction(
        scopeKey = id,
        onBookmarkClick = { feedItemId, newIsBookmarked ->
            isBookmarked = newIsBookmarked
            onBookmarkClick(feedItemId, newIsBookmarked)
        },
    )

    val isContentVisible = expanded && readerModeState !is ReaderModeState.Loading

    // Built regardless of isContentVisible, so that AnimatedVisibility can animate the exit
    val leadingActions = remember(readerModeState, strings, url) {
        buildList {
            if (readerModeState !is ReaderModeState.Loading && url != null) {
                add(
                    ToolbarAction(
                        icon = Icons.Default.Language,
                        label = strings.readerModeBrowserButtonContentDescription,
                        testTag = ReaderModeE2eIds.BROWSER_BUTTON,
                        onClick = { latestOpenInBrowser(url) },
                    ),
                )
            }
        }
            .toImmutableList()
    }
    val bookmarkAction = remember(id, isBookmarked, strings, confirmedBookmarkAction) {
        id?.let {
            ToolbarAction(
                icon = if (isBookmarked) BookmarkOffIcon else BookmarkIcon,
                label = if (isBookmarked) strings.menuRemoveFromBookmark else strings.menuAddToBookmark,
                testTag = ReaderModeE2eIds.BOOKMARK_BUTTON,
                onClick = { confirmedBookmarkAction(FeedItemId(id), !isBookmarked) },
            )
        }
    }
    val trailingActions = remember(readerModeState, strings, url, canSaveToWallabag, joeyIcon) {
        buildList {
            if (readerModeState !is ReaderModeState.Loading && url != null && canSaveToWallabag) {
                add(
                    ToolbarAction(
                        icon = joeyIcon,
                        label = strings.readerModeSaveToJoey,
                        testTag = ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON,
                        onClick = { latestOnSaveToWallabagClick?.invoke(url) },
                    ),
                )
            }
        }
            .toImmutableList()
    }

    val shownContentSource = (readerModeState as? ReaderModeState.Success)?.readerModeData?.shownContentSource
    val canToggleContentSource =
        (readerModeState as? ReaderModeState.Success)?.readerModeData?.canToggleContentSource == true
    val menuActions = remember(
        readerModeState,
        strings,
        url,
        shownContentSource,
        isPreparingSpeech,
        isSpeechPlaying,
        articleReportState,
        showTextSettingsInMenu,
    ) {
        buildList {
            if (readerModeState !is ReaderModeState.Loading && url != null) {
                add(
                    ToolbarAction(
                        icon = Icons.Default.Share,
                        label = strings.menuShare,
                        onClick = {
                            val title = (readerModeState as? ReaderModeState.Success)?.readerModeData?.title
                            latestOnShareClick(url, title)
                        },
                    ),
                )
            }
            if (readerModeState is ReaderModeState.Success) {
                readerModeState.readerModeData.commentsUrl?.let { commentsUrl ->
                    add(
                        ToolbarAction(
                            icon = Icons.AutoMirrored.Filled.Comment,
                            label = strings.readerModeCommentsButtonContentDescription,
                            onClick = { latestOnCommentsClick(commentsUrl) },
                        ),
                    )
                }
            }
            if (url != null) {
                add(
                    ToolbarAction(
                        icon = Icons.Default.LockOpen,
                        label = strings.readerModeArchiveButton,
                        onClick = { latestOnArchiveClick(url) },
                    ),
                )
            }
            if (readerModeState is ReaderModeState.Success) {
                add(speechToolbarAction(isPreparingSpeech, isSpeechPlaying, strings) { latestOnListenClick() })
            }
            if (readerModeState is ReaderModeState.Success && showTextSettingsInMenu) {
                add(
                    ToolbarAction(
                        icon = Icons.Outlined.TextFields,
                        label = strings.readerModeTextSettings,
                        testTag = ReaderModeE2eIds.FONT_SIZE_BUTTON,
                        onClick = { latestOnShowTextSettingsChange(true) },
                    ),
                )
            }
            if (shownContentSource != null && canToggleContentSource) {
                add(
                    contentSourceToolbarAction(
                        shownContentSource = shownContentSource,
                        strings = strings,
                        onClick = { latestOnToggleContentSource() },
                    ),
                )
            }
            addReportAction(articleReportState, strings) { latestOnReportArticle() }
        }
            .toImmutableList()
    }

    AnimatedVisibility(
        visible = isVisible,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Surface(
            shape = readerToolbarShape(hasAudio = audioContent != null),
            color = toolbarContainerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            border = toolbarBorder,
        ) {
            Column {
                audioContent?.invoke()
                RibbonLayout(
                    previousAction = ToolbarAction(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        label = strings.previousArticle,
                        testTag = ReaderModeE2eIds.PREVIOUS_BUTTON,
                        enabled = canNavigatePrevious,
                        onClick = onNavigateToPrevious,
                    ),
                    leadingActions = leadingActions,
                    bookmarkAction = bookmarkAction,
                    menuActions = menuActions,
                    trailingActions = trailingActions,
                    nextAction = ToolbarAction(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        label = strings.nextArticle,
                        testTag = ReaderModeE2eIds.NEXT_BUTTON,
                        enabled = canNavigateNext,
                        onClick = onNavigateToNext,
                    ),
                    isContentVisible = isContentVisible,
                    fillAvailableWidth = audioContent != null,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (showTextSettings) {
        ModalBottomSheet(
            onDismissRequest = { onShowTextSettingsChange(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            // The content pads itself, so the sheet surface runs behind the navigation bar.
            contentWindowInsets = { WindowInsets(0) },
        ) {
            ReaderTextSettingsSheetContent(
                // The sheet is its own window, so the activity's test-tag exposure doesn't reach it.
                modifier = Modifier
                    .exposeTestTagsAsResourceIds()
                    .testTag(ReaderModeE2eIds.TEXT_SETTINGS_SHEET),
                fontSize = fontSize,
                onFontSizeChange = onFontSizeChange,
                lineHeight = lineHeight,
                onLineHeightChange = onLineHeightChange,
                titleFontSize = titleFontSize,
                onTitleFontSizeChange = onTitleFontSizeChange,
                headlineFont = headlineFont,
                bodyFont = bodyFont,
                onFontFamiliesChange = onFontFamiliesChange,
                resetButtonModifier = Modifier.testTag(ReaderModeE2eIds.TEXT_SETTINGS_RESET_BUTTON),
            )
        }
    }
}

/**
 * Previous and next stay at the ends, with the bookmark and the menu in the middle. Where that doesn't fit, the
 * buttons next to them move to the top of the menu, the trailing ones first.
 */
@Composable
private fun RibbonLayout(
    previousAction: ToolbarAction,
    leadingActions: ImmutableList<ToolbarAction>,
    bookmarkAction: ToolbarAction?,
    menuActions: ImmutableList<ToolbarAction>,
    trailingActions: ImmutableList<ToolbarAction>,
    nextAction: ToolbarAction,
    isContentVisible: Boolean,
    fillAvailableWidth: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val freeSlots = (maxWidth / LocalMinimumInteractiveComponentSize.current).toInt() - FIXED_BUTTONS
        val visibleLeading = leadingActions.take(freeSlots.coerceAtLeast(0))
        val visibleTrailing = trailingActions.take((freeSlots - visibleLeading.size).coerceAtLeast(0))
        val allMenuActions = leadingActions.drop(visibleLeading.size) +
            trailingActions.drop(visibleTrailing.size) + menuActions

        Row(
            modifier = if (fillAvailableWidth) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (fillAvailableWidth) Arrangement.SpaceBetween else Arrangement.Start,
        ) {
            ToolbarActionButton(previousAction)
            AnimatedVisibility(
                visible = isContentVisible,
                enter = fadeIn() + expandHorizontally(),
                exit = shrinkHorizontally() + fadeOut(),
            ) {
                Row {
                    visibleLeading.forEach { ToolbarActionButton(it) }
                    bookmarkAction?.let { ToolbarActionButton(it) }
                    if (allMenuActions.isNotEmpty()) RibbonMenu(allMenuActions)
                    visibleTrailing.forEach { ToolbarActionButton(it) }
                }
            }
            ToolbarActionButton(nextAction)
        }
    }
}

@Composable
private fun RibbonMenu(actions: List<ToolbarAction>) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        ToolbarActionButton(
            ToolbarAction(
                icon = Icons.Default.Menu,
                label = LocalFeedFlowStrings.current.moreOptionsButtonContentDescription,
                testTag = ReaderModeE2eIds.MORE_MENU_BUTTON,
                onClick = { isOpen = true },
            ),
        )
        DropdownMenu(
            modifier = Modifier.exposeTestTagsAsResourceIds(),
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = MaterialTheme.shapes.large,
        ) {
            actions.forEach { action ->
                ToolbarActionMenuItem(
                    action = action,
                    onClick = {
                        action.onClick()
                        isOpen = false
                    },
                )
            }
        }
    }
}

/** Previous, bookmark, menu and next. */
private const val FIXED_BUTTONS = 4

@Composable
private fun ToolbarActionButton(
    action: ToolbarAction,
    modifier: Modifier = Modifier,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Above,
        ),
        state = rememberTooltipState(),
        tooltip = {
            PlainTooltip(modifier = Modifier.toolbarTooltipE2eTag()) {
                Text(action.label)
            }
        },
        modifier = modifier,
    ) {
        IconButton(
            enabled = action.enabled,
            modifier = action.testTagModifier(),
            onClick = action.onClick,
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.label,
            )
        }
    }
}

@Composable
private fun ToolbarActionMenuItem(
    action: ToolbarAction,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        modifier = action.testTagModifier(),
        text = { Text(action.label) },
        enabled = action.enabled,
        onClick = onClick,
        leadingIcon = {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = if (action.isSelected == true) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                )
            }
        } else {
            null
        },
    )
}

private fun ToolbarAction.testTagModifier(): Modifier =
    testTag?.let { Modifier.testTag(it) } ?: Modifier

private fun Modifier.toolbarTooltipE2eTag(): Modifier =
    exposeTestTagsAsResourceIds().testTag(ReaderModeE2eIds.TOOLTIP)

@Composable
private fun readerToolbarShape(hasAudio: Boolean): Shape =
    if (hasAudio) RoundedCornerShape(28.dp) else FloatingToolbarDefaults.ContainerShape

private fun MutableList<ToolbarAction>.addReportAction(
    state: ArticleReportUiState,
    strings: FeedFlowStrings,
    onClick: () -> Unit,
) {
    if (state.canReport) {
        add(
            ToolbarAction(
                icon = Icons.Default.BugReport,
                label = strings.articleReportAction,
                testTag = ReaderModeE2eIds.REPORT_ACTION,
                enabled = !state.sending,
                onClick = onClick,
            ),
        )
    }
}

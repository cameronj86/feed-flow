package com.prof18.feedflow.android.readermode

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.ArticleReportUiState
import com.prof18.feedflow.core.model.ReaderFontFamily
import com.prof18.feedflow.core.model.ReaderModeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ReaderModeFloatingToolbarTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `previous and next take keyboard focus while the toolbar is collapsed`() {
        // Buttons only take focus outside touch mode, as after a key press.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        setToolbar(expanded = false)

        listOf(ReaderModeE2eIds.PREVIOUS_BUTTON, ReaderModeE2eIds.NEXT_BUTTON).forEach { tag ->
            compose.onNodeWithTag(tag).requestFocus().assertIsFocused()
        }
    }

    @Test
    fun `saving to Joey passes on the article's address`() {
        val saved = mutableListOf<String>()
        setToolbar(expanded = true, onSaveToWallabagClick = { saved += it })

        compose.onNodeWithTag(ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON).performClick()

        assertEquals(listOf("https://example.com/article"), saved)
    }

    @Test
    fun `there is no Joey button without an app to save to`() {
        setToolbar(expanded = true, onSaveToWallabagClick = null)

        compose.onNodeWithTag(ReaderModeE2eIds.BROWSER_BUTTON).assertExists()
        compose.onNodeWithTag(ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w800dp-h1100dp")
    fun `the ribbon goes from previous to next, with the rest behind the menu`() {
        setToolbar(expanded = true, onSaveToWallabagClick = {})

        val positions = listOf(
            ReaderModeE2eIds.PREVIOUS_BUTTON,
            ReaderModeE2eIds.BROWSER_BUTTON,
            ReaderModeE2eIds.BOOKMARK_BUTTON,
            ReaderModeE2eIds.MORE_MENU_BUTTON,
            ReaderModeE2eIds.STATS_BUTTON,
            ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON,
            ReaderModeE2eIds.NEXT_BUTTON,
        ).map { compose.onNodeWithTag(it).assertIsDisplayed().getBoundsInRoot().left }
        assertEquals(positions.sorted().distinct(), positions)

        compose.onNodeWithText("Share").assertDoesNotExist()
        compose.onNodeWithTag(ReaderModeE2eIds.MORE_MENU_BUTTON).performClick()
        compose.onNodeWithText("Share").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp")
    fun `on a phone the stats are in the menu`() {
        setToolbar(expanded = true, onSaveToWallabagClick = {})

        compose.onNodeWithTag(ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON).assertIsDisplayed()
        compose.onNodeWithTag(ReaderModeE2eIds.STATS_BUTTON).assertDoesNotExist()
        compose.onNodeWithTag(ReaderModeE2eIds.MORE_MENU_BUTTON).performClick()
        compose.onNodeWithTag(ReaderModeE2eIds.STATS_BUTTON).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w240dp-h800dp")
    fun `buttons that don't fit are in the menu`() {
        val saved = mutableListOf<String>()
        setToolbar(expanded = true, onSaveToWallabagClick = { saved += it })

        listOf(ReaderModeE2eIds.PREVIOUS_BUTTON, ReaderModeE2eIds.NEXT_BUTTON, ReaderModeE2eIds.BOOKMARK_BUTTON)
            .forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        compose.onNodeWithTag(ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON).assertDoesNotExist()

        compose.onNodeWithTag(ReaderModeE2eIds.MORE_MENU_BUTTON).performClick()
        compose.onNodeWithTag(ReaderModeE2eIds.SAVE_TO_WALLABAG_BUTTON).performClick()
        assertEquals(listOf("https://example.com/article"), saved)
    }

    private fun setToolbar(expanded: Boolean, onSaveToWallabagClick: ((String) -> Unit)? = null) {
        compose.setContent {
            FeedFlowTheme {
                ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                    ReaderModeFloatingToolbar(
                        readerModeState = ReaderModeState.ContentNotAvailable(
                            url = "https://example.com/article",
                            id = "article",
                            isBookmarked = false,
                        ),
                        fontSize = 16,
                        expanded = expanded,
                        canNavigatePrevious = true,
                        canNavigateNext = true,
                        onNavigateToPrevious = {},
                        onNavigateToNext = {},
                        onBookmarkClick = { _, _ -> },
                        openInBrowser = {},
                        onShareClick = { _, _ -> },
                        onArchiveClick = {},
                        onCommentsClick = {},
                        onToggleContentSource = {},
                        onListenClick = {},
                        isPreparingSpeech = false,
                        isSpeechPlaying = false,
                        showTextSettings = false,
                        onShowTextSettingsChange = {},
                        onFontSizeChange = {},
                        lineHeight = 24,
                        onLineHeightChange = {},
                        titleFontSize = 24,
                        onTitleFontSizeChange = {},
                        headlineFont = ReaderFontFamily.SYSTEM,
                        bodyFont = ReaderFontFamily.SYSTEM,
                        onFontFamiliesChange = { _, _ -> },
                        articleReportState = ArticleReportUiState(),
                        onReportArticle = {},
                        onSaveToWallabagClick = onSaveToWallabagClick,
                    )
                }
            }
        }
    }
}

package com.prof18.feedflow.android.ui.home.components.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.prof18.feedflow.android.readermode.LocalSaveToJoey
import com.prof18.feedflow.android.readermode.SaveToJoey
import com.prof18.feedflow.android.ui.preview.feedItemsForPreview
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.FeedItem
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.i18n.EnFeedFlowStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeedItemContextMenuTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `article actions come first and feed actions last`() {
        val feedItem = feedItemsForPreview.first().copy(
            url = "https://example.com/article",
            commentsUrl = "https://example.com/comments",
            isRead = false,
            isBookmarked = false,
        )
        setMenu(feedItem, saveToJoey = { _, _ -> })

        val expectedOrder = buildList {
            add(EnFeedFlowStrings.readerModeSaveToJoey)
            add(EnFeedFlowStrings.menuMarkAsRead)
            add(EnFeedFlowStrings.menuAddToBookmark)
            add(EnFeedFlowStrings.menuShare)
            add(EnFeedFlowStrings.menuOpenComments)
            add(EnFeedFlowStrings.menuShareComments)
            add(EnFeedFlowStrings.menuMarkAllAboveAsRead)
            add(EnFeedFlowStrings.menuMarkAllBelowAsRead)
            add(EnFeedFlowStrings.openFeedSettings)
            if (feedItem.feedSource.websiteUrlFallback() != null) add(EnFeedFlowStrings.openFeedWebsiteButton)
        }
        val actualOrder = expectedOrder.sortedBy { label ->
            compose.onNodeWithText(label).fetchSemanticsNode().positionInRoot.y
        }

        assertEquals(expectedOrder, actualOrder)
    }

    @Test
    fun `saving to Joey passes on the article and closes the menu`() {
        val saved = mutableListOf<Pair<FeedItemId, String>>()
        var isClosed = false
        val feedItem = feedItemsForPreview.first().copy(url = "https://example.com/article")
        setMenu(feedItem, saveToJoey = { id, url -> saved += id to url }, closeMenu = { isClosed = true })

        compose.onNodeWithText(EnFeedFlowStrings.readerModeSaveToJoey).performClick()

        assertEquals(listOf(FeedItemId(feedItem.id) to "https://example.com/article"), saved)
        assertTrue(isClosed)
    }

    @Test
    fun `there is no Joey option without Joey or without an address`() {
        var saveToJoey by mutableStateOf<SaveToJoey?>(null)
        var feedItem by mutableStateOf(feedItemsForPreview.first().copy(url = "https://example.com/article"))
        compose.setContent { Menu(feedItem, saveToJoey, closeMenu = {}) }
        compose.onNodeWithText(EnFeedFlowStrings.readerModeSaveToJoey).assertDoesNotExist()

        saveToJoey = { _, _ -> }
        compose.onNodeWithText(EnFeedFlowStrings.readerModeSaveToJoey).assertExists()

        feedItem = feedItem.copy(url = "")
        compose.onNodeWithText(EnFeedFlowStrings.readerModeSaveToJoey).assertDoesNotExist()
    }

    private fun setMenu(feedItem: FeedItem, saveToJoey: SaveToJoey?, closeMenu: () -> Unit = {}) {
        compose.setContent { Menu(feedItem, saveToJoey, closeMenu) }
    }

    @Composable
    private fun Menu(feedItem: FeedItem, saveToJoey: SaveToJoey?, closeMenu: () -> Unit) {
        FeedFlowTheme {
            ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                CompositionLocalProvider(LocalSaveToJoey provides saveToJoey) {
                    FeedItemContextMenu(
                        showMenu = true,
                        feedItem = feedItem,
                        shareMenuLabel = EnFeedFlowStrings.menuShare,
                        shareCommentsMenuLabel = EnFeedFlowStrings.menuShareComments,
                        onBookmarkClick = { _, _ -> },
                        onReadStatusClick = { _, _ -> },
                        onCommentClick = {},
                        closeMenu = closeMenu,
                        onShareClick = {},
                        onOpenFeedSettings = {},
                        onOpenFeedWebsite = {},
                        onMarkAllAboveAsRead = {},
                        onMarkAllBelowAsRead = {},
                    )
                }
            }
        }
    }
}

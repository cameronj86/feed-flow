package com.prof18.feedflow.android.ui.home.components.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.android.ui.preview.feedItemsForPreview
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.ignoreStrayTouches
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.FeedFilter
import com.prof18.feedflow.core.model.FeedFontSizes
import com.prof18.feedflow.core.model.FeedLayout
import com.prof18.feedflow.core.model.SwipeActionType.TOGGLE_READ_STATUS
import com.prof18.feedflow.core.model.SwipeActions
import com.prof18.feedflow.shared.presentation.model.NextFeedDisplayState
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1000dp-h800dp")
class FeedListGesturesTest {

    @get:Rule
    val compose = createComposeRule()

    private val items = (0 until ITEM_COUNT).map { index ->
        feedItemsForPreview.first().copy(
            id = "item-$index",
            title = "Article $index",
            isRead = false,
            isBookmarked = false,
        )
    }.toImmutableList()

    private val listState = LazyListState()
    private val opened = mutableListOf<String>()
    private val bookmarked = mutableListOf<Pair<String, Boolean>>()
    private val read = mutableListOf<Pair<String, Boolean>>()

    @Test
    fun `a swipe over a third of the row marks it as read in both directions`() {
        setList()

        drag("item-0", x = 140.dp)
        drag("item-1", x = (-140).dp)

        assertEquals(listOf("item-0" to true, "item-1" to true), read)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a swipe over a quarter of the row does nothing`() {
        setList()

        drag("item-0", x = 100.dp)
        drag("item-1", x = (-100).dp)

        assertTrue(read.isEmpty())
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a slanted scroll moves the list without marking anything`() {
        setList()

        drag("item-2", x = 150.dp, y = (-150).dp)

        assertTrue(read.isEmpty())
        assertTrue(compose.runOnIdle { listState.canScrollBackward })
    }

    @Test
    fun `grid cells are swiped relative to their own width`() {
        setList(width = 900.dp, layout = FeedLayout.CARD)

        drag("item-0", x = 100.dp)
        assertTrue(read.isEmpty())

        drag("item-0", x = 160.dp)
        assertEquals(listOf("item-0" to true), read)
    }

    @Test
    fun `a double tap bookmarks without opening`() {
        setList()

        compose.onNodeWithTag(FeedItemE2eIds.row("item-0")).performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(500)

        assertEquals(listOf("item-0" to true), bookmarked)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a single tap opens after a short wait`() {
        setList()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithTag(FeedItemE2eIds.row("item-0")).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(150)
        assertTrue(opened.isEmpty())

        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf("item-0"), opened)
        assertTrue(bookmarked.isEmpty())
    }

    @Test
    fun `a single tap opens at once when double tap is off`() {
        setList(isDoubleTapToBookmarkEnabled = false)
        compose.mainClock.autoAdvance = false

        compose.onNodeWithTag(FeedItemE2eIds.row("item-0")).performTouchInput { click() }
        compose.mainClock.advanceTimeByFrame()

        assertEquals(listOf("item-0"), opened)
    }

    @Test
    fun `a second finger does nothing while the first one scrolls`() {
        setList()

        touchList {
            down(pointerId = 0, position = Offset(centerX, height * 0.8f))
            repeat(5) { moveBy(pointerId = 0, delta = Offset(0f, -20.dp.toPx())) }
            down(pointerId = 1, position = Offset(centerX, height * 0.2f))
            advanceEventTime(50)
            up(pointerId = 1)
            repeat(5) { moveBy(pointerId = 0, delta = Offset(0f, -20.dp.toPx())) }
            // Neither does one that tries to swipe or long-press
            down(pointerId = 1, position = Offset(width * 0.2f, height * 0.4f))
            repeat(5) { moveBy(pointerId = 1, delta = Offset(40.dp.toPx(), 0f)) }
            up(pointerId = 1)
            down(pointerId = 1, position = Offset(centerX, height * 0.2f))
            advanceEventTime(1_000)
            up(pointerId = 1)
            up(pointerId = 0)
        }

        assertNothingHappened()
        assertTrue(compose.runOnIdle { listState.canScrollBackward })
    }

    @Test
    fun `a second finger that outlasts the scroll does not open an article`() {
        setList()

        touchList {
            down(pointerId = 0, position = Offset(centerX, height * 0.8f))
            repeat(5) { moveBy(pointerId = 0, delta = Offset(0f, -20.dp.toPx())) }
            down(pointerId = 1, position = Offset(centerX, height * 0.2f))
            up(pointerId = 0)
            advanceEventTime(50)
            up(pointerId = 1)
        }

        assertNothingHappened()
    }

    @Test
    fun `a graze before the scrolling finger does not open an article`() {
        setList()

        touchList {
            down(pointerId = 0, position = Offset(centerX, height * 0.2f))
            down(pointerId = 1, position = Offset(centerX, height * 0.8f))
            advanceEventTime(50)
            up(pointerId = 0)
            repeat(5) { moveBy(pointerId = 1, delta = Offset(0f, -40.dp.toPx())) }
            up(pointerId = 1)
        }

        assertNothingHappened()
        assertTrue(compose.runOnIdle { listState.canScrollBackward })
    }

    @Test
    fun `a graze right after a scroll does not open an article but a later tap does`() {
        setList()

        touchList {
            slowScroll()
            advanceEventTime(100)
            click(Offset(centerX, height * 0.3f))
        }
        assertNothingHappened()

        touchList {
            advanceEventTime(300)
            click(Offset(centerX, height * 0.3f))
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, opened.size)
    }

    @Test
    fun `a second scroll right after the first one still works`() {
        setList()
        touchList { slowScroll() }
        val before = compose.runOnIdle { listState.firstVisibleItemIndex }

        touchList {
            slowScroll()
            advanceEventTime(50)
            slowScroll()
        }

        assertTrue(compose.runOnIdle { listState.firstVisibleItemIndex } > before)
        assertNothingHappened()
    }

    private fun touchList(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag(LIST_TAG).performTouchInput(block)
        compose.waitForIdle()
    }

    /** Stops before lifting the finger, so that no fling follows. */
    private fun TouchInjectionScope.slowScroll() {
        down(Offset(centerX, height * 0.8f))
        repeat(10) { moveBy(Offset(0f, -20.dp.toPx())) }
        advanceEventTime(200)
        move()
        up()
    }

    private fun assertNothingHappened() {
        compose.mainClock.advanceTimeBy(500)
        assertTrue(opened.isEmpty())
        assertTrue(bookmarked.isEmpty())
        assertTrue(read.isEmpty())
        compose.onNodeWithText("Share").assertDoesNotExist()
    }

    @Test
    fun `grid cell width leaves room for the gaps`() {
        assertEquals(280.dp, gridCellWidth(gridWidth = 280.dp, minCellWidth = 280.dp))
        assertEquals(284.dp, gridCellWidth(gridWidth = 884.dp, minCellWidth = 280.dp))
    }

    private fun drag(itemId: String, x: Dp, y: Dp = 0.dp) {
        compose.onNodeWithTag(FeedItemE2eIds.row(itemId)).performTouchInput {
            dragFromCenter(Offset(x.toPx(), y.toPx()))
        }
        compose.waitForIdle()
    }

    private fun TouchInjectionScope.dragFromCenter(distance: Offset) {
        down(center)
        repeat(DRAG_STEPS) { moveBy(distance / DRAG_STEPS.toFloat()) }
        up()
    }

    private fun setList(
        width: Dp = 400.dp,
        layout: FeedLayout = FeedLayout.LIST,
        isDoubleTapToBookmarkEnabled: Boolean = true,
    ) {
        compose.setContent {
            FeedFlowTheme {
                ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                    Box(Modifier.requiredSize(width = width, height = 700.dp).testTag(LIST_TAG).ignoreStrayTouches()) {
                        FeedList(
                            feedItems = items,
                            nextFeedState = NextFeedDisplayState.NextFeedDisplayDisabledState,
                            feedFontSize = FeedFontSizes(),
                            feedLayout = layout,
                            currentFeedFilter = FeedFilter.Timeline,
                            shareMenuLabel = "Share",
                            shareCommentsMenuLabel = "Share with comments",
                            swipeActions = SwipeActions(TOGGLE_READ_STATUS, TOGGLE_READ_STATUS),
                            onVisibleFeedItemsChanged = {},
                            requestMoreItems = {},
                            onFeedItemClick = { opened += it.id },
                            onOpenInBrowser = {},
                            onBookmarkClick = { id, isBookmarked -> bookmarked += id.id to isBookmarked },
                            onReadStatusClick = { id, isRead -> read += id.id to isRead },
                            onCommentClick = {},
                            markAllAsRead = {},
                            onShareClick = {},
                            onOpenFeedSettings = {},
                            onOpenFeedWebsite = {},
                            onNavigateNext = {},
                            listState = listState,
                            isDoubleTapToBookmarkEnabled = isDoubleTapToBookmarkEnabled,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val ITEM_COUNT = 40
        const val LIST_TAG = "list"
        const val DRAG_STEPS = 20
    }
}

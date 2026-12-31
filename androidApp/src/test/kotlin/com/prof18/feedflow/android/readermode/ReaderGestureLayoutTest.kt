package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.prof18.feedflow.android.ui.preview.feedItemsForPreview
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderGestureSettings
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.core.model.ReaderModeState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderGestureLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    private val webView = TallWebView(ApplicationProvider.getApplicationContext())
    private val page = ReaderPage().apply { attach(webView) }
    private val taps = mutableListOf<ReaderTapZone>()
    private val opened = mutableListOf<Boolean>()

    private var settings by mutableStateOf(ReaderGestureSettings())
    private var state by mutableStateOf<ReaderModeState>(success(id = "open"))
    private var hasAdjacent = true
    private val adjacent = feedItemsForPreview.first().copy(
        id = "adjacent",
        title = "Adjacent article",
        imageUrl = null,
    )

    @Before
    fun setUp() = compose.setContent {
        FeedFlowTheme {
            ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                ReaderGestureLayout(
                    readerModeState = state,
                    settings = settings,
                    page = page,
                    isPageReady = true,
                    peekAdjacentArticle = { adjacent.takeIf { hasAdjacent } },
                    onOpenNextArticle = { opened += true },
                    onOpenPreviousArticle = { opened += false },
                    onTap = { taps += it },
                ) {
                    Box(modifier = Modifier.fillMaxSize().testTag("article"))
                }
            }
        }
    }

    @Test
    fun `a graze during or right after a scroll does not turn the page`() {
        gesture {
            down(pointerId = 0, position = Offset(centerX, height * 0.7f))
            repeat(5) { moveBy(pointerId = 0, delta = Offset(0f, -40f)) }
            down(pointerId = 1, position = Offset(width * 0.8f, height * 0.5f))
            up(pointerId = 1)
            up(pointerId = 0)
            advanceEventTime(100)
            down(Offset(width * 0.8f, height * 0.5f))
            up()
        }
        assertEquals(emptyList<ReaderTapZone>(), taps)

        compose.onNodeWithTag("article").performTouchInput { advanceEventTime(300) }
        tap(x = 0.8f, y = 0.5f)
        assertEquals(listOf(ReaderTapZone.PAGE_DOWN), taps)
    }

    @Test
    fun `taps report their zone`() {
        tap(x = 0.2f, y = 0.5f)
        tap(x = 0.8f, y = 0.5f)
        tap(x = 0.5f, y = 0.1f)
        tap(x = 0.5f, y = 0.9f)
        tap(x = 0.5f, y = 0.98f)

        assertEquals(
            listOf(
                ReaderTapZone.PAGE_UP,
                ReaderTapZone.PAGE_DOWN,
                ReaderTapZone.BUTTONS,
                ReaderTapZone.TEXT_SETTINGS,
                ReaderTapZone.FOOTER,
            ),
            taps,
        )
    }

    @Test
    fun `scrolling and long presses are not taps`() {
        gesture {
            down(center)
            moveBy(Offset(x = 5f, y = -200f))
            up()
        }
        gesture {
            down(center)
            advanceEventTime(durationMillis = 1_000)
            up()
        }
        assertEquals(emptyList<ReaderTapZone>(), taps)
        assertEquals(emptyList<Boolean>(), opened)
    }

    @Test
    fun `swiping left opens the next article and right the previous one`() {
        swipe(from = 0.85f, to = 0.1f)
        assertEquals(listOf(true), opened)

        // The preview stays until the article is there
        compose.onNodeWithText("Adjacent article").assertIsDisplayed()
        state = success(id = "adjacent")
        compose.waitForIdle()
        compose.onNodeWithText("Adjacent article").assertDoesNotExist()

        swipe(from = 0.15f, to = 0.9f)
        assertEquals(listOf(true, false), opened)
        assertEquals(emptyList<ReaderTapZone>(), taps)
    }

    @Test
    fun `short swipes open nothing`() {
        swipe(from = 0.7f, to = 0.4f)
        assertEquals(emptyList<Boolean>(), opened)
        compose.onNodeWithText("Adjacent article").assertDoesNotExist()

        settings = settings.copy(swipeDistancePercent = 20)
        compose.waitForIdle()
        swipe(from = 0.7f, to = 0.4f)
        assertEquals(listOf(true), opened)
    }

    @Test
    fun `swiping past the last article opens nothing`() {
        hasAdjacent = false
        swipe(from = 0.85f, to = 0.1f)
        assertEquals(emptyList<Boolean>(), opened)
    }

    @Test
    fun `each gesture can be turned off`() {
        settings = ReaderGestureSettings(isTapZonesEnabled = false, isSwipeBetweenArticlesEnabled = false)
        compose.waitForIdle()
        tap(x = 0.8f, y = 0.5f)
        swipe(from = 0.85f, to = 0.1f)
        assertEquals(emptyList<ReaderTapZone>(), taps)
        assertEquals(emptyList<Boolean>(), opened)
    }

    private fun tap(x: Float, y: Float) = gesture {
        down(percentOffset(x, y))
        up()
    }

    private fun swipe(from: Float, to: Float) = gesture {
        down(percentOffset(from, y = 0.5f))
        for (step in 1..10) moveTo(percentOffset(from + (to - from) * step / 10, y = 0.5f))
        up()
    }

    /** The page reports each touch after the fact, as it does on a device. */
    private fun gesture(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("article").performTouchInput(block)
        compose.runOnUiThread { webView.reportTouch(blocksTap = false, blocksSwipe = false) }
        compose.waitForIdle()
    }

    private companion object {
        fun success(id: String) = ReaderModeState.Success(
            ReaderModeData(
                id = FeedItemId(id),
                title = "Title",
                content = "<p>Text</p>",
                url = "https://example.com/$id",
                baseUrl = "https://example.com",
                fontSize = 16,
                lineHeight = 24,
                isBookmarked = false,
            ),
        )
    }
}

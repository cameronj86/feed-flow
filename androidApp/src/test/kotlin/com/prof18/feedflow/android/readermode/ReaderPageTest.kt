package com.prof18.feedflow.android.readermode

import android.content.Context
import android.os.Looper
import android.webkit.WebView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.prof18.feedflow.shared.domain.readingstats.ReadingViewport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReaderPageTest {
    private var now = 10_000L
    private val webView = TallWebView(ApplicationProvider.getApplicationContext())
    private val page = ReaderPage(now = { now }).apply {
        attach(webView)
        onLaidOut()
    }

    @Test
    fun `zones match Joey`() {
        val size = IntSize(width = 800, height = 1280)
        assertEquals(ReaderTapZone.BUTTONS, readerTapZone(Offset(x = 400f, y = 100f), size))
        assertEquals(ReaderTapZone.PAGE_UP, readerTapZone(Offset(x = 100f, y = 600f), size))
        assertEquals(ReaderTapZone.PAGE_DOWN, readerTapZone(Offset(x = 700f, y = 600f), size))
        assertEquals(ReaderTapZone.TEXT_SETTINGS, readerTapZone(Offset(x = 100f, y = 1000f), size))
        assertEquals(ReaderTapZone.TEXT_SETTINGS, readerTapZone(Offset(x = 100f, y = 1210f), size))
        assertEquals(ReaderTapZone.FOOTER, readerTapZone(Offset(x = 100f, y = 1220f), size))
    }

    @Test
    fun `a page turn leaves out what is covered and keeps some of the last page`() {
        turn(up = false)
        // 95% of 1000 - 50 - 50
        assertEquals(855, webView.scrollY)

        now += 1_000
        turn(up = true)
        assertEquals(0, webView.scrollY)
    }

    @Test
    fun `page turns stop at the ends`() {
        turn(up = true)
        assertEquals(0, webView.scrollY)

        repeat(times = 10) { turn(up = false) }
        assertEquals(TallWebView.CONTENT_HEIGHT - TallWebView.HEIGHT, webView.scrollY)
    }

    @Test
    fun `the footer shows how much is read and the time left`() {
        page.updateProgress()
        assertEquals(0f, page.progress)

        webView.scrollTo(0, 750)
        page.onScrolled()
        assertEquals(0.25f, page.progress)
        assertEquals(0, percentRead(0f))
        assertEquals(25, percentRead(0.25f))
        assertEquals(99, percentRead(0.999f))
        assertEquals(100, percentRead(1f))

        assertEquals(6, minutesLeft(progress = 0.25f, words = 1_600))
        assertEquals(1, minutesLeft(progress = 0.99f, words = 1_600))
        assertEquals(null, minutesLeft(progress = 1f, words = 1_600))
        assertEquals(null, minutesLeft(progress = 0f, words = 20))
    }

    @Test
    fun `the next article doesn't look read while it loads`() {
        webView.scrollTo(0, 3_000)
        page.onScrolled()
        assertEquals(1f, page.progress)

        // Emptying the page scrolls it to the top
        page.onLoading()
        webView.contentHeightCss = 0
        webView.scrollTo(0, 0)
        page.onScrolled()
        assertEquals(null, page.progress)
        assertEquals(null, page.readingViewport())

        webView.contentHeightCss = TallWebView.CONTENT_HEIGHT
        page.onLaidOut()
        assertEquals(0f, page.progress)
        assertEquals(ReadingViewport(top = 0.0, bottom = 0.25, articleHeight = 4_000.0), page.readingViewport())
    }

    @Test
    fun `quick page turns count from where the last one ends`() {
        turn(up = false)
        // As if it was still moving
        webView.scrollTo(0, 100)
        now += 100
        turn(up = false)
        assertEquals(1710, webView.scrollY)
    }

    @Test
    fun `dragging takes over from a page turn`() {
        turn(up = false)
        page.onDrag()
        webView.scrollTo(0, 100)
        turn(up = false)
        assertEquals(955, webView.scrollY)
    }

    @Test
    fun `taps on links are left alone`() = runTest {
        page.onTouchDown()
        report(blocksTap = true, blocksSwipe = false)
        assertFalse(page.isTapFree())
        assertTrue(page.canSwipe(left = true))

        page.onTouchDown()
        report(blocksTap = false, blocksSwipe = false)
        assertTrue(page.isTapFree())
    }

    @Test
    fun `a tap that the page never saw does nothing`() = runTest {
        page.onTouchDown()
        assertFalse(page.isTapFree())
    }

    @Test
    fun `a tap that stops a fling does nothing`() = runTest {
        page.onScrolled()
        now += 20
        page.onTouchDown()
        report(blocksTap = false, blocksSwipe = false)
        assertFalse(page.isTapFree())
    }

    @Test
    fun `a tap during a page turn counts`() = runTest {
        turn(up = false)
        page.onScrolled()
        now += 20
        page.onTouchDown()
        report(blocksTap = false, blocksSwipe = false)
        assertTrue(page.isTapFree())
    }

    @Test
    fun `wide code blocks scroll instead of swiping`() {
        page.onTouchDown()
        report(blocksTap = false, blocksSwipe = true)
        assertFalse(page.canSwipe(left = true))
    }

    private fun turn(up: Boolean) =
        page.turnPage(up = up, percent = 95, topInset = 50, bottomInset = 50, animate = false)

    private fun report(blocksTap: Boolean, blocksSwipe: Boolean) = webView.reportTouch(blocksTap, blocksSwipe)
}

internal class TallWebView(context: Context) : WebView(context) {
    init {
        // Robolectric's WebView ignores layout()
        right = WIDTH
        bottom = HEIGHT
    }

    var contentHeightCss = CONTENT_HEIGHT

    override fun getContentHeight(): Int = contentHeightCss

    @Deprecated("Deprecated in Java")
    override fun getScale(): Float = 1f

    override fun canScrollHorizontally(direction: Int): Boolean = false

    /** What the script in the page does. */
    fun reportTouch(blocksTap: Boolean, blocksSwipe: Boolean) {
        val reporter = shadowOf(this).getJavascriptInterface("feedFlowReader")
        reporter.javaClass
            .getMethod("onTouch", Boolean::class.java, Boolean::class.java)
            .apply { isAccessible = true }
            .invoke(reporter, blocksTap, blocksSwipe)
        shadowOf(Looper.getMainLooper()).idle()
    }

    companion object {
        const val WIDTH = 800
        const val HEIGHT = 1000
        const val CONTENT_HEIGHT = 4000
    }
}

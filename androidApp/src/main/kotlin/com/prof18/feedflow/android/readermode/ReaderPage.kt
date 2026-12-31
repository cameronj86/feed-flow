package com.prof18.feedflow.android.readermode

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.prof18.feedflow.shared.domain.readingstats.ReadingViewport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** What is under the finger, as the page sees it. */
internal data class ReaderTouch(val blocksTap: Boolean, val blocksSwipe: Boolean)

/** The article's WebView, as the reader gestures need it. Only used on the main thread. */
internal class ReaderPage(private val now: () -> Long = SystemClock::uptimeMillis) {

    /** Called when the text of an article is there, which can be long before its images are. */
    var onReady: () -> Unit = {}

    /** 0 at the top and 1 at the end, null while there is no article. */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** Until then the height is that of nothing, or of the last article, and everything looks read. */
    private var isLaidOut = false

    private val mainThread = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var touch = CompletableDeferred<ReaderTouch>()
    private var wasScrollingOnTouchDown = false
    private var lastScrollAt = 0L
    private var pageTurnedAt = 0L
    private var pageTarget = 0
    private var pageTurn: ValueAnimator? = null

    // After a page turn, taps in quick succession count from where it ends
    private val isTurning: Boolean get() = now() - pageTurnedAt < TURNING_MS

    @SuppressLint("AddJavascriptInterface")
    fun attach(webView: WebView) {
        this.webView = webView
        onLoading()
        lastScrollAt = 0
        pageTurnedAt = 0
        webView.addJavascriptInterface(Reporter(webView), JS_NAME)
    }

    fun detach(webView: WebView) {
        if (this.webView !== webView) return
        stopTurning()
        this.webView = null
    }

    /** Another article, or the same one with other content, is about to replace the page. */
    fun onLoading() {
        isLaidOut = false
        progress = null
    }

    fun onLaidOut() {
        isLaidOut = true
        updateProgress()
    }

    /** What is on screen, or null until the text is laid out. */
    fun readingViewport(): ReadingViewport? {
        val webView = webView?.takeIf { isLaidOut } ?: return null
        val contentHeight = webView.contentHeightPx().toDouble()
        if (contentHeight <= 0 || webView.height <= 0) return null
        return ReadingViewport(
            top = webView.scrollY / contentHeight,
            bottom = (webView.scrollY + webView.height) / contentHeight,
            articleHeight = contentHeight,
        )
    }

    fun onScrolled() {
        lastScrollAt = now()
        updateProgress()
    }

    fun updateProgress() {
        val webView = webView?.takeIf { isLaidOut } ?: return
        val contentHeight = webView.contentHeightPx()
        progress = when {
            contentHeight <= 0 || webView.height <= 0 -> null
            contentHeight <= webView.height -> 1f
            else -> (webView.scrollY / (contentHeight - webView.height).toFloat()).coerceIn(0f, 1f)
        }
    }

    fun onTouchDown() {
        touch = CompletableDeferred()
        // Such a touch stops a fling. A page turn is different: the next tap turns another page.
        wasScrollingOnTouchDown = now() - lastScrollAt < SCROLLING_MS && !isTurning
    }

    /** The finger takes over from a page turn that is still moving. */
    fun onDrag() = stopTurning()

    /**
     * Whether a tap is free for the zones, rather than on a link, on another view or to stop a fling.
     * The page reports what was touched a bit later than the touch itself.
     */
    suspend fun isTapFree(): Boolean {
        if (wasScrollingOnTouchDown) return false
        val touch = touch
        return withTimeoutOrNull(TOUCH_REPORT_TIMEOUT) { touch.await() }?.blocksTap == false
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun canSwipe(left: Boolean): Boolean {
        val blocked = touch.isCompleted && touch.getCompleted().blocksSwipe
        return !blocked && webView?.canScrollHorizontally(if (left) 1 else -1) == false
    }

    /**
     * @param topInset the height at the top where the article is covered
     * @param bottomInset the same at the bottom
     */
    fun turnPage(up: Boolean, percent: Int, topInset: Int, bottomInset: Int, animate: Boolean) {
        val webView = webView ?: return
        val from = if (isTurning) pageTarget else webView.scrollY
        pageTarget = pageTurnTarget(
            from = from,
            up = up,
            visibleHeight = webView.height - topInset - bottomInset,
            percent = percent,
            maxScroll = webView.contentHeightPx() - webView.height,
        )
        pageTurnedAt = now()

        pageTurn?.cancel()
        if (animate) {
            pageTurn = ValueAnimator.ofInt(webView.scrollY, pageTarget).apply {
                addUpdateListener { webView.scrollTo(webView.scrollX, it.animatedValue as Int) }
                duration = PAGE_TURN_MS
                interpolator = DecelerateInterpolator()
                start()
            }
        } else {
            webView.scrollTo(webView.scrollX, pageTarget)
        }
    }

    private fun stopTurning() {
        pageTurn?.cancel()
        pageTurn = null
        pageTurnedAt = 0
    }

    private inner class Reporter(private val source: WebView) {
        @JavascriptInterface
        fun onTouch(blocksTap: Boolean, blocksSwipe: Boolean) {
            mainThread.post { touch.complete(ReaderTouch(blocksTap, blocksSwipe)) }
        }

        @JavascriptInterface
        fun onReady() {
            mainThread.post {
                if (webView !== source) return@post
                this@ReaderPage.onReady()
                // The text is there, but its height only is once it has been drawn
                source.postVisualStateCallback(
                    0,
                    object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) {
                            if (webView === source) onLaidOut()
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val JS_NAME = "feedFlowReader"
        private const val SCROLLING_MS = 60L
        private const val TURNING_MS = 400L
        private const val PAGE_TURN_MS = 250L
        private val TOUCH_REPORT_TIMEOUT = 240.milliseconds

        /** Goes into the article's HTML, so that it works before the images are loaded. */
        // language=html
        val SCRIPT = """
            <script>
            document.addEventListener("touchstart", function(event) {
                var control = !!event.target.closest(
                    "a, button, input, textarea, select, summary, label, video, audio, iframe, img");
                var scrolls = false;
                for (var node = event.target; node && node !== document.body; node = node.parentElement) {
                    if (node.scrollWidth > node.clientWidth + 1
                        && /auto|scroll/.test(getComputedStyle(node).overflowX)) scrolls = true;
                }
                var selection = window.getSelection();
                var selecting = !!selection && !selection.isCollapsed;
                $JS_NAME.onTouch(control || selecting, scrolls || selecting);
            }, { capture: true, passive: true });
            document.addEventListener("DOMContentLoaded", function() { $JS_NAME.onReady(); });
            </script>
        """.trimIndent()
    }
}

@Suppress("DEPRECATION")
private fun WebView.contentHeightPx(): Int = (contentHeight * scale).toInt()

internal fun pageTurnTarget(from: Int, up: Boolean, visibleHeight: Int, percent: Int, maxScroll: Int): Int {
    val step = (visibleHeight.coerceAtLeast(0) * percent / 100f).roundToInt()
    return (if (up) from - step else from + step).coerceIn(0, maxScroll.coerceAtLeast(0))
}

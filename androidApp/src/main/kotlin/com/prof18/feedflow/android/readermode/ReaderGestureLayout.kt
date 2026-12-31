package com.prof18.feedflow.android.readermode

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.android.ui.utils.LocalReduceMotion
import com.prof18.feedflow.android.ui.utils.ignoreStrayTouches
import com.prof18.feedflow.core.model.FeedItem
import com.prof18.feedflow.core.model.ReaderGestureSettings
import com.prof18.feedflow.core.model.ReaderModeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

/**
 * Tap zones, and swiping between articles, around the whole reader.
 *
 * Gestures only work on an article. The website that replaces an article without content keeps all touches.
 *
 * @param isPageReady whether the text of the article in [readerModeState] is on screen
 * @param onTap a tap on the article that isn't meant for anything in it
 */
@Composable
internal fun ReaderGestureLayout(
    readerModeState: ReaderModeState,
    settings: ReaderGestureSettings,
    page: ReaderPage,
    isPageReady: Boolean,
    peekAdjacentArticle: (next: Boolean) -> FeedItem?,
    onOpenNextArticle: () -> Unit,
    onOpenPreviousArticle: () -> Unit,
    onTap: (ReaderTapZone) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val swipe = remember { ReaderSwipeState() }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val systemGestures = WindowInsets.systemGestures

    val currentSettings by rememberUpdatedState(settings)
    val currentPeek by rememberUpdatedState(peekAdjacentArticle)
    val currentOpenNext by rememberUpdatedState(onOpenNextArticle)
    val currentOpenPrevious by rememberUpdatedState(onOpenPreviousArticle)
    val currentOnTap by rememberUpdatedState(onTap)
    val isAnimated by rememberUpdatedState(!LocalReduceMotion.current)

    val listener = remember(page, density, layoutDirection, systemGestures) {
        object : ReaderGestureListener {
            override fun onTouchDown() = page.onTouchDown()

            override fun onDrag() = page.onDrag()

            override fun onTap(position: Offset, size: IntSize) {
                if (!currentSettings.isTapZonesEnabled || swipe.isBusy) return
                scope.launch {
                    if (page.isTapFree() && !swipe.isBusy) currentOnTap(readerTapZone(position, size))
                }
            }

            override fun onSwipeStart(downX: Float, left: Boolean, size: IntSize): Boolean {
                // The system's back gesture starts at the edges
                val edge = with(density) { 24.dp.roundToPx() }
                val start = max(edge, systemGestures.getLeft(density, layoutDirection))
                val end = size.width - max(edge, systemGestures.getRight(density, layoutDirection))
                return currentSettings.isSwipeBetweenArticlesEnabled && !swipe.isBusy &&
                    downX > start && downX < end && page.canSwipe(left)
            }

            override fun onSwipe(distance: Float) = swipe.moveTo(
                distance = distance,
                openFraction = currentSettings.swipeDistancePercent / 100f,
                peekAdjacentArticle = currentPeek,
            )

            override fun onSwipeEnd(cancelled: Boolean) = swipe.release(scope, cancelled, isAnimated) { next ->
                if (next) currentOpenNext() else currentOpenPrevious()
            }
        }
    }

    CloseSwipePreview(swipe, readerModeState, isPageReady)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { swipe.width = it.width }
            .then(
                if (readerModeState is ReaderModeState.Success) {
                    Modifier.ignoreStrayTouches(ignoreOtherFingers = false).readerGestures(listener)
                } else {
                    Modifier
                },
            ),
    ) {
        Box(modifier = Modifier.graphicsLayer { translationX = swipe.offset }) {
            content()
        }
        val article = swipe.article
        if (article != null) {
            ReaderArticlePreview(
                article = article,
                isNext = swipe.isNext,
                willOpen = swipe.willOpen,
                isOpening = swipe.isOpening,
                modifier = Modifier.graphicsLayer {
                    alpha = swipe.previewAlpha.value
                    translationX = swipe.previewOffset
                },
            )
        }
    }
}

/** The preview covers the reader until the new article can be read. */
@Composable
private fun CloseSwipePreview(swipe: ReaderSwipeState, readerModeState: ReaderModeState, isPageReady: Boolean) {
    LaunchedEffect(swipe.isOpening, readerModeState, isPageReady) {
        if (!swipe.isOpening || readerModeState is ReaderModeState.Loading) return@LaunchedEffect
        val isOpened = readerModeState.getId == swipe.article?.id
        val isReadable = readerModeState !is ReaderModeState.Success || isPageReady
        // Neither should take long. If one never comes, the reader must not stay covered.
        if (!isOpened || !isReadable) delay(READY_TIMEOUT)
        swipe.fadeOutPreview()
    }
}

internal class ReaderSwipeState {
    var width by mutableIntStateOf(0)
    var offset by mutableFloatStateOf(0f)
        private set
    var article by mutableStateOf<FeedItem?>(null)
        private set
    var isNext by mutableStateOf(true)
        private set
    var willOpen by mutableStateOf(false)
        private set
    var isOpening by mutableStateOf(false)
        private set
    val previewAlpha = Animatable(1f)

    private var isSettling by mutableStateOf(false)

    /** No other gestures until this ends. */
    val isBusy: Boolean get() = isSettling || isOpening

    val previewOffset: Float
        get() = when {
            isOpening -> 0f
            isNext -> offset + width
            else -> offset - width
        }

    fun moveTo(distance: Float, openFraction: Float, peekAdjacentArticle: (Boolean) -> FeedItem?) {
        val next = distance < 0
        if (offset == 0f || next != isNext) {
            isNext = next
            article = peekAdjacentArticle(next)
        }
        // Without an article there, the reader only gives a little
        offset = if (article == null) distance * NOTHING_THERE_RESISTANCE else distance
        willOpen = article != null && abs(distance) > width * openFraction
    }

    fun release(scope: CoroutineScope, cancelled: Boolean, isAnimated: Boolean, open: (next: Boolean) -> Unit) {
        val opens = willOpen && !cancelled
        isSettling = true
        scope.launch {
            val target = when {
                !opens -> 0f
                isNext -> -width.toFloat()
                else -> width.toFloat()
            }
            if (isAnimated) {
                animate(
                    initialValue = offset,
                    targetValue = target,
                    animationSpec = tween(durationMillis = SETTLE_MS, easing = LinearOutSlowInEasing),
                ) { value, _ -> offset = value }
            }
            isOpening = opens
            offset = 0f
            willOpen = false
            isSettling = false
            if (opens) open(isNext) else article = null
        }
    }

    suspend fun fadeOutPreview() {
        previewAlpha.animateTo(0f, tween(durationMillis = 150))
        article = null
        previewAlpha.snapTo(1f)
        // Last, because it cancels the effect that runs this
        isOpening = false
    }

    private companion object {
        const val SETTLE_MS = 180
        const val NOTHING_THERE_RESISTANCE = 0.15f
    }
}

private val READY_TIMEOUT = 3.seconds

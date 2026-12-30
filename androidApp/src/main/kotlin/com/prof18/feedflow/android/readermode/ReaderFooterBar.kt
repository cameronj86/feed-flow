package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.prof18.feedflow.android.ui.style.Spacing
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.PreviewTheme
import com.prof18.feedflow.core.model.ReaderFooter
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.core.model.ReaderModeState
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

internal val READER_FOOTER_HEIGHT = 40.dp

/** Joey's footer: how much of the article is left, and how many articles were read. */
@Composable
internal fun ReaderFooterBar(
    readerModeState: ReaderModeState,
    footer: ReaderFooter,
    page: ReaderPage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (footer == ReaderFooter.HIDDEN || readerModeState !is ReaderModeState.Success) return

    val article = readerModeState.readerModeData
    ReaderFooterContent(
        progress = page.progress,
        words = rememberWordCount(article),
        articlesRead = rememberArticlesRead(article, footer),
        footer = footer,
        onClick = onClick,
        modifier = modifier,
    )

    // The article also gets longer without scrolling, as its images load
    LaunchedEffect(page) {
        while (true) {
            page.updateProgress()
            delay(PROGRESS_INTERVAL)
        }
    }
}

@Composable
private fun rememberWordCount(article: ReaderModeData): Int {
    val readingLog = koinInject<ReadingLog>()
    var words by remember(article.id) { mutableIntStateOf(0) }
    LaunchedEffect(article.id, article.content) { words = readingLog.countArticleWords(article) }
    return words
}

/** Loaded again for every article and after a pause, which is when a finished article is logged. */
@Composable
private fun rememberArticlesRead(article: ReaderModeData, footer: ReaderFooter): Int? {
    val readingLog = koinInject<ReadingLog>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var articles by remember(footer) { mutableStateOf<Int?>(null) }
    LaunchedEffect(article.id, footer, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            articles = when (footer) {
                ReaderFooter.ARTICLES_TODAY -> readingLog.countArticlesToday()
                ReaderFooter.ARTICLES_THIS_YEAR -> readingLog.countArticlesThisYear()
                ReaderFooter.HIDDEN -> null
            }
        }
    }
    return articles
}

@Composable
internal fun ReaderFooterContent(
    progress: Float?,
    words: Int,
    articlesRead: Int?,
    footer: ReaderFooter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalFeedFlowStrings.current
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .testTag(ReaderModeE2eIds.FOOTER)
            .navigationBarsPadding()
            .height(READER_FOOTER_HEIGHT),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress ?: 0f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.medium),
        ) {
            val percentLeft = progress?.let { "${percentLeft(it)}%" }
            val minutesLeft = progress?.let { minutesLeft(it, words) }
            Text(
                text = when {
                    percentLeft == null -> ""
                    minutesLeft == null -> strings.readerFooterLeft(percentLeft)
                    else -> strings.readerFooterTimeLeft(percentLeft, minutesLeft.toString())
                },
                style = style,
                color = color,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = when {
                    articlesRead == null -> ""
                    footer == ReaderFooter.ARTICLES_THIS_YEAR -> strings.readerFooterThisYear(articlesRead.toString())
                    else -> strings.readerFooterToday(articlesRead.toString())
                },
                style = style,
                color = color,
            )
        }
    }
}

/** Only 0 at the very end. */
internal fun percentLeft(progress: Float): Int = FULL_PERCENT - (progress * FULL_PERCENT).toInt()

/** Null at the end, and for articles that take no time to read. */
internal fun minutesLeft(progress: Float, words: Int): Int? {
    if (progress >= 1f || words < WORDS_PER_MINUTE / 2) return null
    return (words / WORDS_PER_MINUTE.toFloat() * (1 - progress)).roundToInt().coerceAtLeast(1)
}

private const val FULL_PERCENT = 100

/** Joey's default. */
private const val WORDS_PER_MINUTE = 200
private val PROGRESS_INTERVAL = 3.seconds

@Preview
@Composable
private fun ReaderFooterContentPreview() {
    PreviewTheme {
        ReaderFooterContent(
            progress = 0.37f,
            words = 1_400,
            articlesRead = 3,
            footer = ReaderFooter.ARTICLES_TODAY,
            onClick = {},
        )
    }
}

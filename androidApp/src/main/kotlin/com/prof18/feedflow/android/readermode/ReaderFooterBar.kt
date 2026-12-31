package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import com.prof18.feedflow.core.model.ReaderFooterStat
import com.prof18.feedflow.core.model.ReaderGestureSettings
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.core.model.ReaderModeState
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import com.prof18.feedflow.i18n.FeedFlowStrings
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.text.NumberFormat
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

internal val READER_FOOTER_HEIGHT = 40.dp

/** Joey's footer: how much of the article is read, and up to two numbers about reading. */
@Composable
internal fun ReaderFooterBar(
    readerModeState: ReaderModeState,
    settings: ReaderGestureSettings,
    page: ReaderPage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!settings.isFooterVisible || readerModeState !is ReaderModeState.Success) return

    val article = readerModeState.readerModeData
    val words = rememberWordCount(article)
    ReaderFooterContent(
        progress = page.progress,
        words = words,
        stats = rememberFooterStats(article, words, settings),
        onClick = onClick,
        modifier = modifier,
    )

    // The article also gets longer without scrolling, as its images load
    LaunchedEffect(page) {
        while (true) {
            page.updateProgress()
            delay(UPDATE_INTERVAL)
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

/** Keeps up with the time and words of the open article. Others are logged when they are left. */
@Composable
private fun rememberFooterStats(
    article: ReaderModeData,
    words: Int,
    settings: ReaderGestureSettings,
): ImmutableList<FooterStat> {
    val readingLog = koinInject<ReadingLog>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val shown = listOf(settings.footerFirstStat, settings.footerSecondStat).distinct()
    var stats by remember(shown) { mutableStateOf<ImmutableList<FooterStat>>(persistentListOf()) }
    LaunchedEffect(article.id, words, shown, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek.value
                stats = shown.mapNotNull { stat ->
                    readingLog.getFooterStat(stat, words, firstDayOfWeek)?.let { FooterStat(stat, it) }
                }.toImmutableList()
                delay(UPDATE_INTERVAL)
            }
        }
    }
    return stats
}

@Composable
internal fun ReaderFooterContent(
    progress: Float?,
    words: Int,
    stats: ImmutableList<FooterStat>,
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
            horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.medium),
        ) {
            val percentRead = progress?.let { "${percentRead(it)}%" }
            val minutesLeft = progress?.let { minutesLeft(it, words) }
            Text(
                text = when {
                    percentRead == null -> ""
                    minutesLeft == null -> strings.readerFooterRead(percentRead)
                    else -> strings.readerFooterReadTimeLeft(percentRead, minutesLeft.toString())
                },
                style = style,
                color = color,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stats.joinToString(separator = " · ") { it.label(strings) },
                style = style,
                color = color,
                maxLines = 1,
            )
        }
    }
}

private fun FooterStat.label(strings: FeedFlowStrings): String {
    val number = NumberFormat.getIntegerInstance().format(value)
    return when (stat) {
        ReaderFooterStat.ARTICLES_TODAY -> strings.readerFooterToday(number)
        ReaderFooterStat.ARTICLES_THIS_WEEK -> strings.readerFooterThisWeek(number)
        ReaderFooterStat.ARTICLES_THIS_YEAR -> strings.readerFooterThisYear(number)
        ReaderFooterStat.MINUTES_TODAY -> strings.readerFooterMinToday(number)
        ReaderFooterStat.WORDS_TODAY -> strings.readerFooterNumberOfWordsToday(number)
        ReaderFooterStat.NONE -> ""
    }
}

/** Only 100 at the very end. */
internal fun percentRead(progress: Float): Int = (progress * FULL_PERCENT).toInt()

/** Null at the end, and for articles that take no time to read. */
internal fun minutesLeft(progress: Float, words: Int): Int? {
    if (progress >= 1f || words < WORDS_PER_MINUTE / 2) return null
    return (words / WORDS_PER_MINUTE.toFloat() * (1 - progress)).roundToInt().coerceAtLeast(1)
}

private const val FULL_PERCENT = 100

/** Joey's default. */
private const val WORDS_PER_MINUTE = 200
private val UPDATE_INTERVAL = 3.seconds

@Preview
@Composable
private fun ReaderFooterContentPreview() {
    PreviewTheme {
        ReaderFooterContent(
            progress = 0.37f,
            words = 1_400,
            stats = persistentListOf(
                FooterStat(ReaderFooterStat.ARTICLES_TODAY, value = 3),
                FooterStat(ReaderFooterStat.ARTICLES_THIS_YEAR, value = 1_204),
            ),
            onClick = {},
        )
    }
}

internal data class FooterStat(val stat: ReaderFooterStat, val value: Int)

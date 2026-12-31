package com.prof18.feedflow.android.readingstats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.android.ui.preview.PreviewPhone
import com.prof18.feedflow.android.ui.preview.PreviewTablet
import com.prof18.feedflow.android.ui.preview.feedSourcesForPreview
import com.prof18.feedflow.android.ui.style.Spacing
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.PreviewHelper
import com.prof18.feedflow.core.model.FeedSource
import com.prof18.feedflow.i18n.FeedFlowStrings
import com.prof18.feedflow.shared.domain.readingstats.ComparedCount
import com.prof18.feedflow.shared.domain.readingstats.LongestArticle
import com.prof18.feedflow.shared.domain.readingstats.ReadingCount
import com.prof18.feedflow.shared.domain.readingstats.ReadingDay
import com.prof18.feedflow.shared.domain.readingstats.ReadingSource
import com.prof18.feedflow.shared.domain.readingstats.ReadingStats
import com.prof18.feedflow.shared.domain.readingstats.ReadingStatsReport
import com.prof18.feedflow.shared.domain.readingstats.SharedReadingStatus
import com.prof18.feedflow.shared.domain.readingstats.StatsPeriod
import com.prof18.feedflow.shared.domain.readingstats.UnreadFeed
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun ReadingStatsScreenContent(
    stats: ReadingStats?,
    navigateBack: () -> Unit,
    onPeriodSelected: (StatsPeriod) -> Unit,
    onEarlierClick: () -> Unit,
    onLaterClick: () -> Unit,
    onSourceSelected: (ReadingSource) -> Unit,
    onChooseFolderClick: () -> Unit,
    onStopSharingClick: () -> Unit,
    onFeedClick: (FeedSource) -> Unit,
) {
    val strings = LocalFeedFlowStrings.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.readingStatsTitle) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        val report = stats?.report ?: return@Scaffold
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val isWide = maxWidth >= 600.dp
            Column(
                modifier = Modifier
                    .testTag(ReadingStatsE2eIds.CONTENT)
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = if (isWide) 32.dp else Spacing.regular)
                    .padding(bottom = 32.dp)
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    PeriodSelector(report, onPeriodSelected, onEarlierClick, onLaterClick)
                    if (stats.sharedStatus != null) ReadingSourceSelector(stats.source, onSourceSelected)
                }
                if (report.since == null) {
                    Text(
                        text = if (stats.source == ReadingSource.JOEY) {
                            strings.readingStatsEmptyJoey
                        } else {
                            strings.readingStatsEmpty
                        },
                        modifier = Modifier.testTag(ReadingStatsE2eIds.EMPTY),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    ReadingStatsSections(stats, isWide, onFeedClick)
                }
                HorizontalDivider()
                SharedReadingSection(stats.sharedStatus, onChooseFolderClick, onStopSharingClick)
            }
        }
    }
}

@Composable
private fun PeriodSelector(
    report: ReadingStatsReport,
    onPeriodSelected: (StatsPeriod) -> Unit,
    onEarlierClick: () -> Unit,
    onLaterClick: () -> Unit,
) {
    val strings = LocalFeedFlowStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = strings.periodTitle(report),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            IconButton(
                onClick = onEarlierClick,
                modifier = Modifier.testTag(ReadingStatsE2eIds.EARLIER),
                enabled = report.hasEarlier,
            ) {
                Icon(Icons.AutoMirrored.Default.KeyboardArrowLeft, strings.readingStatsEarlier)
            }
            IconButton(
                onClick = onLaterClick,
                modifier = Modifier.testTag(ReadingStatsE2eIds.LATER),
                enabled = report.hasLater,
            ) {
                Icon(Icons.AutoMirrored.Default.KeyboardArrowRight, strings.readingStatsLater)
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            StatsPeriod.entries.forEachIndexed { index, period ->
                SegmentedButton(
                    selected = period == report.period,
                    onClick = { onPeriodSelected(period) },
                    shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size),
                ) {
                    Text(
                        when (period) {
                            StatsPeriod.WEEK -> strings.readingStatsWeek
                            StatsPeriod.MONTH -> strings.readingStatsMonth
                            StatsPeriod.YEAR -> strings.readingStatsYear
                        },
                    )
                }
            }
        }
    }
}

@Suppress("MultipleEmitters")
@Composable
private fun ReadingStatsSections(stats: ReadingStats, isWide: Boolean, onFeedClick: (FeedSource) -> Unit) {
    val strings = LocalFeedFlowStrings.current
    val report = stats.report
    Amount(report)
    SideBySide(
        isWide = isWide,
        firstWeight = 0.4f,
        first = { Streak(report) },
        second = { Columns(report) },
    )
    if (report.period == StatsPeriod.YEAR) ReadingDays(report)

    report.longest?.let { longest ->
        HorizontalDivider()
        SideBySide(
            isWide = isWide,
            first = { Longest(longest) },
            second = { MostInADay(report) },
        )
        HorizontalDivider()
    }
    Habits(report, stats.source, isWide)
    HorizontalDivider()
    if (stats.unreadFeeds.isNotEmpty()) {
        UnreadFeeds(stats.unreadFeeds, onFeedClick)
        HorizontalDivider()
    }
    if (report.sites.isNotEmpty() || report.categories.isNotEmpty()) {
        SideBySide(
            isWide = isWide,
            first = { if (report.sites.isNotEmpty()) Sites(report.sites) },
            second = { if (report.categories.isNotEmpty()) Categories(report.categories) },
        )
    }
    report.since?.let { since ->
        val date = date(since).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        Note(strings.readingStatsSince(date))
    }
}

@Composable
private fun SideBySide(
    isWide: Boolean,
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    firstWeight: Float = 1f,
) {
    if (isWide) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(firstWeight), content = first)
            Column(Modifier.weight(1f), content = second)
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(content = first)
            Column(content = second)
        }
    }
}

@Composable
private fun Amount(report: ReadingStatsReport) {
    val strings = LocalFeedFlowStrings.current
    val books = report.words / WORDS_PER_BOOK.toFloat()
    val articles = strings.articles(report.articles)
    // The same rounding as the number that is shown
    val shownBooks = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(books)
    val title = when (shownBooks) {
        number(0) -> articles
        number(1) -> strings.readingStatsAmount(articles, strings.readingStatsOneBook)
        else -> strings.readingStatsAmount(articles, strings.readingStatsBooks(shownBooks))
    }
    Column {
        SectionTitle(title, Modifier.testTag(ReadingStatsE2eIds.AMOUNT))
        Note(
            strings.readingStatsWords(number(report.words), strings.duration(report.minutes), number(WORDS_PER_BOOK)),
        )
        BookShelf(books, Modifier.padding(top = Spacing.regular))
    }
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.Streak(report: ReadingStatsReport) {
    val strings = LocalFeedFlowStrings.current
    Text(number(report.streak), style = MaterialTheme.typography.displayLarge)
    Text(
        text = if (report.streak == 1) strings.readingStatsOneDayInARow else strings.readingStatsDaysInARow,
        style = MaterialTheme.typography.bodyLarge,
    )
    Note(strings.readingStatsBestStreak(number(report.bestStreak)))
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.Columns(report: ReadingStatsReport) {
    val strings = LocalFeedFlowStrings.current
    val isYear = report.period == StatsPeriod.YEAR
    val title = if (isYear) strings.readingStatsPerMonth else strings.readingStatsPerDay
    val description = remember(report, title) {
        report.bars.withIndex().filter { it.value > 0 }.joinToString(prefix = "$title: ") { (index, value) ->
            val label = if (isYear) {
                Month.of(index + 1).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
            } else {
                date(report.firstDay + index).format("EEEE d")
            }
            "$label $value"
        }
    }
    Note(title)
    ArticleColumns(
        values = report.bars,
        labels = remember(report) { columnLabels(report) },
        current = when {
            report.hasLater -> null
            isYear -> date(report.today).monthValue - 1
            else -> report.today - report.firstDay
        },
        description = description,
        modifier = Modifier.padding(top = Spacing.small),
    )
}

@Composable
private fun ReadingDays(report: ReadingStatsReport) {
    val strings = LocalFeedFlowStrings.current
    var selected by remember(report) { mutableStateOf<Int?>(null) }
    val title = if (report.readingDays == 1) {
        strings.readingStatsOneReadingDay
    } else {
        strings.readingStatsReadingDays(number(report.readingDays))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Column {
            SectionTitle(title)
            Note(
                selected?.let { index ->
                    val day = report.days[index]
                    strings.readingStatsDayDetails(
                        date(report.firstDay + index).format("EEE d MMM"),
                        strings.duration(day.minutes),
                        strings.articles(day.articles),
                    )
                } ?: strings.readingStatsTapDay,
            )
        }
        HeatMap(
            report = report,
            monthLabels = remember { monthLabels() },
            selected = selected,
            onSelect = { selected = it },
            description = title,
            modifier = Modifier.testTag(ReadingStatsE2eIds.HEAT_MAP),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Note(strings.readingStatsNoReading)
            HeatMapLegend(Modifier.size(width = 76.dp, height = 12.dp))
            Note(strings.readingStatsHourOrMore)
        }
    }
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.Longest(longest: LongestArticle) {
    val strings = LocalFeedFlowStrings.current
    Note(strings.readingStatsLongest)
    Text(strings.readingStatsWordCount(number(longest.words)), style = MaterialTheme.typography.headlineMedium)
    Text(
        text = longest.title,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.MostInADay(report: ReadingStatsReport) {
    val strings = LocalFeedFlowStrings.current
    val index = report.bestDay ?: return
    val day = report.days[index]
    Note(strings.readingStatsMostInADay)
    Text(strings.articles(day.articles), style = MaterialTheme.typography.headlineMedium)
    Text(date(report.firstDay + index).format("EEEE d MMMM"), style = MaterialTheme.typography.bodyLarge)
    Note(strings.duration(day.minutes))
}

/** What is done with articles, and how fast they are read. */
@Composable
private fun Habits(report: ReadingStatsReport, source: ReadingSource, isWide: Boolean) {
    val strings = LocalFeedFlowStrings.current
    val habits = buildList {
        // Only FeedFlow counts the first two, so in Joey there is nothing for the links to be other than
        val isJoey = source == ReadingSource.JOEY
        if (!isJoey) {
            add(Habit(strings.readingStatsSaved, report.saves.count, strings.perArticle(report.saves)))
            add(Habit(strings.readingStatsHackerNews, report.hackerNews.count, strings.perArticle(report.hackerNews)))
        }
        val links = if (isJoey) strings.readingStatsLinksOpened else strings.readingStatsOtherLinks
        add(Habit(links, report.links.count, strings.perArticle(report.links)))
        report.wordsPerMinute?.let { add(Habit(strings.readingStatsSpeed, it, strings.readingStatsWordsPerMinute)) }
    }
    val columns = if (isWide) habits.size else 2
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        habits.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.regular)) {
                row.forEach { habit ->
                    Column(Modifier.weight(1f)) {
                        Note(habit.name)
                        Text(number(habit.count), style = MaterialTheme.typography.headlineMedium)
                        habit.note?.let { Note(it) }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private class Habit(val name: String, val count: Int, val note: String?)

/** The way around that has no numbers below one: "1 for every 10 articles", but "2.5 per article". */
private fun FeedFlowStrings.perArticle(compared: ComparedCount): String? {
    if (compared.count == 0 || compared.articles == 0) return null
    val articlesPerCount = rate(compared.articles, compared.count)
    // Also what is only rounded to one
    return if (compared.count >= compared.articles || articlesPerCount == number(1)) {
        readingStatsPerArticle(rate(compared.count, compared.articles))
    } else {
        readingStatsOnePerArticles(articlesPerCount)
    }
}

private fun rate(first: Int, second: Int): String =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(first / second.toDouble())

/** Whether to keep a feed is up to the reader, so a tap leads to where it can be deleted. */
@Composable
private fun UnreadFeeds(feeds: ImmutableList<UnreadFeed>, onFeedClick: (FeedSource) -> Unit) {
    val strings = LocalFeedFlowStrings.current
    var showAll by remember(feeds) { mutableStateOf(false) }
    Column(Modifier.testTag(ReadingStatsE2eIds.UNREAD_FEEDS)) {
        SectionTitle(strings.readingStatsUnreadFeeds)
        Note(strings.readingStatsUnreadFeedsNote)
        feeds.take(if (showAll) feeds.size else UNREAD_FEEDS).forEach { unread ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onFeedClick(unread.feed) }
                    .padding(vertical = 12.dp),
            ) {
                Text(
                    text = unread.feed.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(strings.articles(unread.articles), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!showAll && feeds.size > UNREAD_FEEDS) {
            TextButton(onClick = { showAll = true }) {
                Text(strings.readingStatsUnreadFeedsAll(number(feeds.size)))
            }
        }
    }
}

@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.Sites(sites: ImmutableList<ReadingCount>) {
    val strings = LocalFeedFlowStrings.current
    SectionTitle(strings.readingStatsTopSite(sites.first().name))
    Note(strings.readingStatsSitesNote)
    sites.forEach { site ->
        Row(Modifier.padding(top = Spacing.regular, bottom = Spacing.xsmall)) {
            Text(
                text = site.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(number(site.count), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ShareBar(part = site.count / sites.first().count.toFloat(), isTop = site == sites.first())
    }
}

/** The more articles a category has, the larger it is. */
@Suppress("UnusedReceiverParameter")
@Composable
private fun ColumnScope.Categories(categories: ImmutableList<ReadingCount>) {
    val strings = LocalFeedFlowStrings.current
    val style = MaterialTheme.typography.bodyLarge
    SectionTitle(strings.readingStatsCategories)
    Note(strings.readingStatsCategoriesNote)
    FlowRow(
        modifier = Modifier.padding(top = Spacing.regular),
        horizontalArrangement = Arrangement.spacedBy(Spacing.regular),
        verticalArrangement = Arrangement.spacedBy(Spacing.xsmall),
    ) {
        categories.forEach { category ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xsmall)) {
                val scale = 1 + category.count / categories.first().count.toFloat() / 2
                Text(
                    text = category.name,
                    modifier = Modifier.alignByBaseline(),
                    style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
                )
                Note(number(category.count), Modifier.alignByBaseline())
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun FeedFlowStrings.periodTitle(report: ReadingStatsReport): String = when (report.period) {
    StatsPeriod.WEEK if !report.hasLater -> readingStatsThisWeek
    StatsPeriod.WEEK -> readingStatsDateRange(
        date(report.firstDay).format("d MMM"),
        date(report.firstDay + report.days.size - 1).format("d MMM"),
    )
    StatsPeriod.MONTH -> date(report.firstDay).format("LLLL y")
    StatsPeriod.YEAR -> readingStatsYearTitle(date(report.firstDay).format("y"))
}

private fun FeedFlowStrings.articles(count: Int): String =
    if (count == 1) readingStatsOneArticle else readingStatsArticles(number(count))

@Suppress("MagicNumber")
private fun FeedFlowStrings.duration(minutes: Int): String =
    if (minutes < 60) {
        readingStatsMinutes(number(minutes))
    } else {
        readingStatsHours(number(minutes / 60), number(minutes % 60))
    }

@Suppress("MagicNumber")
private fun columnLabels(report: ReadingStatsReport): ImmutableList<String> = when (report.period) {
    StatsPeriod.WEEK -> report.bars.indices.map { date(report.firstDay + it).format("EEE") }.toImmutableList()
    StatsPeriod.MONTH -> report.bars.indices.map { index ->
        val day = index + 1
        if (day == 1 || (day % 5 == 0 && day <= 30)) number(day) else ""
    }.toImmutableList()
    StatsPeriod.YEAR -> monthLabels()
}

private fun monthLabels(): ImmutableList<String> =
    Month.entries.map { it.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()) }.toImmutableList()

private fun number(number: Int): String = NumberFormat.getIntegerInstance().format(number)

private fun date(day: Int): LocalDate = LocalDate.ofEpochDay(day.toLong())

private fun LocalDate.format(pattern: String): String =
    format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

private const val WORDS_PER_BOOK = 90_000
private const val UNREAD_FEEDS = 5

@PreviewPhone
@PreviewTablet
@Composable
private fun ReadingStatsScreenPreview() {
    PreviewHelper {
        Box {
            ReadingStatsScreenContent(
                stats = previewReadingStats,
                navigateBack = {},
                onPeriodSelected = {},
                onEarlierClick = {},
                onLaterClick = {},
                onSourceSelected = {},
                onChooseFolderClick = {},
                onStopSharingClick = {},
                onFeedClick = {},
            )
        }
    }
}

internal val previewReadingStats: ReadingStats
    get() = ReadingStats(
        report = previewReadingStatsReport,
        source = ReadingSource.ALL,
        sharedStatus = SharedReadingStatus(
            folder = "Sync/cross-devices/db",
            isAvailable = true,
            files = listOf("feedflow-phone-1a2b3c.json", "joey-tablet.json"),
        ),
        unreadFeeds = feedSourcesForPreview.mapIndexed { index, feed ->
            UnreadFeed(feed, articles = 120 - 30 * index)
        }.toImmutableList(),
    )

@Suppress("MagicNumber")
internal val previewReadingStatsReport: ReadingStatsReport = run {
    val firstDay = LocalDate.of(2026, 1, 1)
    val today = LocalDate.of(2026, 12, 30)
    val days = List(365) { index ->
        val isRead = index * 7 % 11 > 3 && index < today.dayOfYear
        ReadingDay(minutes = if (isRead) index * 13 % 70 + 1 else 0, articles = if (isRead) index % 4 else 0)
    }
    val bars = days.withIndex().groupBy({ firstDay.plusDays(it.index.toLong()).monthValue }, { it.value.articles })
    ReadingStatsReport(
        period = StatsPeriod.YEAR,
        firstDay = firstDay.toEpochDay().toInt(),
        today = today.toEpochDay().toInt(),
        firstDayOfWeek = 1,
        hasEarlier = false,
        hasLater = false,
        since = firstDay.toEpochDay().toInt(),
        articles = days.sumOf { it.articles },
        words = 1_199_492,
        minutes = days.sumOf { it.minutes },
        bars = bars.values.map { it.sum() }.toImmutableList(),
        days = days.toImmutableList(),
        readingDays = days.count { it.minutes > 0 },
        streak = 9,
        bestStreak = 12,
        longest = LongestArticle("Small boats, long nights", 5_260),
        bestDay = 347,
        sites = persistentListOf(
            ReadingCount("tideline.example", 121),
            ReadingCount("slowsignal.example", 89),
            ReadingCount("commonplace.example", 51),
        ),
        categories = persistentListOf(
            ReadingCount("Technology", 140),
            ReadingCount("Science", 80),
            ReadingCount("Long reads", 41),
        ),
        links = ComparedCount(count = 870, articles = 348),
        hackerNews = ComparedCount(count = 116, articles = 348),
        saves = ComparedCount(count = 35, articles = 348),
        wordsPerMinute = 144,
    )
}

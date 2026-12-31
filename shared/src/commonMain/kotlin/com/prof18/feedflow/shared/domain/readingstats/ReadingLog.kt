package com.prof18.feedflow.shared.domain.readingstats

import app.cash.sqldelight.db.SqlDriver
import co.touchlab.kermit.Logger
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.FeedSource
import com.prof18.feedflow.core.model.ReaderFooterStat
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.database.DatabaseHelper
import com.prof18.feedflow.readinglog.db.Article_event
import com.prof18.feedflow.readinglog.db.ReadingLogDB
import com.prof18.feedflow.readinglog.db.Reading_session
import io.ktor.http.parseUrl
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * What was read and when. It only leaves the app as a file in the [SharedReadingFolder], if one was chosen.
 * Writes run in the background, in order; a failed write is logged and never disturbs reading.
 */
class ReadingLog internal constructor(
    driver: SqlDriver,
    /** Must run one task at a time, so tasks take the lock in the order they were started. */
    private val dispatcher: CoroutineDispatcher,
    private val databaseHelper: DatabaseHelper,
    private val sharedLogs: SharedReadingLogs,
    private val clock: Clock,
    private val logger: Logger,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) {
    private val queries = ReadingLogDB(driver).readingLogQueries

    // Held while a session is saved, so the next report includes it
    private val mutex = Mutex()

    // Outlives the reader, which is gone by the time its last session is saved
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    // Only used on the main thread, like the session itself
    private var openSession: ReadingSession? = null

    fun startSession(article: ReaderModeData, viewport: ReadingViewport) = ReadingSession(
        article = article,
        startedAt = clock.now().toEpochMilliseconds(),
        start = timeSource.markNow(),
        viewport = viewport,
        save = { session -> save { write(session) } },
        onFinish = { session -> if (openSession === session) openSession = null },
    ).also { openSession = it }

    /** Saves the visit that is going on right away, so that stats asked for next include it. */
    fun finishOpenSession() {
        openSession?.finish()
    }

    /** @param source only makes a difference with a shared folder */
    internal suspend fun getStats(
        source: ReadingSource,
        period: StatsPeriod,
        offset: Int,
        firstDayOfWeek: Int,
        timeZone: TimeZone = timeZone(),
    ): ReadingStats = withContext(dispatcher) {
        val others = sharedLogs.readOthers()
        val usedSource = if (others.status == null) ReadingSource.FEEDFLOW else source
        val histories = listOf(getHistory(device = null)) + others.histories
        val report = createReadingStatsReport(
            log = histories.combine(usedSource),
            period = period,
            offset = offset,
            firstDayOfWeek = firstDayOfWeek,
            now = clock.now(),
            timeZone = timeZone,
        )
        ReadingStats(
            report = report,
            source = usedSource,
            sharedStatus = others.status,
            // They are FeedFlow's, so Joey has nothing to say about them
            unreadFeeds = if (usedSource == ReadingSource.JOEY) persistentListOf() else getUnreadFeeds(histories),
        )
    }

    /** The feeds of which nothing was ever read, saved or followed a link from, those with the most articles first. */
    private suspend fun getUnreadFeeds(histories: List<ReadingHistory>): ImmutableList<UnreadFeed> {
        val feedFlow = histories.filter { it.app == ReadingHistory.APP_FEEDFLOW }
        val usedTitles = feedFlow.flatMap { log -> log.sessions.map { it.feed } + log.events.map { it.feed } }.toSet()
        // The log only has the title, which changes when a feed is renamed
        val articleIds = feedFlow.flatMap { log ->
            log.sessions.mapNotNull { it.articleId } + log.events.mapNotNull { it.articleId }
        }
        val usedIds = databaseHelper.getFeedSourceIdsOfItems(articleIds.distinct())
        val articles = databaseHelper.countFeedItemsByFeedSource()
        return databaseHelper.getFeedSources()
            .filter { it.id !in usedIds && it.title !in usedTitles }
            .mapNotNull { feed -> articles[feed.id]?.let { UnreadFeed(feed, articles = it) } }
            .sortedByDescending { it.articles }
            .toImmutableList()
    }

    /** Also runs after every session. */
    internal suspend fun writeToSharedFolder() = sharedLogs.write(::getHistory)

    private suspend fun getHistory(device: String?): ReadingHistory = withContext(dispatcher) {
        mutex.withLock {
            ReadingHistory(
                version = ReadingHistory.VERSION,
                exportedAt = clock.now().toEpochMilliseconds(),
                app = ReadingHistory.APP_FEEDFLOW,
                device = device,
                sessions = queries.selectAllSessions().executeAsList().map { it.toLoggedSession() },
                events = queries.selectAllEvents().executeAsList().map { it.toLoggedEvent() },
            )
        }
    }

    /**
     * A number for the reader's footer. Minutes and words include the visit that is still going on.
     *
     * @param articleWords the length of the open article
     * @param firstDayOfWeek 1 for Monday to 7 for Sunday
     */
    suspend fun getFooterStat(stat: ReaderFooterStat, articleWords: Int, firstDayOfWeek: Int): Int? = when (stat) {
        ReaderFooterStat.ARTICLES_TODAY -> countArticlesSince { today -> today }
        ReaderFooterStat.ARTICLES_THIS_WEEK -> countArticlesSince { today ->
            val daysIntoWeek = (today.dayOfWeek.isoDayNumber - firstDayOfWeek + DAYS_IN_WEEK) % DAYS_IN_WEEK
            today.minus(daysIntoWeek, DateTimeUnit.DAY)
        }
        ReaderFooterStat.ARTICLES_THIS_YEAR -> countArticlesSince { today -> LocalDate(today.year, 1, 1) }
        ReaderFooterStat.MINUTES_TODAY -> {
            val savedMs = sumToday { since -> queries.sumActiveMsSince(since).executeAsOne() }
            ((savedMs + (openSession?.activeMs ?: 0)) / MINUTE_MS).toInt()
        }
        ReaderFooterStat.WORDS_TODAY -> {
            val savedWords = sumToday { since -> queries.sumWordsReadSince(since).executeAsOne() }
            savedWords.toInt() + (openSession?.wordsRead(articleWords) ?: 0)
        }
        ReaderFooterStat.NONE -> null
    }

    suspend fun countArticleWords(article: ReaderModeData): Int =
        withContext(dispatcher) { countWords(article.content) }

    private suspend fun countArticlesSince(firstDay: (today: LocalDate) -> LocalDate): Int =
        sumSince(firstDay) { since -> queries.countEventsSince(LoggedEvent.READ, since).executeAsOne() }.toInt()

    private suspend fun sumToday(query: (since: Long) -> Long): Long = sumSince({ today -> today }, query)

    private suspend fun sumSince(
        firstDay: (today: LocalDate) -> LocalDate,
        query: (since: Long) -> Long,
    ): Long = withContext(dispatcher) {
        val since = firstDay(clock.now().toLocalDateTime(timeZone()).date).atStartOfDayIn(timeZone())
        mutex.withLock { query(since.toEpochMilliseconds()) }
    }

    /** For every page opened from the reader. */
    fun addLink(article: ReaderModeData, link: String) {
        val now = clock.now().toEpochMilliseconds()
        save {
            insertEvent(
                article = article,
                type = if (link.siteName() == HACKER_NEWS) LoggedEvent.HN_COMMENTS else LoggedEvent.LINK,
                happenedAt = now,
                progress = null,
                category = databaseHelper.getFeedItemCategory(article.id.id),
                words = countWords(article.content),
            )
        }
    }

    /** For an article that was saved to Wallabag, from the reader or anywhere else. Only its first save counts. */
    fun addSave(id: FeedItemId) {
        val now = clock.now().toEpochMilliseconds()
        save {
            val article = databaseHelper.getFeedItemUrlInfo(id.id) ?: return@save
            queries.insertEvent(
                type = LoggedEvent.SAVE,
                happened_at = now,
                progress = null,
                article_id = article.id,
                url = article.url,
                title = article.title,
                domain = article.url.siteName(),
                feed = article.feedSourceTitle,
                tags = databaseHelper.getFeedItemCategory(article.id),
                words = 0,
            )
        }
    }

    private fun save(write: suspend () -> Unit) {
        scope.launch {
            @Suppress("TooGenericExceptionCaught")
            try {
                mutex.withLock { write() }
            } catch (e: Exception) {
                logger.e(e) { "Couldn't save to the reading log" }
            }
            writeToSharedFolder()
        }
    }

    private suspend fun write(session: FinishedReadingSession) {
        val article = session.article
        val tracker = session.tracker
        val id = article.id.id
        val words = countWords(article.content)
        val domain = article.url.siteName()
        val category = databaseHelper.getFeedItemCategory(id)

        queries.transaction {
            queries.insertSession(
                started_at = session.startedAt,
                active_ms = tracker.activeMs,
                words_read = tracker.wordsRead(words).toLong(),
                start_progress = tracker.startProgress,
                end_progress = tracker.progress,
                article_id = id,
                url = article.url,
                title = article.title,
                domain = domain,
                feed = article.siteName,
                tags = category,
                words = words.toLong(),
            )

            // The position alone isn't enough: all of a short article can be on the screen right away
            val isRead = words > 0 && tracker.maxProgress >= READ_PROGRESS &&
                queries.countWordsRead(id).executeAsOne() >= words * READ_WORDS
            if (isRead && !queries.hasEvent(id, LoggedEvent.READ).executeAsOne()) {
                insertEvent(
                    article = article,
                    type = LoggedEvent.READ,
                    happenedAt = clock.now().toEpochMilliseconds(),
                    progress = tracker.maxProgress,
                    category = category,
                    words = words,
                )
            }
        }
    }

    private fun insertEvent(
        article: ReaderModeData,
        type: String,
        happenedAt: Long,
        progress: Double?,
        category: String?,
        words: Int,
    ) {
        queries.insertEvent(
            type = type,
            happened_at = happenedAt,
            progress = progress,
            article_id = article.id.id,
            url = article.url,
            title = article.title,
            domain = article.url.siteName(),
            feed = article.siteName,
            tags = category,
            words = words.toLong(),
        )
    }

    private fun String.siteName(): String? = parseUrl(this)?.host?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

    private companion object {
        /** An article counts as read when its end was reached and at least half of its words were read. */
        const val READ_PROGRESS = 0.85
        const val READ_WORDS = 0.5

        const val DAYS_IN_WEEK = 7
        const val MINUTE_MS = 60_000L
        const val HACKER_NEWS = "news.ycombinator.com"
    }
}

/** Everything the stats page shows. */
data class ReadingStats(
    val report: ReadingStatsReport,
    val source: ReadingSource,
    /** Null if there is no shared folder. */
    val sharedStatus: SharedReadingStatus?,
    /** Feeds that have articles, but of which nothing was read since the log started. */
    val unreadFeeds: ImmutableList<UnreadFeed>,
)

data class UnreadFeed(val feed: FeedSource, val articles: Int)

private fun Reading_session.toLoggedSession() = LoggedSession(
    startedAt = started_at,
    activeMs = active_ms,
    wordsRead = words_read,
    startProgress = start_progress,
    endProgress = end_progress,
    articleId = article_id,
    url = url,
    title = title,
    domain = domain,
    feed = feed,
    tags = tags,
    words = words,
)

private fun Article_event.toLoggedEvent() = LoggedEvent(
    type = type,
    happenedAt = happened_at,
    progress = progress,
    articleId = article_id,
    url = url,
    title = title,
    domain = domain,
    feed = feed,
    tags = tags,
    words = words,
)

package com.prof18.feedflow.shared.domain.readingstats

import app.cash.sqldelight.db.SqlDriver
import co.touchlab.kermit.Logger
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.database.DatabaseHelper
import com.prof18.feedflow.readinglog.db.Article_event
import com.prof18.feedflow.readinglog.db.ReadingLogDB
import com.prof18.feedflow.readinglog.db.Reading_session
import io.ktor.http.parseUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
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

    fun startSession(article: ReaderModeData, viewport: ReadingViewport) = ReadingSession(
        article = article,
        startedAt = clock.now().toEpochMilliseconds(),
        start = timeSource.markNow(),
        viewport = viewport,
        save = ::save,
    )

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
        val report = createReadingStatsReport(
            log = (listOf(getHistory(device = null)) + others.histories).combine(usedSource),
            period = period,
            offset = offset,
            firstDayOfWeek = firstDayOfWeek,
            now = clock.now(),
            timeZone = timeZone,
        )
        ReadingStats(report, usedSource, others.status)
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

    suspend fun countArticlesToday(): Int = countArticlesSince { today -> today }

    suspend fun countArticlesThisYear(): Int = countArticlesSince { today -> LocalDate(today.year, 1, 1) }

    suspend fun countArticleWords(article: ReaderModeData): Int =
        withContext(dispatcher) { countWords(article.content) }

    private suspend fun countArticlesSince(firstDay: (today: LocalDate) -> LocalDate): Int = withContext(dispatcher) {
        val since = firstDay(clock.now().toLocalDateTime(timeZone()).date).atStartOfDayIn(timeZone())
        mutex.withLock {
            queries.countEventsSince(LoggedEvent.READ, since.toEpochMilliseconds()).executeAsOne().toInt()
        }
    }

    private fun save(session: FinishedReadingSession) {
        scope.launch {
            @Suppress("TooGenericExceptionCaught")
            try {
                mutex.withLock { write(session) }
            } catch (e: Exception) {
                logger.e(e) { "Couldn't save a reading session" }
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
                queries.insertEvent(
                    type = LoggedEvent.READ,
                    happened_at = clock.now().toEpochMilliseconds(),
                    progress = tracker.maxProgress,
                    article_id = id,
                    url = article.url,
                    title = article.title,
                    domain = domain,
                    feed = article.siteName,
                    tags = category,
                    words = words.toLong(),
                )
            }
        }
    }

    private fun String.siteName(): String? = parseUrl(this)?.host?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

    private companion object {
        /** An article counts as read when its end was reached and at least half of its words were read. */
        const val READ_PROGRESS = 0.85
        const val READ_WORDS = 0.5
    }
}

/** Everything the stats page shows. */
data class ReadingStats(
    val report: ReadingStatsReport,
    val source: ReadingSource,
    /** Null if there is no shared folder. */
    val sharedStatus: SharedReadingStatus?,
)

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

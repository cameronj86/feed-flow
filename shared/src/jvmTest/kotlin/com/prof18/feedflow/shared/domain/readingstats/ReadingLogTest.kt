package com.prof18.feedflow.shared.domain.readingstats

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderFooterStat
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.database.DatabaseHelper
import com.prof18.feedflow.readinglog.db.ReadingLogDB
import com.prof18.feedflow.readinglog.db.Reading_session
import com.prof18.feedflow.shared.presentation.ReadingStatsViewModel
import com.prof18.feedflow.shared.test.KoinTestBase
import com.prof18.feedflow.shared.test.TestDispatcherProvider.testDispatcher
import com.prof18.feedflow.shared.test.generators.FeedItemGenerator
import com.prof18.feedflow.shared.test.generators.FeedSourceGenerator
import com.prof18.feedflow.shared.test.testLogger
import com.prof18.feedflow.shared.test.toParsedFeedSource
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.test.inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource

class ReadingLogTest : KoinTestBase() {

    private val databaseHelper: DatabaseHelper by inject()
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ReadingLogDB.Schema.create(it) }
    private val folder = FakeSharedReadingFolder()
    private val timeSource = TestTimeSource()
    private var now: Instant = at("2026-12-30T12:00")

    private val readingLog by lazy { createLog(driver, folder) }

    private fun createLog(driver: SqlDriver, folder: SharedReadingFolder) = ReadingLog(
        driver = driver,
        dispatcher = testDispatcher,
        databaseHelper = databaseHelper,
        sharedLogs = SharedReadingLogs(folder, testLogger),
        clock = object : Clock {
            override fun now() = this@ReadingLogTest.now
        },
        logger = testLogger,
        timeSource = timeSource,
        timeZone = { TimeZone.of(ZONE) },
    )

    @Test
    fun `a read article is logged with its details`() = runTest(testDispatcher) {
        read(article("a", words = 400), minutes = 2)

        val session = sessions().single()
        assertEquals(400, session.words)
        assertEquals(400, session.words_read)
        assertEquals(120_000, session.active_ms)
        assertEquals("https://www.example.com/a", session.url)
        assertEquals("example.com", session.domain)
        assertEquals("Example feed", session.feed)

        val report = report(StatsPeriod.WEEK)
        assertEquals(1, report.articles)
        assertEquals(400, report.words)
        assertEquals(2, report.minutes)
        assertEquals(LongestArticle("Article a", 400), report.longest)
        assertEquals(listOf(ReadingCount("example.com", 1)), report.sites)
    }

    @Test
    fun `a mis-tap is not logged`() = runTest(testDispatcher) {
        val session = readingLog.startSession(article("a", words = 10), WHOLE)
        timeSource += 4.seconds
        session.finish()

        assertTrue(sessions().isEmpty())
        assertNull(report(StatsPeriod.WEEK).since)
    }

    @Test
    fun `an article finished in two visits counts once, and rereading doesn't add another`() =
        runTest(testDispatcher) {
            val article = article("a", words = 1_000)
            read(article, minutes = 2, viewport = ReadingViewport(0.0, 0.45))
            assertEquals(0, report(StatsPeriod.WEEK).articles)

            read(article, minutes = 2, viewport = ReadingViewport(0.45, 0.9))
            assertEquals(1, report(StatsPeriod.WEEK).articles)

            read(article, minutes = 2)
            assertEquals(1, report(StatsPeriod.WEEK).articles)
            assertEquals(6, report(StatsPeriod.WEEK).minutes)
        }

    @Test
    fun `reaching the end without reading doesn't finish an article`() = runTest(testDispatcher) {
        val session = readingLog.startSession(article("a", words = 5_000), WHOLE)
        timeSource += 10.seconds
        session.finish()

        assertEquals(0, report(StatsPeriod.WEEK).articles)
        assertEquals(1, sessions().size)
    }

    @Test
    fun `an article read at a normal pace with page turns is finished`() = runTest(testDispatcher) {
        // From slow to a fast reader, from less than a page to many
        listOf(150, 250, 450).forEach { wordsPerMinute ->
            listOf(80, 300, 1_000, 6_000).forEach { words ->
                val id = "$wordsPerMinute-$words"
                turnPagesThrough(article(id, words), wordsPerMinute, wordsPerPage = 250)
                assertEquals(1, events(id), "$words words at $wordsPerMinute a minute")
            }
        }
    }

    @Test
    fun `staying on the last page keeps counting, and the article is finished only when it is left`() =
        runTest(testDispatcher) {
            val session = readingLog.startSession(article("a", words = 500), ReadingViewport(0.0, 0.5))
            timeSource += 1.minutes
            session.onViewport(ReadingViewport(0.5, 1.0))
            timeSource += 2.minutes
            assertEquals(0, events("a"))
            assertEquals(3, footerStat(ReaderFooterStat.MINUTES_TODAY))

            session.finish()
            assertEquals(1, events("a"))
            assertEquals(180_000, sessions().single().active_ms)
        }

    @Test
    fun `opening the stats saves the visit so far, once`() = runTest(testDispatcher) {
        val session = readingLog.startSession(article("a", words = 400), WHOLE)
        timeSource += 2.minutes
        readingLog.finishOpenSession()
        assertEquals(2, report(StatsPeriod.WEEK).minutes)
        assertEquals(1, events("a"))

        timeSource += 1.minutes
        readingLog.finishOpenSession()
        session.finish()
        assertEquals(2, report(StatsPeriod.WEEK).minutes)
        assertEquals(1, sessions().size)
    }

    /** As the reader reports it: a page turn scrolls 95% of the page, and the position is polled. */
    private fun turnPagesThrough(article: ReaderModeData, wordsPerMinute: Int, wordsPerPage: Int) {
        val words = countWords(article.content).toDouble()
        val page = minOf(1.0, wordsPerPage / words)
        val session = readingLog.startSession(article, ReadingViewport(0.0, page))
        var top = 0.0
        var readUntil = 0.0
        while (true) {
            // Only what wasn't on the last page is read
            val seconds = (top + page - readUntil) * words / wordsPerMinute * 60
            repeat(times = (seconds * 2).toInt()) {
                timeSource += 500.milliseconds
                session.onViewport(ReadingViewport(top, top + page))
            }
            readUntil = top + page
            if (readUntil >= 0.999) break
            top = minOf(top + page * 0.95, 1 - page)
            session.onViewport(ReadingViewport(top, top + page))
        }
        session.finish()
    }

    private fun events(articleId: String): Int =
        ReadingLogDB(driver).readingLogQueries.selectAllEvents().executeAsList().count {
            it.article_id == articleId && it.type == LoggedEvent.READ
        }

    @Test
    fun `the streak survives until the end of the next day`() = runTest(testDispatcher) {
        listOf("2026-12-20", "2026-12-21", "2026-12-22", "2026-12-28", "2026-12-29").forEach { day ->
            now = at("${day}T23:30")
            read(article(day, words = 100), minutes = 1)
        }

        now = at("2026-12-30T08:00")
        assertEquals(2, report(StatsPeriod.WEEK).streak)
        assertEquals(3, report(StatsPeriod.WEEK).bestStreak)

        now = at("2026-12-31T08:00")
        assertEquals(0, report(StatsPeriod.WEEK).streak)
    }

    @Test
    fun `periods start on the right day and split the articles`() = runTest(testDispatcher) {
        now = at("2026-02-28T10:00")
        read(article("feb", words = 100), minutes = 1)
        now = at("2026-12-30T10:00") // a Wednesday
        read(article("dec", words = 100), minutes = 1)

        val week = report(StatsPeriod.WEEK)
        assertEquals(listOf(0, 0, 1, 0, 0, 0, 0), week.bars)
        assertTrue(week.hasEarlier)
        assertFalse(week.hasLater)
        assertEquals(listOf(0, 0, 0, 1, 0, 0, 0), report(StatsPeriod.WEEK, firstDayOfWeek = 7).bars)

        val year = report(StatsPeriod.YEAR)
        assertEquals(listOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1), year.bars)
        assertEquals(365, year.days.size)
        assertEquals(2, year.readingDays)
        assertFalse(year.hasEarlier)

        val february = report(StatsPeriod.MONTH, offset = -10)
        assertEquals(28, february.bars.size)
        assertEquals(27, february.bestDay)
        assertTrue(february.hasLater)
    }

    @Test
    fun `the footer counts articles finished today, this week and this year`() = runTest(testDispatcher) {
        listOf(
            "2025-12-31T23:30",
            "2026-01-01T00:30",
            "2026-12-27T12:00", // a Sunday
            "2026-12-29T23:30",
            "2026-12-30T00:30",
        ).forEach { time ->
            now = at(time)
            read(article(time, words = 100), minutes = 1)
        }

        assertEquals(1, footerStat(ReaderFooterStat.ARTICLES_TODAY))
        assertEquals(2, footerStat(ReaderFooterStat.ARTICLES_THIS_WEEK))
        assertEquals(3, footerStat(ReaderFooterStat.ARTICLES_THIS_WEEK, firstDayOfWeek = 7))
        assertEquals(4, footerStat(ReaderFooterStat.ARTICLES_THIS_YEAR))
        assertNull(footerStat(ReaderFooterStat.NONE))
    }

    @Test
    fun `the footer's minutes and words include the open article`() = runTest(testDispatcher) {
        now = at("2026-12-29T12:00")
        read(article("yesterday", words = 1_000), minutes = 5)
        now = at("2026-12-30T12:00")
        read(article("a", words = 400), minutes = 2)
        assertEquals(2, footerStat(ReaderFooterStat.MINUTES_TODAY))
        assertEquals(400, footerStat(ReaderFooterStat.WORDS_TODAY))

        val session = readingLog.startSession(article("b", words = 1_000), WHOLE)
        timeSource += 1.minutes
        repeat(times = 2) {
            assertEquals(3, footerStat(ReaderFooterStat.MINUTES_TODAY, articleWords = 1_000))
            assertEquals(1_000, footerStat(ReaderFooterStat.WORDS_TODAY, articleWords = 1_000))
        }

        // The same numbers once it is logged
        session.finish()
        assertEquals(3, footerStat(ReaderFooterStat.MINUTES_TODAY))
        assertEquals(1_000, footerStat(ReaderFooterStat.WORDS_TODAY))
    }

    @Test
    fun `the view model moves between periods but never into the future`() = runTest(testDispatcher) {
        now = at("2026-12-30T10:00")
        read(article("a", words = 100), minutes = 1)
        val viewModel = viewModel()

        viewModel.refresh()
        assertEquals(1, assertNotNull(viewModel.stats.value).report.articles)

        viewModel.showEarlier()
        assertEquals(0, viewModel.stats.value?.report?.articles)
        viewModel.showLater()
        viewModel.showLater()
        assertEquals(1, viewModel.stats.value?.report?.articles)

        viewModel.selectPeriod(StatsPeriod.YEAR)
        assertEquals(12, viewModel.stats.value?.report?.bars?.size)
    }

    @Test
    fun `without a shared folder the source is ignored and nothing is written`() = runTest(testDispatcher) {
        read(article("a", words = 100), minutes = 1)

        val stats = readingLog.getStats(ReadingSource.JOEY, StatsPeriod.WEEK, offset = 0, firstDayOfWeek = 1)
        assertEquals(1, stats.report.articles)
        assertEquals(ReadingSource.FEEDFLOW, stats.source)
        assertNull(stats.sharedStatus)
        assertTrue(folder.files.isEmpty())
    }

    @Test
    fun `choosing a folder writes the history so far, and every session updates it`() = runTest(testDispatcher) {
        read(article("a", words = 100), minutes = 1)
        val viewModel = viewModel()
        viewModel.chooseFolder("Sync/db")

        val file = folder.files.getValue(FakeSharedReadingFolder.OWN_FILE)
        val history = ReadingHistory.fromJson(file)
        assertEquals("feedflow", history.app)
        assertEquals("Tablet", history.device)
        assertEquals("https://www.example.com/a", history.sessions.single().url)
        assertEquals(LoggedEvent.READ, history.events.single().type)

        read(article("b", words = 100), minutes = 1)
        assertEquals(2, ReadingHistory.fromJson(folder.files.getValue(FakeSharedReadingFolder.OWN_FILE)).sessions.size)

        // Its own file isn't counted again
        viewModel.refresh()
        assertEquals(2, viewModel.stats.value?.report?.minutes)
        assertEquals(emptyList(), viewModel.stats.value?.sharedStatus?.files)
    }

    @Test
    fun `the toggle switches between the apps, and starts over with FeedFlow`() = runTest(testDispatcher) {
        read(article("a", words = 100), minutes = 1)
        folder.files["joey-reading-history.json"] = JOEY_HISTORY
        folder.choose("Sync/db")
        val viewModel = viewModel()

        viewModel.refresh()
        assertEquals(ReadingSource.FEEDFLOW, viewModel.stats.value?.source)
        assertEquals(1 to 1, viewModel.stats.value?.report?.let { it.articles to it.minutes })

        viewModel.selectSource(ReadingSource.ALL)
        assertEquals(listOf("joey-reading-history.json"), viewModel.stats.value?.sharedStatus?.files)
        assertEquals(2 to 4, viewModel.stats.value?.report?.let { it.articles to it.minutes })
        assertEquals(
            listOf("long reads", "tech"),
            viewModel.stats.value?.report?.categories?.map { it.name },
        )

        viewModel.selectSource(ReadingSource.JOEY)
        assertEquals(1 to 3, viewModel.stats.value?.report?.let { it.articles to it.minutes })
        viewModel.selectPeriod(StatsPeriod.YEAR)

        viewModel.reset()
        viewModel.refresh()
        assertEquals(ReadingSource.FEEDFLOW, viewModel.stats.value?.source)
        assertEquals(StatsPeriod.WEEK, viewModel.stats.value?.report?.period)

        viewModel.stopSharing()
        assertNull(viewModel.stats.value?.sharedStatus)
    }

    @Test
    fun `a new installation counts what an earlier one left in the folder`() = runTest(testDispatcher) {
        folder.choose("Sync/db")
        read(article("a", words = 100), minutes = 1)
        read(article("b", words = 1_000), minutes = 2, viewport = ReadingViewport(0.0, 0.5))
        val before = report(StatsPeriod.WEEK)

        val newFolder = FakeSharedReadingFolder()
        newFolder.files["feedflow-tablet-old123.json"] = folder.files.getValue(FakeSharedReadingFolder.OWN_FILE)
        newFolder.choose("Sync/db")
        val newLog = createLog(
            driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ReadingLogDB.Schema.create(it) },
            folder = newFolder,
        )

        val after = newLog.getStats(ReadingSource.FEEDFLOW, StatsPeriod.WEEK, offset = 0, firstDayOfWeek = 1)
        assertEquals(before, after.report)
        assertEquals(1 to 3, after.report.let { it.articles to it.minutes })
    }

    @Test
    fun `a folder that fails doesn't disturb the log`() = runTest(testDispatcher) {
        folder.choose("Sync/db")
        folder.isBroken = true
        read(article("a", words = 100), minutes = 1)

        val stats = readingLog.getStats(ReadingSource.ALL, StatsPeriod.WEEK, offset = 0, firstDayOfWeek = 1)
        assertEquals(1, stats.report.articles)
        assertEquals(SharedReadingStatus("Sync/db", isAvailable = false), stats.sharedStatus)
    }

    @Test
    fun `links, saves and reading speed are reported for the period`() = runTest(testDispatcher) {
        insertFeed("feed", items = listOf("b"))
        now = at("2026-11-30T12:00")
        readingLog.addLink(article("a", words = 100), link = "https://example.org")
        now = at("2026-12-30T12:00")
        folder.choose("Sync/db")
        val article = article("b", words = 400)
        readingLog.addLink(article, link = "https://example.org/news.ycombinator.com")
        readingLog.addLink(article, link = "https://news.ycombinator.com/item?id=1")
        readingLog.addSave(article.id)
        read(article, minutes = 2)
        read(article("c", words = 500), minutes = 1)

        val month = report(StatsPeriod.MONTH)
        assertEquals(ComparedCount(count = 1, articles = 2), month.links)
        assertEquals(ComparedCount(count = 1, articles = 2), month.saves)
        assertEquals(ComparedCount(count = 1, articles = 2), month.hackerNews)
        assertEquals(300, month.wordsPerMinute)
        assertEquals(ComparedCount(count = 2, articles = 2), report(StatsPeriod.YEAR).links)
        assertNull(report(StatsPeriod.MONTH, offset = -1).wordsPerMinute)

        val events = ReadingHistory.fromJson(folder.files.getValue(FakeSharedReadingFolder.OWN_FILE)).events
        assertEquals(listOf("LINK", "LINK", "HN_COMMENTS", "SAVE", "READ", "READ"), events.map { it.type })
        assertEquals("https://www.example.com/b", events[3].url)
        assertEquals("Title of feed", events[3].feed)
    }

    @Test
    fun `feeds are unread until something of them was read, saved or followed`() = runTest(testDispatcher) {
        insertFeed("read", items = listOf("1"))
        insertFeed("read and renamed", items = listOf("2"))
        insertFeed("saved", items = listOf("3"))
        insertFeed("deleted article", items = listOf("4"))
        insertFeed("few", items = listOf("5"))
        insertFeed("many", items = listOf("6", "7"))
        insertFeed("no articles", items = emptyList())

        read(article("1", words = 100), minutes = 1)
        read(article("2", words = 100).copy(siteName = "Old title"), minutes = 1)
        readingLog.addSave(FeedItemId("3"))
        read(article("gone", words = 100).copy(siteName = "Title of deleted article"), minutes = 1)

        val stats = readingLog.getStats(ReadingSource.ALL, StatsPeriod.WEEK, offset = 0, firstDayOfWeek = 1)
        assertEquals(listOf("many" to 2, "few" to 1), stats.unreadFeeds.map { it.feed.id to it.articles })

        folder.choose("Sync/db")
        val joey = readingLog.getStats(ReadingSource.JOEY, StatsPeriod.WEEK, offset = 0, firstDayOfWeek = 1)
        assertTrue(joey.unreadFeeds.isEmpty())
    }

    private suspend fun footerStat(stat: ReaderFooterStat, articleWords: Int = 0, firstDayOfWeek: Int = 1): Int? =
        readingLog.getFooterStat(stat, articleWords, firstDayOfWeek)

    private suspend fun insertFeed(id: String, items: List<String>) {
        val feed = FeedSourceGenerator.feedSource(
            id = id,
            title = "Title of $id",
            url = "https://example.com/$id.xml",
            category = null,
        )
        databaseHelper.insertFeedSource(listOf(feed.toParsedFeedSource()))
        databaseHelper.insertFeedItems(
            items.map { item ->
                FeedItemGenerator.feedItem(id = item, url = "https://www.example.com/$item", feedSource = feed)
            },
            lastSyncTimestamp = 0,
        )
    }

    private fun viewModel() =
        ReadingStatsViewModel(readingLog, folder, firstDayOfWeek = { 1 })

    private fun read(article: ReaderModeData, minutes: Int, viewport: ReadingViewport = WHOLE) {
        val session = readingLog.startSession(article, viewport)
        timeSource += minutes.minutes
        now += minutes.minutes
        session.finish()
    }

    private fun sessions(): List<Reading_session> =
        ReadingLogDB(driver).readingLogQueries.selectAllSessions().executeAsList()

    private suspend fun report(period: StatsPeriod, offset: Int = 0, firstDayOfWeek: Int = 1) =
        readingLog.getStats(ReadingSource.ALL, period, offset, firstDayOfWeek).report

    private fun article(id: String, words: Int) = ReaderModeData(
        id = FeedItemId(id),
        title = "Article $id",
        content = "<p>${"word ".repeat(words)}</p>",
        url = "https://www.example.com/$id",
        baseUrl = "",
        fontSize = 16,
        lineHeight = 16,
        isBookmarked = false,
        siteName = "Example feed",
    )

    private fun at(time: String): Instant = LocalDateTime.parse(time).toInstant(TimeZone.of(ZONE))

    private companion object {
        val WHOLE = ReadingViewport(0.0, 1.0)
        const val ZONE = "America/New_York"

        // As Joey exports it, for 30 December 2026 at 11:00 in New York
        val JOEY_HISTORY = """
            {
             "version": 1,
             "exported_at": 1798650000000,
             "reading_session": [
              {
               "_id": 1, "started_at": 1798646400000, "active_ms": 180000, "words_read": 500,
               "start_progress": 0.25, "end_progress": 1, "article_id": 42,
               "url": "https://news.example.org/story?utm_source=rss", "title": "Story", "domain": "news.example.org",
               "authors": null, "tags": "tech\nlong reads", "saved_at": 1798640000000, "words": 600
              }
             ],
             "article_event": [
              {
               "_id": 1, "type": "READ", "happened_at": 1798646600000, "progress": null, "article_id": 42,
               "url": "https://news.example.org/story?utm_source=rss", "title": "Story", "domain": "news.example.org",
               "authors": null, "tags": "tech\nlong reads", "saved_at": 1798640000000, "words": 600
              }
             ]
            }
        """.trimIndent()
    }
}

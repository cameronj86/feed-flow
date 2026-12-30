package com.prof18.feedflow.shared.domain.readingstats

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.database.DatabaseHelper
import com.prof18.feedflow.readinglog.db.ReadingLogDB
import com.prof18.feedflow.readinglog.db.Reading_session
import com.prof18.feedflow.shared.presentation.ReadingStatsViewModel
import com.prof18.feedflow.shared.test.KoinTestBase
import com.prof18.feedflow.shared.test.TestDispatcherProvider.testDispatcher
import com.prof18.feedflow.shared.test.testLogger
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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource

class ReadingLogTest : KoinTestBase() {

    private val databaseHelper: DatabaseHelper by inject()
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ReadingLogDB.Schema.create(it) }
    private val timeSource = TestTimeSource()
    private var now: Instant = at("2026-12-30T12:00")

    private val readingLog by lazy {
        ReadingLog(
            driver = driver,
            dispatcher = testDispatcher,
            databaseHelper = databaseHelper,
            clock = object : Clock {
                override fun now() = this@ReadingLogTest.now
            },
            logger = testLogger,
            timeSource = timeSource,
            timeZone = { TimeZone.of(ZONE) },
        )
    }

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
    fun `the footer counts articles finished today and this year`() = runTest(testDispatcher) {
        listOf("2025-12-31T23:30", "2026-01-01T00:30", "2026-12-29T23:30", "2026-12-30T00:30").forEach { time ->
            now = at(time)
            read(article(time, words = 100), minutes = 1)
        }

        assertEquals(1, readingLog.countArticlesToday())
        assertEquals(3, readingLog.countArticlesThisYear())
    }

    @Test
    fun `the view model moves between periods but never into the future`() = runTest(testDispatcher) {
        now = at("2026-12-30T10:00")
        read(article("a", words = 100), minutes = 1)
        val viewModel = ReadingStatsViewModel(readingLog, firstDayOfWeek = { 1 })

        viewModel.refresh()
        assertEquals(1, assertNotNull(viewModel.report.value).articles)

        viewModel.showEarlier()
        assertEquals(0, viewModel.report.value?.articles)
        viewModel.showLater()
        viewModel.showLater()
        assertEquals(1, viewModel.report.value?.articles)

        viewModel.selectPeriod(StatsPeriod.YEAR)
        assertEquals(12, viewModel.report.value?.bars?.size)
    }

    private fun read(article: ReaderModeData, minutes: Int, viewport: ReadingViewport = WHOLE) {
        val session = readingLog.startSession(article, viewport)
        timeSource += minutes.minutes
        session.finish()
    }

    private fun sessions(): List<Reading_session> =
        ReadingLogDB(driver).readingLogQueries.selectAllSessions().executeAsList()

    private suspend fun report(period: StatsPeriod, offset: Int = 0, firstDayOfWeek: Int = 1) =
        readingLog.getReport(period, offset, firstDayOfWeek)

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
    }
}

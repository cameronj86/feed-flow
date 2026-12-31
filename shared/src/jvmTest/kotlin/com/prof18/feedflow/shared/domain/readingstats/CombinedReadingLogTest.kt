package com.prof18.feedflow.shared.domain.readingstats

import kotlin.test.Test
import kotlin.test.assertEquals

class CombinedReadingLogTest {

    @Test
    fun `an article started in FeedFlow and finished in Joey is Joey's, and each keeps its time`() {
        val logs = listOf(
            feedFlow(sessions = listOf(session("a", at = 1, words = 40, ms = 100))),
            joey(sessions = listOf(session("a", at = 2, words = 60, ms = 200)), events = listOf(read("a", at = 3))),
        )

        assertEquals(listOf(3L), logs.finished(ReadingSource.ALL))
        assertEquals(listOf(3L), logs.finished(ReadingSource.JOEY))
        assertEquals(emptyList(), logs.finished(ReadingSource.FEEDFLOW))
        assertEquals(300, logs.ms(ReadingSource.ALL))
        assertEquals(200, logs.ms(ReadingSource.JOEY))
        assertEquals(100, logs.ms(ReadingSource.FEEDFLOW))
    }

    @Test
    fun `an article finished in both apps counts where it was finished first`() {
        val logs = listOf(
            joey(sessions = listOf(session("a", at = 5)), events = listOf(read("a", at = 6))),
            feedFlow(sessions = listOf(session("a", at = 1)), events = listOf(read("a", at = 2))),
        )

        assertEquals(listOf(2L), logs.finished(ReadingSource.ALL))
        assertEquals(listOf(2L), logs.finished(ReadingSource.FEEDFLOW))
        assertEquals(emptyList(), logs.finished(ReadingSource.JOEY))
    }

    @Test
    fun `the same Joey sessions in two files count once`() {
        val joey = joey(sessions = listOf(session("a", at = 1, ms = 100)), events = listOf(read("a", at = 2)))

        assertEquals(100, listOf(joey, joey).ms(ReadingSource.ALL))
        assertEquals(listOf(2L), listOf(joey, joey).finished(ReadingSource.ALL))
    }

    @Test
    fun `marking as unread takes an article back until it is read again`() {
        val sessions = listOf(session("a", at = 1))
        val unread = event("a", LoggedEvent.UNREAD, at = 3)

        assertEquals(
            emptyList(),
            listOf(joey(sessions, listOf(read("a", at = 2), unread))).finished(ReadingSource.ALL),
        )
        assertEquals(
            listOf(4L),
            listOf(joey(sessions, listOf(read("a", at = 2), unread, read("a", at = 4)))).finished(ReadingSource.ALL),
        )
        // It says nothing about FeedFlow
        assertEquals(
            listOf(2L),
            listOf(feedFlow(sessions, listOf(read("a", at = 2))), joey(emptyList(), listOf(unread)))
                .finished(ReadingSource.ALL),
        )
    }

    @Test
    fun `what was marked as read, deleted or not saved without reading it is not finished`() {
        val events = listOf(
            read("never opened", at = 1),
            read("skimmed", at = 2),
            event("read halfway", "DELETED", at = 3),
            event("failed", "SAVE_FAILED", at = 4),
        )
        val sessions = listOf(session("skimmed", at = 1, words = 9), session("read halfway", at = 1, words = 50))

        assertEquals(emptyList(), listOf(joey(sessions, events)).finished(ReadingSource.ALL))
    }

    @Test
    fun `without a URL the ID only matches in the same app`() {
        fun session(at: Long) = session("", at).copy(url = null, articleId = "1")
        fun read(at: Long) = read("", at).copy(url = null, articleId = "1")

        val logs = listOf(
            joey(listOf(session(at = 1)), listOf(read(at = 2))),
            feedFlow(listOf(session(at = 3)), listOf(read(at = 4))),
        )
        assertEquals(listOf(2L, 4L), logs.finished(ReadingSource.ALL).sorted())
    }

    @Test
    fun `every link counts once for its app, also in unfinished articles`() {
        val link = event("a", LoggedEvent.LINK, at = 1)
        val joey = joey(emptyList(), listOf(link, event("a", LoggedEvent.LINK, at = 2)))
        val logs = listOf(joey, joey, feedFlow(emptyList(), listOf(link)))

        fun links(source: ReadingSource) = logs.combine(source).links.events.map { it.happenedAt }
        assertEquals(listOf(1L, 1L, 2L), links(ReadingSource.ALL))
        assertEquals(listOf(1L, 2L), links(ReadingSource.JOEY))
        assertEquals(listOf(1L), links(ReadingSource.FEEDFLOW))
        assertEquals(emptyList(), logs.finished(ReadingSource.ALL))
    }

    @Test
    fun `an article saved twice counts once`() {
        val logs = listOf(feedFlow(emptyList(), listOf(save("a", at = 1), save("a", at = 2), save("b", at = 3))))

        assertEquals(listOf(1L, 3L), logs.combine(ReadingSource.ALL).saves.events.map { it.happenedAt })
        assertEquals(emptyList(), logs.combine(ReadingSource.JOEY).saves.events)
    }

    @Test
    fun `links and saves are compared with what was finished since their apps count them`() {
        fun articles(vararg times: Long) = times.map { session("$it", at = it) } to times.map { read("$it", at = it) }
        val (joeySessions, joeyReads) = articles(1, 2, 3)
        val (feedFlowSessions, feedFlowReads) = articles(4, 5, 6)
        val logs = listOf(
            joey(joeySessions, joeyReads + event("2", LoggedEvent.LINK, at = 2)),
            feedFlow(feedFlowSessions, feedFlowReads + listOf(event("5", LoggedEvent.LINK, at = 5), save("6", at = 6))),
        )

        val all = logs.combine(ReadingSource.ALL)
        assertEquals(listOf(2L, 3L, 5L, 6L), all.links.finished.map { it.happenedAt })
        // Joey never saves, and FeedFlow counted from its first link
        assertEquals(listOf(5L, 6L), all.saves.finished.map { it.happenedAt })
        assertEquals(listOf(2L, 3L), logs.combine(ReadingSource.JOEY).links.finished.map { it.happenedAt })
        assertEquals(emptyList(), listOf(joey(joeySessions, joeyReads)).combine(ReadingSource.ALL).links.finished)
    }

    @Test
    fun `Hacker News is counted apart from links, from its own first time`() {
        val events = listOf(read("a", at = 1), read("b", at = 3), event("b", LoggedEvent.LINK, at = 1))
        val comments = event("b", LoggedEvent.HN_COMMENTS, at = 2)
        val log = listOf(feedFlow(listOf(session("a", at = 1), session("b", at = 1)), events + comments))
            .combine(ReadingSource.ALL)

        assertEquals(listOf(2L), log.hackerNews.events.map { it.happenedAt })
        assertEquals(listOf(3L), log.hackerNews.finished.map { it.happenedAt })
        assertEquals(listOf(1L), log.links.events.map { it.happenedAt })
        assertEquals(listOf(1L, 3L), log.links.finished.map { it.happenedAt })
    }

    private fun save(article: String, at: Long) = event(article, LoggedEvent.SAVE, at)

    private fun List<ReadingHistory>.finished(source: ReadingSource) = combine(source).finished.map { it.happenedAt }

    private fun List<ReadingHistory>.ms(source: ReadingSource) = combine(source).sessions.sumOf { it.activeMs }

    private fun joey(sessions: List<LoggedSession>, events: List<LoggedEvent> = emptyList()) =
        ReadingHistory(version = 1, exportedAt = 0, sessions = sessions, events = events)

    private fun feedFlow(sessions: List<LoggedSession>, events: List<LoggedEvent> = emptyList()) =
        joey(sessions, events).copy(app = ReadingHistory.APP_FEEDFLOW)

    private fun session(article: String, at: Long, words: Long = 100, ms: Long = 1) = LoggedSession(
        startedAt = at,
        activeMs = ms,
        wordsRead = words,
        startProgress = 0.0,
        endProgress = 1.0,
        url = "https://example.com/$article",
        words = 100,
    )

    private fun read(article: String, at: Long) = event(article, LoggedEvent.READ, at)

    private fun event(article: String, type: String, at: Long) =
        LoggedEvent(type = type, happenedAt = at, url = "https://example.com/$article", words = 100)
}

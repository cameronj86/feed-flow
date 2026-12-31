package com.prof18.feedflow.shared.domain.readingstats

/** Whose reading the stats page shows, this app first. */
enum class ReadingSource { FEEDFLOW, JOEY, ALL }

/** The history of one [ReadingSource]. */
internal class CombinedReadingLog(
    val sessions: List<LoggedSession>,
    val finished: List<LoggedEvent>,
    /** Every link that was opened, whether or not the article was finished. */
    val links: ComparedEvents,
    /** Every time Hacker News was opened from an article. These aren't in [links]. */
    val hackerNews: ComparedEvents,
    /** Articles saved to Wallabag, each only once. */
    val saves: ComparedEvents,
)

/**
 * @property finished The finished articles to compare [events] with. Leaves out the apps that never log such events,
 * and what was finished before an app started to log links and saves.
 */
internal class ComparedEvents(val events: List<LoggedEvent>, val finished: List<LoggedEvent>)

/**
 * Every app keeps its own time and words. An article counts once, for the app in which it was finished first,
 * so [ReadingSource.JOEY] and [ReadingSource.FEEDFLOW] always add up to [ReadingSource.ALL].
 */
internal fun List<ReadingHistory>.combine(source: ReadingSource): CombinedReadingLog {
    // An app can be in more than one file with the same sessions, such as after an export by hand
    val sessions = flatMap { log -> log.sessions.map { Entry(log.source, log.keyOf(it.url, it.articleId), it) } }
        .distinctBy { Triple(it.app, it.key, it.value.startedAt) }
    val wordsRead = sessions.groupBy { it.key }.mapValues { (_, list) -> list.sumOf { it.value.wordsRead } }

    val events = flatMap { log -> log.events.map { Entry(log.source, log.keyOf(it.url, it.articleId), it) } }
        .sortedBy { it.value.happenedAt }
    val finished = events
        .groupBy { it.key }
        .mapNotNull { (key, events) ->
            val words = wordsRead[key] ?: return@mapNotNull null
            events.groupBy { it.app }.values
                .mapNotNull { it.firstRead() }
                // In Joey, articles can be marked as read without reading them
                .filter { words >= it.value.words * MIN_WORDS_READ }
                .minByOrNull { it.value.happenedAt }
        }

    fun isIncluded(entry: Entry<*>) = source == ReadingSource.ALL || entry.app == source
    fun opened(type: String) = events.filter { it.value.type == type }
        .distinctBy { Triple(it.app, it.key, it.value.happenedAt) }
    val links = opened(LoggedEvent.LINK)
    val hackerNews = opened(LoggedEvent.HN_COMMENTS)
    val saves = events.filter { it.value.type == LoggedEvent.SAVE }.distinctBy { it.app to it.key }
    fun List<Entry<LoggedEvent>>.startByApp() = groupBy { it.app }
        .mapValues { (_, list) -> list.minOf { it.value.happenedAt } }
    val countedSince = (links + saves).startByApp()

    fun compare(entries: List<Entry<LoggedEvent>>, since: Map<ReadingSource, Long>): ComparedEvents {
        val apps = entries.map { it.app }.toSet()
        return ComparedEvents(
            events = entries.filter(::isIncluded).map { it.value },
            finished = finished
                .filter { isIncluded(it) && it.app in apps && it.value.happenedAt >= since.getValue(it.app) }
                .map { it.value },
        )
    }

    return CombinedReadingLog(
        sessions = sessions.filter(::isIncluded).map { it.value },
        finished = finished.filter(::isIncluded).map { it.value },
        links = compare(links, countedSince),
        // Counted later than links and saves, which Joey also compares, so it has its own start
        hackerNews = compare(hackerNews, hackerNews.startByApp()),
        saves = compare(saves, countedSince),
    )
}

private class Entry<T>(val app: ReadingSource, val key: String, val value: T)

private val ReadingHistory.source: ReadingSource
    get() = if (app == ReadingHistory.APP_FEEDFLOW) ReadingSource.FEEDFLOW else ReadingSource.JOEY

private fun ReadingHistory.keyOf(url: String?, articleId: String?): String = articleKey(url) ?: "$app:$articleId"

/** Marking an article as unread takes back that it was read before. Expects the events of one app, in order. */
private fun List<Entry<LoggedEvent>>.firstRead(): Entry<LoggedEvent>? =
    drop(indexOfLast { it.value.type == LoggedEvent.UNREAD } + 1).firstOrNull { it.value.type == LoggedEvent.READ }

/** The part of an article's words that Joey asks for, FeedFlow only logs articles that are well above it. */
private const val MIN_WORDS_READ = 0.1

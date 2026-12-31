package com.prof18.feedflow.shared.domain.readingstats

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

enum class StatsPeriod { WEEK, MONTH, YEAR }

/** Everything on the stats page, for one week, month or year. Days are local, counted from 1970-01-01. */
data class ReadingStatsReport(
    val period: StatsPeriod,
    val firstDay: Int,
    val today: Int,
    val firstDayOfWeek: Int,
    val hasEarlier: Boolean,
    val hasLater: Boolean,
    /** The day the history starts, null if there is none. */
    val since: Int?,
    val articles: Int,
    val words: Int,
    val minutes: Int,
    /** Articles per day, or per month of a year. */
    val bars: ImmutableList<Int>,
    val days: ImmutableList<ReadingDay>,
    val readingDays: Int,
    /** In days, over the whole history. */
    val streak: Int,
    val bestStreak: Int,
    val longest: LongestArticle?,
    /** The index in [days] with the most articles. */
    val bestDay: Int?,
    val sites: ImmutableList<ReadingCount>,
    val categories: ImmutableList<ReadingCount>,
    val links: ComparedCount,
    /** Hacker News comments opened, which aren't in [links]. */
    val hackerNews: ComparedCount,
    /** Articles saved to Wallabag. */
    val saves: ComparedCount,
    /** Null with less than a minute of reading. */
    val wordsPerMinute: Int?,
)

/** How often something was done, and the number of finished articles to compare that with. */
data class ComparedCount(val count: Int, val articles: Int)

data class ReadingDay(val minutes: Int, val articles: Int)

data class ReadingCount(val name: String, val count: Int)

data class LongestArticle(val title: String, val words: Int)

internal fun createReadingStatsReport(
    log: CombinedReadingLog,
    period: StatsPeriod,
    offset: Int,
    firstDayOfWeek: Int,
    now: Instant,
    timeZone: TimeZone,
): ReadingStatsReport {
    val sessions = log.sessions
    val finished = log.finished
    fun dayOf(ms: Long): Int = Instant.fromEpochMilliseconds(ms).toLocalDateTime(timeZone).date.toEpochDays().toInt()

    val todayDate = now.toLocalDateTime(timeZone).date
    val today = todayDate.toEpochDays().toInt()
    val start = todayDate.startOf(period, firstDayOfWeek).plus(offset, period.unit)
    val firstDay = start.toEpochDays().toInt()
    val days = firstDay until start.plus(1, period.unit).toEpochDays().toInt()

    val msByDay = sessions.groupBy { dayOf(it.startedAt) }.mapValues { (_, list) -> list.sumOf { it.activeMs } }
    val readingDays = msByDay.filterValues { it >= MIN_DAY_MS }.keys.sorted()
    val since = (msByDay.keys + finished.map { dayOf(it.happenedAt) }).minOrNull()

    val articles = finished.filter { dayOf(it.happenedAt) in days }
    val articlesByDay = articles.groupingBy { dayOf(it.happenedAt) }.eachCount()

    val periodSessions = sessions.filter { dayOf(it.startedAt) in days }
    val words = periodSessions.sumOf { it.wordsRead }
    val activeMs = periodSessions.sumOf { it.activeMs }

    fun count(compared: ComparedEvents) = ComparedCount(
        count = compared.events.count { dayOf(it.happenedAt) in days },
        articles = compared.finished.count { dayOf(it.happenedAt) in days },
    )

    return ReadingStatsReport(
        period = period,
        firstDay = firstDay,
        today = today,
        firstDayOfWeek = firstDayOfWeek,
        hasEarlier = since != null && since < firstDay,
        hasLater = offset < 0,
        since = since,
        articles = articles.size,
        words = words.toInt(),
        minutes = (activeMs / MINUTE_MS).toInt(),
        bars = if (period == StatsPeriod.YEAR) {
            val byMonth = articlesByDay.entries.groupBy { LocalDate.fromEpochDays(it.key).month.number }
            (1..MONTHS).map { month -> byMonth[month].orEmpty().sumOf { it.value } }
        } else {
            days.map { articlesByDay[it] ?: 0 }
        }.toImmutableList(),
        days = days.map { day ->
            ReadingDay(minutes = ((msByDay[day] ?: 0) / MINUTE_MS).toInt(), articles = articlesByDay[day] ?: 0)
        }.toImmutableList(),
        readingDays = readingDays.count { it in days },
        // Today isn't over yet, so yesterday keeps the streak
        streak = readingDays.runs().lastOrNull()?.takeIf { it.last() >= today - 1 }?.size ?: 0,
        bestStreak = readingDays.runs().maxOfOrNull { it.size } ?: 0,
        longest = articles.maxByOrNull { it.words }?.let { LongestArticle(it.title.orEmpty(), it.words.toInt()) },
        bestDay = articlesByDay.entries
            .maxWithOrNull(compareBy({ it.value }, { it.key }))
            ?.let { it.key - firstDay },
        sites = articles.map { it.domain.orEmpty().removePrefix("www.") }.countByName(limit = MAX_SITES),
        categories = articles.flatMap { it.tags.orEmpty().lines() }.countByName(limit = MAX_CATEGORIES),
        links = count(log.links),
        hackerNews = count(log.hackerNews),
        saves = count(log.saves),
        wordsPerMinute = if (activeMs < MINUTE_MS) null else (words * MINUTE_MS / activeMs).toInt(),
    )
}

private val StatsPeriod.unit: DateTimeUnit.DateBased
    get() = when (this) {
        StatsPeriod.WEEK -> DateTimeUnit.WEEK
        StatsPeriod.MONTH -> DateTimeUnit.MONTH
        StatsPeriod.YEAR -> DateTimeUnit.YEAR
    }

private fun LocalDate.startOf(period: StatsPeriod, firstDayOfWeek: Int): LocalDate = when (period) {
    StatsPeriod.WEEK -> minus((dayOfWeek.isoDayNumber - firstDayOfWeek).mod(DAYS_IN_WEEK), DateTimeUnit.DAY)
    StatsPeriod.MONTH -> LocalDate(year, month.number, 1)
    StatsPeriod.YEAR -> LocalDate(year, 1, 1)
}

/** Splits sorted days into runs of consecutive ones. */
private fun List<Int>.runs(): List<List<Int>> = fold(mutableListOf<MutableList<Int>>()) { runs, day ->
    if (runs.lastOrNull()?.last() == day - 1) runs.last().add(day) else runs.add(mutableListOf(day))
    runs
}

private fun List<String>.countByName(limit: Int): ImmutableList<ReadingCount> = filter { it.isNotEmpty() }
    .groupingBy { it }
    .eachCount()
    .map { (name, count) -> ReadingCount(name, count) }
    .sortedWith(compareByDescending<ReadingCount> { it.count }.thenBy { it.name.lowercase() })
    .take(limit)
    .toImmutableList()

private const val DAYS_IN_WEEK = 7
private const val MONTHS = 12
private const val MINUTE_MS = 60_000L
private const val MIN_DAY_MS = MINUTE_MS
private const val MAX_SITES = 5
private const val MAX_CATEGORIES = 10

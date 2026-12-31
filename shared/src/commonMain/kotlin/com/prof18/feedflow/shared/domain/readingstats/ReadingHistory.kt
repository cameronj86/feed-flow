package com.prof18.feedflow.shared.domain.readingstats

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * One app's reading log on one device, as it is written to the shared folder.
 *
 * The names are those of Joey's "Export reading history", which doesn't have [app] and [device].
 */
@Serializable
internal data class ReadingHistory(
    val version: Int,
    @SerialName("exported_at") val exportedAt: Long,
    val app: String = APP_JOEY,
    val device: String? = null,
    @SerialName("reading_session") val sessions: List<LoggedSession>,
    @SerialName("article_event") val events: List<LoggedEvent>,
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val VERSION = 1
        const val APP_JOEY = "joey"
        const val APP_FEEDFLOW = "feedflow"

        // Lenient, because Joey's article IDs are numbers
        private val json = Json {
            encodeDefaults = true
            explicitNulls = false
            ignoreUnknownKeys = true
            isLenient = true
        }

        /** @throws SerializationException if this isn't a reading history this version understands */
        fun fromJson(text: String): ReadingHistory {
            val history = json.decodeFromString(serializer(), text)
            if (history.version != VERSION) throw SerializationException("Unknown version ${history.version}")
            return history
        }
    }
}

@Serializable
internal data class LoggedSession(
    @SerialName("started_at") val startedAt: Long,
    @SerialName("active_ms") val activeMs: Long,
    @SerialName("words_read") val wordsRead: Long,
    @SerialName("start_progress") val startProgress: Double,
    @SerialName("end_progress") val endProgress: Double,
    @SerialName("article_id") val articleId: String? = null,
    val url: String? = null,
    val title: String? = null,
    val domain: String? = null,
    val feed: String? = null,
    val tags: String? = null,
    val words: Long,
)

@Serializable
internal data class LoggedEvent(
    val type: String,
    @SerialName("happened_at") val happenedAt: Long,
    val progress: Double? = null,
    @SerialName("article_id") val articleId: String? = null,
    val url: String? = null,
    val title: String? = null,
    val domain: String? = null,
    val feed: String? = null,
    /** One per line. */
    val tags: String? = null,
    val words: Long,
) {
    companion object {
        const val READ = "READ"

        /** Only in Joey. */
        const val UNREAD = "UNREAD"

        /** A page was opened elsewhere: a link in the text, the article's website, its comments or an archive. */
        const val LINK = "LINK"

        /** Only in FeedFlow: like [LINK], but to Hacker News. These aren't logged as a [LINK] too. */
        const val HN_COMMENTS = "HN_COMMENTS"

        /** Only in FeedFlow: the article was saved to Wallabag. */
        const val SAVE = "SAVE"
    }
}

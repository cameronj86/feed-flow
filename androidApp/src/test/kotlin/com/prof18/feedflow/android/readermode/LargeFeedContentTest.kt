package com.prof18.feedflow.android.readermode

import com.prof18.feedflow.android.feedverification.InternetGrantedFeedFlowApp
import com.prof18.feedflow.core.model.FeedItem
import com.prof18.feedflow.core.model.ParsedFeedSource
import com.prof18.feedflow.database.DatabaseHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With Android's own SQLite, which can't read a row of more than 2 MB. The shared tests use another one. */
@RunWith(RobolectricTestRunner::class)
@Config(application = InternetGrantedFeedFlowApp::class)
class LargeFeedContentTest {

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `an article with more text than fits in a cursor window can be read`() = runBlocking {
        val database = GlobalContext.get().get<DatabaseHelper>()
        val content = "<p>" + "word 📖 ".repeat(400_000) + "</p>"
        database.insertFeedSource(
            listOf(
                ParsedFeedSource(
                    id = "feed",
                    url = "https://example.com/feed",
                    title = "Feed",
                    category = null,
                    logoUrl = null,
                    websiteUrl = null,
                ),
            ),
        )
        val article = FeedItem(
            id = "article",
            url = "https://example.com/article",
            title = "Article",
            subtitle = null,
            content = content,
            imageUrl = null,
            feedSource = database.getFeedSources().single { it.id == "feed" },
            pubDateMillis = 0,
            isRead = false,
            dateString = null,
            commentsUrl = null,
            isBookmarked = false,
        )
        database.insertFeedItems(listOf(article), lastSyncTimestamp = 0)

        assertTrue(content == database.getFeedItemContent("article"))
    }
}

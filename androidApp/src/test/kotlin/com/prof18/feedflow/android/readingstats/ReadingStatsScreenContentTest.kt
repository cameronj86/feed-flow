package com.prof18.feedflow.android.readingstats

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.prof18.feedflow.android.ui.preview.feedSourcesForPreview
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.FeedSource
import com.prof18.feedflow.i18n.EnFeedFlowStrings
import com.prof18.feedflow.shared.domain.readingstats.ComparedCount
import com.prof18.feedflow.shared.domain.readingstats.ReadingSource
import com.prof18.feedflow.shared.domain.readingstats.ReadingStats
import com.prof18.feedflow.shared.domain.readingstats.ReadingStatsReport
import com.prof18.feedflow.shared.domain.readingstats.SharedReadingStatus
import com.prof18.feedflow.shared.domain.readingstats.StatsPeriod
import com.prof18.feedflow.shared.domain.readingstats.UnreadFeed
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ReadingStatsScreenContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val selectedPeriods = mutableListOf<StatsPeriod>()
    private val selectedSources = mutableListOf<ReadingSource>()
    private val clickedFeeds = mutableListOf<FeedSource>()

    @Test
    fun showsTheEmptyMessageWithoutHistory() {
        setContent(previewReadingStatsReport.copy(since = null))

        compose.onNodeWithTag(ReadingStatsE2eIds.EMPTY).assertExists()
        compose.onNodeWithTag(ReadingStatsE2eIds.AMOUNT).assertDoesNotExist()
    }

    @Test
    fun showsArticlesAsBooks() {
        setContent(previewReadingStatsReport.copy(articles = 1, words = 90_000))

        compose.onNodeWithTag(ReadingStatsE2eIds.AMOUNT).assertTextEquals("1 article, or about 1 book")
    }

    @Test
    fun arrowsFollowTheHistoryAndPeriodsAreSelectable() {
        setContent(previewReadingStatsReport.copy(hasEarlier = true))

        compose.onNodeWithTag(ReadingStatsE2eIds.EARLIER).assertIsEnabled()
        compose.onNodeWithTag(ReadingStatsE2eIds.LATER).assertIsNotEnabled()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsMonth).performClick()
        assertEquals(listOf(StatsPeriod.MONTH), selectedPeriods)
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp")
    fun tappingADayShowsItsDetails() {
        setContent(previewReadingStatsReport)

        // 4 January 2026 is a Sunday, the last row of the first week when weeks start on Monday
        compose.onNodeWithTag(ReadingStatsE2eIds.HEAT_MAP).performScrollTo()
            .performTouchInput { click(Offset(x = 3f, y = bottom - 3f)) }
        val day = previewReadingStatsReport.days[3]
        compose.onNodeWithText("Sun 4 Jan: ${day.minutes} min, ${day.articles} articles finished").assertExists()
    }

    @Test
    fun ratesNeverGoBelowOne() {
        setContent(
            previewReadingStatsReport.copy(
                links = ComparedCount(count = 25, articles = 10),
                hackerNews = ComparedCount(count = 0, articles = 10),
                saves = ComparedCount(count = 3, articles = 30),
            ),
        )

        compose.onNodeWithText("2.5 per article").assertExists()
        compose.onNodeWithText("1 for every 10 articles").assertExists()
    }

    @Test
    fun ratesNeedArticlesAndSpeedNeedsTime() {
        setContent(
            previewReadingStatsReport.copy(
                links = ComparedCount(count = 2, articles = 0),
                hackerNews = ComparedCount(count = 0, articles = 10),
                saves = ComparedCount(count = 50, articles = 51),
                wordsPerMinute = null,
            ),
        )

        compose.onNodeWithText("1 per article").assertExists()
        compose.onAllNodesWithText("per article", substring = true).assertCountEquals(1)
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsWordsPerMinute).assertDoesNotExist()
    }

    @Test
    fun linksAreNamedApartFromHackerNews() {
        setContent(previewReadingStatsReport)

        listOf("Shared with Joey", "Hacker News comments", "Other outgoing links").forEach { name ->
            compose.onNodeWithText(name).assertExists()
        }
    }

    @Test
    fun whatOnlyFeedFlowCountsIsHiddenForJoey() {
        setContent(previewReadingStatsReport, source = ReadingSource.JOEY)

        compose.onNodeWithText(EnFeedFlowStrings.readingStatsLinksOpened).assertExists()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsSaved).assertDoesNotExist()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsHackerNews).assertDoesNotExist()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsOtherLinks).assertDoesNotExist()
    }

    @Test
    fun unreadFeedsStartShortAndOpenOnTap() {
        val feeds = List(7) { index ->
            UnreadFeed(feedSourcesForPreview.first().copy(title = "Feed $index"), articles = 9 - index)
        }
        setContent(previewReadingStatsReport, unreadFeeds = feeds.toImmutableList())

        compose.onNodeWithText("Feed 6").assertDoesNotExist()
        compose.onNodeWithText("Show all 7").performScrollTo().performClick()
        compose.onNodeWithText("Feed 6").performScrollTo().performClick()
        assertEquals(listOf(feeds[6].feed), clickedFeeds)
    }

    @Test
    fun sourcesAreOnlySelectableWithASharedFolder() {
        setContent(previewReadingStatsReport, sharedStatus = null)

        compose.onNodeWithTag(ReadingStatsE2eIds.SOURCE).assertDoesNotExist()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsShareChoose).assertExists()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsShareStop).assertDoesNotExist()
    }

    @Test
    fun aSharedFolderShowsTheSourcesAndItsFiles() {
        setContent(previewReadingStatsReport)

        compose.onNodeWithText("Joey").performClick()
        assertEquals(listOf(ReadingSource.JOEY), selectedSources)
        compose.onNodeWithText("Also counting feedflow-phone-1a2b3c.json, joey-tablet.json").assertExists()
    }

    @Test
    fun problemsWithTheSharedFolderAreShown() {
        setContent(
            report = previewReadingStatsReport.copy(since = null),
            source = ReadingSource.JOEY,
            sharedStatus = SharedReadingStatus(
                folder = "Sync/db",
                isAvailable = true,
                unreadableFiles = listOf("joey-tablet.json"),
            ),
        )

        compose.onNodeWithText(EnFeedFlowStrings.readingStatsEmptyJoey).assertExists()
        compose.onNodeWithText("Couldn't read joey-tablet.json").assertExists()
        compose.onNodeWithText(EnFeedFlowStrings.readingStatsShareNoFiles).assertDoesNotExist()
    }

    private fun setContent(
        report: ReadingStatsReport,
        source: ReadingSource = ReadingSource.ALL,
        sharedStatus: SharedReadingStatus? = previewReadingStats.sharedStatus,
        unreadFeeds: ImmutableList<UnreadFeed> = persistentListOf(),
    ) {
        compose.setContent {
            FeedFlowTheme {
                ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                    ReadingStatsScreenContent(
                        stats = ReadingStats(report, source, sharedStatus, unreadFeeds),
                        navigateBack = {},
                        onPeriodSelected = selectedPeriods::add,
                        onEarlierClick = {},
                        onLaterClick = {},
                        onSourceSelected = selectedSources::add,
                        onChooseFolderClick = {},
                        onStopSharingClick = {},
                        onFeedClick = clickedFeeds::add,
                    )
                }
            }
        }
    }
}

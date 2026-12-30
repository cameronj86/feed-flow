package com.prof18.feedflow.android.readingstats

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.i18n.EnFeedFlowStrings
import com.prof18.feedflow.shared.domain.readingstats.ReadingSource
import com.prof18.feedflow.shared.domain.readingstats.ReadingStats
import com.prof18.feedflow.shared.domain.readingstats.ReadingStatsReport
import com.prof18.feedflow.shared.domain.readingstats.SharedReadingStatus
import com.prof18.feedflow.shared.domain.readingstats.StatsPeriod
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
    ) {
        compose.setContent {
            FeedFlowTheme {
                ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                    ReadingStatsScreenContent(
                        stats = ReadingStats(report, source, sharedStatus),
                        navigateBack = {},
                        onPeriodSelected = selectedPeriods::add,
                        onEarlierClick = {},
                        onLaterClick = {},
                        onSourceSelected = selectedSources::add,
                        onChooseFolderClick = {},
                        onStopSharingClick = {},
                    )
                }
            }
        }
    }
}

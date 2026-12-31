package com.prof18.feedflow.android.settings.readingbehavior

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.prof18.feedflow.android.settings.SettingsE2eIds
import com.prof18.feedflow.android.ui.settings.CompactSettingDropdownRow
import com.prof18.feedflow.android.ui.settings.SettingDropdownOption
import com.prof18.feedflow.android.ui.settings.SettingSwitchItem
import com.prof18.feedflow.android.ui.settings.SettingsSectionHeader
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.core.model.ReaderFooterStat
import com.prof18.feedflow.core.model.ReaderGestureSettings
import com.prof18.feedflow.i18n.FeedFlowStrings
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun ReaderGestureSettingsSection(
    settings: ReaderGestureSettings,
    onSettingsChange: (ReaderGestureSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalFeedFlowStrings.current
    Column(modifier = modifier) {
        SettingsSectionHeader(title = strings.readerGesturesTitle)

        SettingSwitchItem(
            modifier = Modifier.testTag(SettingsE2eIds.READING_BEHAVIOR_TAP_ZONES),
            title = strings.readerGesturesTapZones,
            supportingText = strings.readerGesturesTapZonesDescription,
            isChecked = settings.isTapZonesEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(isTapZonesEnabled = it)) },
        )

        CompactSettingDropdownRow(
            title = strings.readerGesturesPageTurn,
            currentValue = settings.pageTurnPercent,
            options = pageTurnOptions,
            onOptionSelected = { onSettingsChange(settings.copy(pageTurnPercent = it)) },
            enabled = settings.isTapZonesEnabled,
            supportingText = { Text(strings.readerGesturesPageTurnDescription) },
        )

        SettingSwitchItem(
            title = strings.readerGesturesSwipe,
            supportingText = strings.readerGesturesSwipeDescription,
            isChecked = settings.isSwipeBetweenArticlesEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(isSwipeBetweenArticlesEnabled = it)) },
        )

        CompactSettingDropdownRow(
            title = strings.readerGesturesSwipeDistance,
            currentValue = settings.swipeDistancePercent,
            options = persistentListOf(
                SettingDropdownOption(value = 33, label = strings.readerGesturesSwipeDistanceThird),
                SettingDropdownOption(value = 50, label = strings.readerGesturesSwipeDistanceHalf),
                SettingDropdownOption(value = 67, label = strings.readerGesturesSwipeDistanceTwoThirds),
            ),
            onOptionSelected = { onSettingsChange(settings.copy(swipeDistancePercent = it)) },
            enabled = settings.isSwipeBetweenArticlesEnabled,
        )

        SettingsSectionHeader(title = strings.readerFooterTitle)

        CompactSettingDropdownRow(
            title = strings.readerFooterFirstStat,
            currentValue = settings.footerFirstStat,
            options = footerStatOptions(strings),
            onOptionSelected = { onSettingsChange(settings.copy(footerFirstStat = it)) },
            enabled = settings.isTapZonesEnabled,
            supportingText = { Text(strings.readerFooterDescription) },
        )

        CompactSettingDropdownRow(
            title = strings.readerFooterSecondStat,
            currentValue = settings.footerSecondStat,
            options = footerStatOptions(strings),
            onOptionSelected = { onSettingsChange(settings.copy(footerSecondStat = it)) },
            enabled = settings.isTapZonesEnabled,
        )
    }
}

private fun footerStatOptions(strings: FeedFlowStrings) = persistentListOf(
    SettingDropdownOption(value = ReaderFooterStat.ARTICLES_TODAY, label = strings.readerFooterArticlesToday),
    SettingDropdownOption(value = ReaderFooterStat.ARTICLES_THIS_WEEK, label = strings.readerFooterArticlesThisWeek),
    SettingDropdownOption(value = ReaderFooterStat.ARTICLES_THIS_YEAR, label = strings.readerFooterArticlesThisYear),
    SettingDropdownOption(value = ReaderFooterStat.MINUTES_TODAY, label = strings.readerFooterMinutesToday),
    SettingDropdownOption(value = ReaderFooterStat.WORDS_TODAY, label = strings.readerFooterWordsToday),
    SettingDropdownOption(value = ReaderFooterStat.NONE, label = strings.readerFooterNone),
)

private val pageTurnOptions = listOf(50, 75, 85, 90, 95, 100)
    .map { SettingDropdownOption(value = it, label = "$it%") }
    .toImmutableList()

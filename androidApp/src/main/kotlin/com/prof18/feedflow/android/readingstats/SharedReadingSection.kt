package com.prof18.feedflow.android.readingstats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.prof18.feedflow.android.ui.style.Spacing
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.shared.domain.readingstats.ReadingSource
import com.prof18.feedflow.shared.domain.readingstats.SharedReadingStatus

@Composable
internal fun ReadingSourceSelector(
    selected: ReadingSource,
    onSelect: (ReadingSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalFeedFlowStrings.current
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().testTag(ReadingStatsE2eIds.SOURCE)) {
        ReadingSource.entries.forEachIndexed { index, source ->
            SegmentedButton(
                selected = source == selected,
                onClick = { onSelect(source) },
                shape = SegmentedButtonDefaults.itemShape(index, ReadingSource.entries.size),
            ) {
                Text(
                    when (source) {
                        ReadingSource.JOEY -> strings.readingStatsSourceJoey
                        ReadingSource.FEEDFLOW -> strings.readingStatsSourceFeedflow
                        ReadingSource.ALL -> strings.readingStatsSourceAll
                    },
                )
            }
        }
    }
}

/** Where the histories of other apps and devices come from, or how to get them. */
@Composable
internal fun SharedReadingSection(
    status: SharedReadingStatus?,
    onChooseFolderClick: () -> Unit,
    onStopSharingClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalFeedFlowStrings.current
    Column(modifier) {
        if (status == null) {
            SectionTitle(strings.readingStatsShareTitle)
            Note(strings.readingStatsShareNote)
        } else {
            SectionTitle(strings.readingStatsShareFolder)
            Text(status.folder, style = MaterialTheme.typography.bodyLarge)
            SharedFiles(status)
        }
        FlowRow(
            modifier = Modifier.padding(top = Spacing.small),
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            OutlinedButton(
                onClick = onChooseFolderClick,
                modifier = Modifier.testTag(ReadingStatsE2eIds.CHOOSE_FOLDER),
            ) {
                Text(if (status == null) strings.readingStatsShareChoose else strings.readingStatsShareChange)
            }
            if (status != null) {
                TextButton(onClick = onStopSharingClick) { Text(strings.readingStatsShareStop) }
            }
        }
    }
}

@Suppress("MultipleEmitters")
@Composable
private fun SharedFiles(status: SharedReadingStatus) {
    val strings = LocalFeedFlowStrings.current
    if (!status.isAvailable) {
        Problem(strings.readingStatsShareUnavailable)
        return
    }
    if (status.files.isNotEmpty()) {
        Note(strings.readingStatsShareFiles(status.files.joinToString()))
    } else if (status.unreadableFiles.isEmpty()) {
        Note(strings.readingStatsShareNoFiles)
    }
    if (status.unreadableFiles.isNotEmpty()) {
        Problem(strings.readingStatsShareUnreadable(status.unreadableFiles.joinToString()))
    }
}

@Composable
private fun Problem(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

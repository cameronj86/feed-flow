package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.prof18.feedflow.android.settings.readingbehavior.ReaderGestureSettingsSection
import com.prof18.feedflow.android.ui.utils.exposeTestTagsAsResourceIds
import com.prof18.feedflow.core.model.ReaderGestureSettings

/** The reader's part of Settings → Reading behavior, without leaving the article. */
@Composable
internal fun ReaderSettingsSheet(
    isVisible: Boolean,
    settings: ReaderGestureSettings,
    onSettingsChange: (ReaderGestureSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isVisible) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // The content pads itself, so the sheet surface runs behind the navigation bar.
        contentWindowInsets = { WindowInsets(0) },
    ) {
        ReaderGestureSettingsSection(
            settings = settings,
            onSettingsChange = onSettingsChange,
            // The sheet is its own window, so the activity's test-tag exposure doesn't reach it.
            modifier = Modifier
                .exposeTestTagsAsResourceIds()
                .testTag(ReaderModeE2eIds.SETTINGS_SHEET)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        )
    }
}

package com.prof18.feedflow.android.readingstats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prof18.feedflow.core.model.FeedSource
import com.prof18.feedflow.shared.presentation.ReadingStatsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ReadingStatsScreen(navigateBack: () -> Unit, onFeedClick: (FeedSource) -> Unit) {
    val viewModel = koinViewModel<ReadingStatsViewModel>()
    val stats by viewModel.stats.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.chooseFolder(it.toString()) }
    }

    // Saved, so rotating or coming back from a feed keeps what is selected
    var isOpened by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(viewModel) {
        if (!isOpened) {
            viewModel.reset()
            isOpened = true
        }
        viewModel.refresh()
        onPauseOrDispose {}
    }

    ReadingStatsScreenContent(
        stats = stats,
        navigateBack = navigateBack,
        onPeriodSelected = viewModel::selectPeriod,
        onEarlierClick = viewModel::showEarlier,
        onLaterClick = viewModel::showLater,
        onSourceSelected = viewModel::selectSource,
        onChooseFolderClick = { folderPicker.launch(null) },
        onStopSharingClick = viewModel::stopSharing,
        onFeedClick = onFeedClick,
    )
}

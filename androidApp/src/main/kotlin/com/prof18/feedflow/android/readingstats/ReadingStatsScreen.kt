package com.prof18.feedflow.android.readingstats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prof18.feedflow.shared.presentation.ReadingStatsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ReadingStatsScreen(navigateBack: () -> Unit) {
    val viewModel = koinViewModel<ReadingStatsViewModel>()
    val report by viewModel.report.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    ReadingStatsScreenContent(
        report = report,
        navigateBack = navigateBack,
        onPeriodSelected = viewModel::selectPeriod,
        onEarlierClick = viewModel::showEarlier,
        onLaterClick = viewModel::showLater,
    )
}

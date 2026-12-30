package com.prof18.feedflow.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import com.prof18.feedflow.shared.domain.readingstats.ReadingStatsReport
import com.prof18.feedflow.shared.domain.readingstats.StatsPeriod
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ReadingStatsViewModel internal constructor(
    private val readingLog: ReadingLog,
    /** 1 for Monday to 7 for Sunday. */
    private val firstDayOfWeek: () -> Int,
) : ViewModel() {

    private val mutableReport = MutableStateFlow<ReadingStatsReport?>(null)
    val report = mutableReport.asStateFlow()

    private var period = StatsPeriod.WEEK
    private var offset = 0
    private var loadJob: Job? = null

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableReport.value = readingLog.getReport(period, offset, firstDayOfWeek())
        }
    }

    fun selectPeriod(newPeriod: StatsPeriod) {
        period = newPeriod
        offset = 0
        refresh()
    }

    fun showEarlier() = move(-1)

    fun showLater() = move(1)

    private fun move(direction: Int) {
        offset = (offset + direction).coerceAtMost(0)
        refresh()
    }
}

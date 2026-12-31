package com.prof18.feedflow.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import com.prof18.feedflow.shared.domain.readingstats.ReadingSource
import com.prof18.feedflow.shared.domain.readingstats.ReadingStats
import com.prof18.feedflow.shared.domain.readingstats.SharedReadingFolder
import com.prof18.feedflow.shared.domain.readingstats.StatsPeriod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ReadingStatsViewModel internal constructor(
    private val readingLog: ReadingLog,
    private val folder: SharedReadingFolder,
    /** 1 for Monday to 7 for Sunday. */
    private val firstDayOfWeek: () -> Int,
) : ViewModel() {

    private val mutableStats = MutableStateFlow<ReadingStats?>(null)
    val stats = mutableStats.asStateFlow()

    private var source = ReadingSource.FEEDFLOW
    private var period = StatsPeriod.WEEK
    private var offset = 0
    private var loadJob: Job? = null

    /** The view model outlives the page, which starts over with this week in this app whenever it is opened. */
    fun reset() {
        loadJob?.cancel()
        mutableStats.value = null
        source = ReadingSource.FEEDFLOW
        period = StatsPeriod.WEEK
        offset = 0
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableStats.value = readingLog.getStats(source, period, offset, firstDayOfWeek())
        }
    }

    fun selectPeriod(newPeriod: StatsPeriod) {
        period = newPeriod
        offset = 0
        refresh()
    }

    fun selectSource(newSource: ReadingSource) {
        source = newSource
        // The other history can be shorter, which would leave this one at a period before it started
        offset = 0
        refresh()
    }

    fun showEarlier() = move(-1)

    fun showLater() = move(1)

    /** @param uri from the system's folder picker */
    fun chooseFolder(uri: String) = changeFolder {
        folder.choose(uri)
        readingLog.writeToSharedFolder()
    }

    /** Leaves the files where they are. */
    fun stopSharing() = changeFolder { folder.forget() }

    private fun changeFolder(change: suspend () -> Unit) {
        viewModelScope.launch {
            @Suppress("TooGenericExceptionCaught")
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(e) { "Couldn't change the shared folder" }
            }
            refresh()
        }
    }

    private fun move(direction: Int) {
        offset = (offset + direction).coerceAtMost(0)
        refresh()
    }
}

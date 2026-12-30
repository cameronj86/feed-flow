package com.prof18.feedflow.shared.domain.readingstats

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Exchanges reading histories through the [SharedReadingFolder]. */
internal class SharedReadingLogs(
    private val folder: SharedReadingFolder,
    private val logger: Logger,
) {
    private val writeMutex = Mutex()
    private val readMutex = Mutex()

    /** Holds only what is in the folder now, by a key that changes when the file does. */
    private var parsed = emptyMap<SharedReadingFile, ReadingHistory>()

    /** @param history called when it is this write's turn, so the last write has everything */
    suspend fun write(history: suspend (device: String) -> ReadingHistory) {
        if (folder.name == null) return
        writeMutex.withLock {
            catching("Couldn't write the reading history") { folder.write(history(folder.deviceName).toJson()) }
        }
    }

    suspend fun readOthers(): OtherReadingLogs = readMutex.withLock {
        val folderName = folder.name ?: return@withLock OtherReadingLogs(emptyList(), status = null)
        val files = catching("Couldn't open the shared folder") {
            val ownFileName = folder.ownFileName()
            folder.list().filter { it.name.isReadingHistory() && it.name != ownFileName }.sortedBy { it.name }
        } ?: return@withLock OtherReadingLogs(emptyList(), SharedReadingStatus(folderName, isAvailable = false))

        val histories = files.associateWith { file ->
            parsed[file]?.takeIf { file.modifiedAt != null }
                ?: catching("Couldn't read a shared reading history") { ReadingHistory.fromJson(folder.read(file)) }
        }
        parsed = buildMap { histories.forEach { (file, history) -> if (history != null) put(file, history) } }

        OtherReadingLogs(
            histories = parsed.values.toList(),
            status = SharedReadingStatus(
                folder = folderName,
                isAvailable = true,
                files = parsed.keys.map { it.name },
                unreadableFiles = (files - parsed.keys).map { it.name },
            ),
        )
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> catching(message: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.e(e) { message }
        null
    }

    /** The folder can be used for other things too. */
    private fun String.isReadingHistory(): Boolean =
        endsWith(".json", ignoreCase = true) && PREFIXES.any { startsWith(it, ignoreCase = true) }

    private companion object {
        val PREFIXES = listOf(ReadingHistory.APP_JOEY, ReadingHistory.APP_FEEDFLOW)
    }
}

internal class OtherReadingLogs(val histories: List<ReadingHistory>, val status: SharedReadingStatus?)

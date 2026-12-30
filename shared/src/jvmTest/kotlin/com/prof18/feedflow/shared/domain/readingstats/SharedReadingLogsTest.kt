package com.prof18.feedflow.shared.domain.readingstats

import com.prof18.feedflow.shared.test.testLogger
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SharedReadingLogsTest {
    private val folder = FakeSharedReadingFolder()
    private val logs = SharedReadingLogs(folder, testLogger)

    @Test
    fun `only readable histories of others count, and broken ones are named`() = runTest {
        folder.choose("db")
        folder.files += mapOf(
            FakeSharedReadingFolder.OWN_FILE to history(),
            "joey-tablet.json" to history(),
            "feedflow-phone-aaaaaa.json" to history(),
            "joey-half-written.json" to history().dropLast(5),
            "joey-from-the-future.json" to history(version = 2),
            "bookmarks.json" to "[]",
            "joey-notes.txt" to "",
        )

        val others = logs.readOthers()
        assertEquals(2, others.histories.size)
        assertEquals(
            SharedReadingStatus(
                folder = "db",
                isAvailable = true,
                files = listOf("feedflow-phone-aaaaaa.json", "joey-tablet.json"),
                unreadableFiles = listOf("joey-from-the-future.json", "joey-half-written.json"),
            ),
            others.status,
        )
    }

    @Test
    fun `a file is only read again after it changed`() = runTest {
        folder.choose("db")
        folder.files["joey-tablet.json"] = history(exportedAt = 1)
        logs.readOthers()
        logs.readOthers()
        assertEquals(1, folder.reads)

        folder.files["joey-tablet.json"] = history(exportedAt = 2)
        assertEquals(2, logs.readOthers().histories.single().exportedAt)
        assertEquals(2, folder.reads)
    }

    private fun history(version: Int = 1, exportedAt: Long = 1) =
        ReadingHistory(version = version, exportedAt = exportedAt, sessions = emptyList(), events = emptyList()).toJson()
}

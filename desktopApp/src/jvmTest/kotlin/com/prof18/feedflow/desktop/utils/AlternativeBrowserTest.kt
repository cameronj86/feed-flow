package com.prof18.feedflow.desktop.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlternativeBrowserTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `the app chooser gets the link as one argument and asks for an app`() = runBlocking {
        assumeTrue(File("/bin/sh").exists())
        val log = File(folder.root, "arguments")
        val command = listOf("/bin/sh", "-c", "printf '%s\\n' \"\$@\" > '${log.path}'", "sh")

        assertTrue(openWithAppChooser("https://example.com/a?b=1&c=it's", Dispatchers.IO, command))

        assertEquals(listOf("https://example.com/a?b=1&c=it's", "{'ask': <true>}"), log.readLines())
    }

    @Test
    fun `a chooser that fails or is missing reports it`() = runBlocking {
        assumeTrue(File("/bin/sh").exists())
        assertFalse(openWithAppChooser(URL, Dispatchers.IO, listOf("/bin/sh", "-c", "exit 1")))
        assertFalse(openWithAppChooser(URL, Dispatchers.IO, listOf("/no/such/command")))
        assertFalse(openWithCommand(URL, listOf("/no/such/command"), Dispatchers.IO))
    }

    private companion object {
        const val URL = "https://example.com"
    }
}

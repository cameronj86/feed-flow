package com.prof18.feedflow.desktop.controls

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.prof18.feedflow.core.utils.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ControlsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `defaults cover the vim keys, taps and swipes`() {
        val controls = Controls.Default
        assertEquals(emptyList(), controls.problems)
        assertEquals(ControlAction.Down, controls.listKeys['j'])
        assertEquals(ControlAction.PageDown, controls.readerKeys['j'])
        assertEquals(ControlAction.None, controls.readerKeys['l'])
        assertEquals(ControlAction.OpenInAlternativeBrowser, controls.readerKeys['B'])
        assertNull(controls.readerKeys['b'])
        assertEquals(ControlAction.PageUp, controls.readerTaps[TapZone.Left])
        assertEquals(ControlAction.NextArticle, controls.readerSwipes[SwipeDirection.Right])
        assertEquals(ControlAction.PreviousArticle, controls.readerSwipes[SwipeDirection.Left])
        assertEquals(emptyList(), controls.alternativeBrowser)
    }

    @Test
    fun `file entries replace defaults and unreadable ones are reported`() {
        val controls = parseControls(
            """
            reader.key.j = next_article
            reader.key.x = delete
            reader.tap.left = nonsense
            reader.key.jj = back
            browser.alternative = firefox --private-window
            """.trimIndent(),
        )
        assertEquals(ControlAction.NextArticle, controls.readerKeys['j'])
        assertEquals(ControlAction.DeleteArticle, controls.readerKeys['x'])
        assertEquals(ControlAction.PageUp, controls.readerKeys['k'])
        assertEquals(ControlAction.PageUp, controls.readerTaps[TapZone.Left])
        assertEquals(listOf("firefox", "--private-window"), controls.alternativeBrowser)
        assertEquals(listOf("reader.key.jj = back", "reader.tap.left = nonsense"), controls.problems)
    }

    @Test
    fun `repository writes the defaults once and reads later edits`() = runBlocking {
        val file = File(folder.root, "feedflow/controls.conf")
        val repository = ControlsRepository(TestDispatchers, file)
        repository.reload()
        assertEquals(DEFAULT_CONTROLS_FILE, file.readText())
        file.writeText("list.key.j = up")
        repository.reload()
        assertEquals("list.key.j = up", file.readText())
        assertEquals(ControlAction.Up, repository.controls.value.listKeys['j'])
    }

    @Test
    fun `tap zones split the article and a corner set to none falls back to its side`() {
        val size = IntSize(width = 900, height = 1000)
        val taps = Controls.Default.readerTaps
        assertEquals(ControlAction.PageUp, taps.actionAt(Offset(100f, 500f), size))
        assertNull(taps.actionAt(Offset(450f, 500f), size))
        assertEquals(ControlAction.PageDown, taps.actionAt(Offset(800f, 500f), size))
        assertEquals(ControlAction.ToggleBookmark, taps.actionAt(Offset(880f, 20f), size))
        assertEquals(ControlAction.PageDown, taps.actionAt(Offset(880f, 990f), size))
    }

    @Test
    fun `a sideways drag is a swipe and a vertical one scrolls`() {
        val drag = TouchDrag()
        drag.begin()
        assertTrue(drag.move(200f, horizontal = false))
        assertNull(drag.end())

        assertFalse(drag.move(-100f, horizontal = true))
        assertFalse(drag.move(5f, horizontal = false))
        assertEquals(SwipeDirection.Right, drag.end())

        drag.move(100f, horizontal = true)
        assertEquals(SwipeDirection.Left, drag.end())

        drag.move(20f, horizontal = true)
        assertNull(drag.end())
    }

    private object TestDispatchers : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
    }
}

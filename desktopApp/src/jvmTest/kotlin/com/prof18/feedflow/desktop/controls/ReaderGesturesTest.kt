package com.prof18.feedflow.desktop.controls

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import org.junit.Test
import java.awt.event.InputEvent
import java.awt.event.MouseWheelEvent
import javax.swing.JPanel
import kotlin.test.assertEquals

@OptIn(ExperimentalComposeUiApi::class)
class ReaderGesturesTest {
    private val scrollState = ScrollState(0)
    private val taps = mutableListOf<Offset>()
    private val swipes = mutableListOf<SwipeDirection>()
    private var buttonClicks = 0

    @Test
    fun `a finger drag moves the article by the same distance`() = scene {
        touch(TOUCH_BEGIN, 1.0)
        repeat(5) { touch(TOUCH_UPDATE, 10.0) }
        touch(TOUCH_END, 1.0)
        assertEquals(50, scrollState.value)
        assertEquals(emptyList(), swipes)
    }

    @Test
    fun `a sideways finger drag swipes without scrolling`() = scene {
        touch(TOUCH_BEGIN, 1.0)
        repeat(12) { touch(TOUCH_UPDATE, -10.0, horizontal = true) }
        touch(TOUCH_END, 1.0)
        assertEquals(0, scrollState.value)
        assertEquals(listOf(SwipeDirection.Right), swipes)
    }

    @Test
    fun `a click on text is a tap but a drag or a button is not`() = scene {
        click(Offset(20f, 100f))
        assertEquals(listOf(Offset(20f, 100f)), taps)

        click(Offset(20f, 100f), release = Offset(90f, 140f))
        assertEquals(1, taps.size)

        click(Offset(20f, 20f))
        assertEquals(1, buttonClicks)
        assertEquals(1, taps.size)
    }

    private fun scene(test: ImageComposeScene.() -> Unit) = ImageComposeScene(width = 400, height = 300) {
        val claims = ReaderTapClaims()
        CompositionLocalProvider(LocalReaderTapClaims provides claims) {
            Box(Modifier.fillMaxSize().readerTaps(claims) { position, _ -> taps += position }) {
                Column(Modifier.fillMaxSize().touchScroll(scrollState, swipes::add).verticalScroll(scrollState)) {
                    Box(Modifier.fillMaxWidth().height(40.dp).claimsReaderTaps().clickable { buttonClicks++ })
                    SelectionContainer {
                        Column { repeat(40) { BasicText("Line $it", Modifier.fillMaxWidth().height(40.dp)) } }
                    }
                }
            }
        }
    }.use {
        it.render()
        it.test()
    }

    private fun ImageComposeScene.touch(type: Int, distance: Double, horizontal: Boolean = false) {
        val event = MouseWheelEvent(
            JPanel(), MouseWheelEvent.MOUSE_WHEEL, 0L, if (horizontal) InputEvent.SHIFT_DOWN_MASK else 0,
            100, 100, 100, 100, 0, false, type, 1, distance.toInt(), distance,
        )
        sendPointerEvent(
            eventType = PointerEventType.Scroll,
            position = Offset(100f, 100f),
            scrollDelta = if (horizontal) Offset(distance.toFloat(), 0f) else Offset(0f, distance.toFloat()),
            nativeEvent = event,
        )
        render()
    }

    private fun ImageComposeScene.click(press: Offset, release: Offset = press) {
        sendPointerEvent(PointerEventType.Move, press)
        sendPointerEvent(PointerEventType.Press, press, button = PointerButton.Primary)
        if (release != press) sendPointerEvent(PointerEventType.Move, release)
        sendPointerEvent(PointerEventType.Release, release, button = PointerButton.Primary)
        render()
    }
}

package com.prof18.feedflow.android.readermode

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderStatsOverlayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `back closes the stats and leaves the article where it was`() {
        var isVisible by mutableStateOf(true)
        compose.setContent {
            Box {
                Text("Article")
                ReaderStatsOverlay(isVisible, onClose = { isVisible = false }) { Text("Stats") }
            }
        }
        compose.onNodeWithText("Stats").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        compose.onNodeWithText("Stats").assertDoesNotExist()
        compose.onNodeWithText("Article").assertExists()
        assertFalse(compose.activity.isFinishing)
    }
}

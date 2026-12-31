package com.prof18.feedflow.android.readermode

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.prof18.feedflow.android.feedverification.InternetGrantedFeedFlowApp
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderFontFamily
import com.prof18.feedflow.core.model.ReaderGestureSettings
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.core.model.ReaderModeState
import com.prof18.feedflow.core.model.ThemeMode
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = InternetGrantedFeedFlowApp::class)
class ReaderModeScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf<ReaderModeState>(ReaderModeState.Loading)
    private var gestureSettings by mutableStateOf(ReaderGestureSettings())
    private var saveToJoey by mutableStateOf<SaveToJoey?>(null)

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `an article that loads while the reader is open is shown with Joey installed`() {
        saveToJoey = { _, _ -> }
        showReader()

        showArticle("first")
        update { state = ReaderModeState.Loading }
        showArticle("second")
    }

    @Test
    fun `an open article stays when Joey is found or removed`() {
        showReader()
        showArticle("first")

        update { saveToJoey = { _, _ -> } }
        update { saveToJoey = null }
    }

    private fun showArticle(id: String) {
        update { state = article(id) }
        // Recomposes the whole screen, which is where state in the wrong place shows
        update { gestureSettings = gestureSettings.copy(isTapZonesEnabled = !gestureSettings.isTapZonesEnabled) }
    }

    private fun update(block: () -> Unit) {
        compose.runOnUiThread(block)
        compose.waitForIdle()
    }

    private fun showReader() {
        compose.setContent {
            CompositionLocalProvider(LocalSaveToJoey provides saveToJoey) {
                ReaderModeScreen(
                    readerModeState = state,
                    fontSize = 16,
                    themeMode = ThemeMode.LIGHT,
                    onUpdateFontSize = {},
                    lineHeight = 24,
                    onUpdateLineHeight = {},
                    titleFontSize = 24,
                    onUpdateTitleFontSize = {},
                    headlineFont = ReaderFontFamily.SYSTEM,
                    bodyFont = ReaderFontFamily.SYSTEM,
                    onUpdateHeadlineFont = {},
                    onUpdateBodyFont = {},
                    onBookmarkClick = { _, _ -> },
                    navigateBack = {},
                    canNavigatePrevious = false,
                    canNavigateNext = false,
                    onNavigateToPrevious = {},
                    onNavigateToNext = {},
                    onToggleContentSource = {},
                    gestureSettings = gestureSettings,
                )
            }
        }
        compose.waitForIdle()
    }

    private fun article(id: String) = ReaderModeState.Success(
        ReaderModeData(
            id = FeedItemId(id),
            title = id,
            content = "<p>Text</p>",
            url = "https://example.com/$id",
            baseUrl = "https://example.com",
            fontSize = 16,
            lineHeight = 24,
            isBookmarked = false,
        ),
    )
}

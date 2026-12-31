package com.prof18.feedflow.android.readermode

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import co.touchlab.kermit.platformLogWriter
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.core.model.ReaderModeData
import com.prof18.feedflow.core.utils.AppConfig
import com.prof18.feedflow.core.utils.AppEnvironment
import com.prof18.feedflow.shared.di.initKoin
import com.prof18.feedflow.shared.domain.readingstats.ReadingViewport
import com.prof18.feedflow.shared.presentation.ReadingStatsViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent.get
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Runs the real log, so it also covers its Koin setup and Android database. */
@RunWith(RobolectricTestRunner::class)
class TrackReadingEffectTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        initKoin(
            appConfig = AppConfig(
                appEnvironment = AppEnvironment.Debug,
                isLoggingEnabled = false,
                isDropboxSyncEnabled = false,
                isGoogleDriveSyncEnabled = false,
                isIcloudSyncEnabled = false,
                appVersion = "1.0.0",
                platformName = "Test",
                platformVersion = "1.0.0",
            ),
            crashReportingLogWriter = platformLogWriter(),
            modules = listOf(module { single<Context> { ApplicationProvider.getApplicationContext() } }),
        )
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `leaving the reader saves what was read`() {
        var isReading by mutableStateOf(true)
        var viewport by mutableStateOf<ReadingViewport?>(null)
        compose.setContent {
            if (isReading) TrackReadingEffect(article, isPaused = false, viewport = { viewport })
        }

        // The page has no height until it is laid out
        passPollInterval()
        viewport = ReadingViewport(top = 0.0, bottom = 1.0)
        passPollInterval()
        // Sessions under five seconds are dropped, and their length is measured in real time
        Thread.sleep(5_100)
        isReading = false
        passPollInterval()

        val viewModel = get<ReadingStatsViewModel>(ReadingStatsViewModel::class.java)
        viewModel.refresh()
        compose.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.stats.value != null
        }
        val report = viewModel.stats.value?.report
        assertEquals(1, report?.articles)
        assertEquals(5, report?.words)
        assertEquals("example.com", report?.sites?.single()?.name)
    }

    private fun passPollInterval() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private val article = ReaderModeData(
        id = FeedItemId("id"),
        title = "Title",
        content = "<p>Five words in this article</p>",
        url = "https://example.com/article",
        baseUrl = "https://example.com",
        fontSize = 16,
        lineHeight = 24,
        isBookmarked = false,
    )
}

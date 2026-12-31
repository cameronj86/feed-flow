package com.prof18.feedflow.android.readermode

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.prof18.feedflow.android.ui.theme.FeedFlowTheme
import com.prof18.feedflow.android.ui.utils.ProvideFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.rememberFeedFlowStrings
import com.prof18.feedflow.core.model.ReaderFooterStat
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderFooterContentTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the footer shows what is read, the time left and both stats`() {
        var taps = 0
        compose.setContent {
            FeedFlowTheme {
                ProvideFeedFlowStrings(rememberFeedFlowStrings()) {
                    ReaderFooterContent(
                        progress = 0.37f,
                        words = 1_400,
                        stats = persistentListOf(
                            FooterStat(ReaderFooterStat.ARTICLES_TODAY, value = 3),
                            FooterStat(ReaderFooterStat.WORDS_TODAY, value = 5_200),
                        ),
                        onClick = { taps++ },
                    )
                }
            }
        }

        compose.onNodeWithText("37% read · 4 min left").assertIsDisplayed()
        compose.onNodeWithText("3 today · 5,200 words today").assertIsDisplayed()

        compose.onNodeWithTag(ReaderModeE2eIds.FOOTER).performClick()
        assertEquals(1, taps)
    }
}

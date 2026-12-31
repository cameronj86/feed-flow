package com.prof18.feedflow.desktop.accounts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.prof18.feedflow.core.model.NetworkFailure
import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.core.model.SyncAccounts
import com.prof18.feedflow.desktop.ui.LocalFeedFlowStrings
import com.prof18.feedflow.desktop.ui.components.FeedFlowTheme
import com.prof18.feedflow.i18n.EnFeedFlowStrings
import com.prof18.feedflow.shared.presentation.model.ServerAccountError
import com.prof18.feedflow.shared.presentation.model.ServerLoginField
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CertificateTrustDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private val fake = FakeDesktopAccount(SyncAccounts.FRESH_RSS)

    @Test
    fun `trusting the certificate stores it and signs in again with the same credentials`() {
        rejectCertificate()
        rule.onNodeWithTag("confirmation-title").assertTextEquals(EnFeedFlowStrings.serverCertificateTrustTitle)
        rule.onNodeWithText(
            EnFeedFlowStrings.serverCertificateTrustMessage(
                CERTIFICATE.server,
                CERTIFICATE.issuedTo,
                CERTIFICATE.sha256Fingerprint,
            ),
        ).assertExists()

        press(EnFeedFlowStrings.serverCertificateTrustButton)

        rule.onNodeWithTag("confirmation-title").assertDoesNotExist()
        assertEquals(CERTIFICATE, fake.trustedCertificate)
        assertEquals(
            listOf(FakeDesktopAccount.ENDPOINT, FakeDesktopAccount.USERNAME, FakeDesktopAccount.PASSWORD),
            fake.submittedCredentials,
        )
    }

    @Test
    fun `cancelling trusts nothing and keeps the form with its error`() {
        rejectCertificate()

        press(EnFeedFlowStrings.cancelButton)

        rule.onNodeWithTag("confirmation-title").assertDoesNotExist()
        rule.onNodeWithTag("account-server-error")
            .assertTextEquals(EnFeedFlowStrings.serverCertificateNotTrustedMessage)
        assertNull(fake.trustedCertificate)
        assertNull(fake.submittedCredentials)
    }

    private fun rejectCertificate() {
        rule.setContent {
            CompositionLocalProvider(LocalFeedFlowStrings provides EnFeedFlowStrings) {
                FeedFlowTheme(darkTheme = false, useOledTheme = false) { AccountTestContent(fake) }
            }
        }
        rule.runOnIdle {
            fake.populateDraft()
            fake.draft.onServerAccountError(
                ServerAccountError.Login(
                    NetworkFailure.UntrustedCertificate(CERTIFICATE),
                    ServerLoginField.ServerUrl,
                ),
                SyncAccounts.FRESH_RSS,
                EnFeedFlowStrings,
            )
        }
        rule.waitForIdle()
    }

    private fun press(label: String) {
        rule.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.waitForIdle()
    }

    private companion object {
        val CERTIFICATE = ServerCertificate(
            server = "rss.lan:443",
            issuedTo = "CN=rss.lan",
            sha256Fingerprint = "AB:CD:EF",
        )
    }
}

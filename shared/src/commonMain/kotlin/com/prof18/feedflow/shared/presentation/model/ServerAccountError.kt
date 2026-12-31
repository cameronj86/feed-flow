package com.prof18.feedflow.shared.presentation.model

import com.prof18.feedflow.core.model.BazquxLoginFailure
import com.prof18.feedflow.core.model.DataNotFound
import com.prof18.feedflow.core.model.Failure
import com.prof18.feedflow.core.model.NetworkFailure
import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.core.model.SyncAccounts
import com.prof18.feedflow.i18n.FeedFlowStrings

sealed class ServerAccountError {
    abstract val failure: Failure

    data class Login(
        override val failure: Failure,
        val field: ServerLoginField?,
    ) : ServerAccountError()

    data class Sync(override val failure: Failure) : ServerAccountError()
}

/** The certificate the user can review and trust, when that is why the login failed. */
fun ServerAccountError.Login.untrustedCertificate(): ServerCertificate? =
    (failure as? NetworkFailure.UntrustedCertificate)?.certificate

enum class ServerLoginField { ServerUrl, Credentials }

internal fun Failure.loginField(account: SyncAccounts): ServerLoginField? = when (this) {
    NetworkFailure.Unauthorised -> ServerLoginField.Credentials
    DataNotFound, NetworkFailure.NoConnection, is NetworkFailure.UntrustedCertificate ->
        ServerLoginField.ServerUrl.takeIf { account.hasServerUrl() }
    else -> null
}

fun FeedFlowStrings.serverAccountErrorMessage(
    error: ServerAccountError,
    account: SyncAccounts,
): String = when (val failure = error.failure) {
    NetworkFailure.Unauthorised -> wrongCredentialsErrorMessage
    is NetworkFailure.UntrustedCertificate ->
        // The forms with a server URL offer to trust the certificate
        if (failure.certificate != null && account.hasServerUrl()) {
            serverCertificateNotTrustedMessage
        } else {
            serverCertificateErrorMessage
        }
    NetworkFailure.NoConnection ->
        // After the login there is no URL field left to check
        if (error is ServerAccountError.Login && account.hasServerUrl()) {
            serverUnreachableErrorMessage
        } else {
            serverUnreachableNoUrlErrorMessage
        }
    DataNotFound -> if (account.hasServerUrl()) wrongUrlErrorMessage else genericErrorMessage
    NetworkFailure.BadToken ->
        if (account == SyncAccounts.MINIFLUX) minifluxBadTokenErrorMessage else genericErrorMessage
    BazquxLoginFailure.YearSubscriptionExpired -> bazquxLoginSubscriptionExpired
    BazquxLoginFailure.FreeTrialExpired -> bazquxLoginFreeTrialExpired
    else -> genericErrorMessage
}

private fun SyncAccounts.hasServerUrl(): Boolean =
    this == SyncAccounts.FRESH_RSS || this == SyncAccounts.MINIFLUX

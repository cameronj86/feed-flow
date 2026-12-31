package com.prof18.feedflow.feedsync.networkcore

import com.prof18.feedflow.core.model.NetworkFailure
import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted

internal actual fun Throwable.untrustedCertificateFailure(): NetworkFailure.UntrustedCertificate? =
    NetworkFailure.UntrustedCertificate()
        .takeIf { (this as? DarwinHttpRequestException)?.origin?.code in certificateErrorCodes }

private val certificateErrorCodes = setOf(
    NSURLErrorServerCertificateHasBadDate,
    NSURLErrorServerCertificateUntrusted,
    NSURLErrorServerCertificateHasUnknownRoot,
    NSURLErrorServerCertificateNotYetValid,
)

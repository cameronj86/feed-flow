package com.prof18.feedflow.feedsync.networkcore

import com.prof18.feedflow.core.model.NetworkFailure
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException

internal actual fun Throwable.untrustedCertificateFailure(): NetworkFailure.UntrustedCertificate? =
    generateSequence(this) { it.cause }
        .firstOrNull { it is CertificateException || it is SSLPeerUnverifiedException }
        ?.let { NetworkFailure.UntrustedCertificate((it as? RejectedCertificate)?.certificate) }

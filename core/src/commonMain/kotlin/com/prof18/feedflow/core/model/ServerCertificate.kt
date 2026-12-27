package com.prof18.feedflow.core.model

/** A server certificate that failed verification. [server] is `host:port`. */
data class ServerCertificate(
    val server: String,
    val issuedTo: String,
    val sha256Fingerprint: String,
)

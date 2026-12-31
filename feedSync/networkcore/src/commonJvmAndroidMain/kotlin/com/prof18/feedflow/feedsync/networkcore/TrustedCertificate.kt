package com.prof18.feedflow.feedsync.networkcore

import com.prof18.feedflow.core.model.ServerCertificate
import okhttp3.OkHttpClient
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

/**
 * Keeps the normal certificate checks, and accepts what they reject only when the server presents exactly
 * the certificate the user trusted for that host and port. The trust also covers the host name, because a
 * self-signed certificate often doesn't list the local name it is used with.
 */
fun OkHttpClient.Builder.acceptTrustedCertificate(networkSettings: NetworkSettings): OkHttpClient.Builder {
    val trustManager = TrustedCertificateManager(systemTrustManager(), networkSettings)
    val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
    val defaultVerifier = OkHttpClient().hostnameVerifier
    return sslSocketFactory(sslContext.socketFactory, trustManager)
        .hostnameVerifier(TrustedCertificateHostnameVerifier(defaultVerifier, networkSettings))
}

/** Lets a rejected certificate travel with the exception up to the sign-in form. */
internal interface RejectedCertificate {
    val certificate: ServerCertificate
}

private class RejectedCertificateException(
    override val certificate: ServerCertificate,
    cause: CertificateException,
) : CertificateException(cause), RejectedCertificate

private class RejectedHostnameException(
    override val certificate: ServerCertificate,
) : SSLPeerUnverifiedException("The certificate is not valid for ${certificate.server}"), RejectedCertificate

private class TrustedCertificateManager(
    private val delegate: X509ExtendedTrustManager,
    private val networkSettings: NetworkSettings,
) : X509ExtendedTrustManager() {

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) {
        try {
            delegate.checkServerTrusted(chain, authType, socket)
        } catch (e: CertificateException) {
            val session = (socket as? SSLSocket)?.handshakeSession ?: throw e
            val certificate = chain.first().toServerCertificate(session)
            if (!networkSettings.isCertificateTrusted(certificate)) {
                throw RejectedCertificateException(certificate, e)
            }
        }
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
        delegate.checkServerTrusted(chain, authType, engine)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
        delegate.checkServerTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) =
        delegate.checkClientTrusted(chain, authType, socket)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
        delegate.checkClientTrusted(chain, authType, engine)

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        delegate.checkClientTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
}

private class TrustedCertificateHostnameVerifier(
    private val delegate: HostnameVerifier,
    private val networkSettings: NetworkSettings,
) : HostnameVerifier {

    override fun verify(hostname: String, session: SSLSession): Boolean {
        if (delegate.verify(hostname, session)) return true
        val certificate = (session.peerCertificates.first() as X509Certificate).toServerCertificate(session)
        if (networkSettings.isCertificateTrusted(certificate)) return true
        // Returning false makes OkHttp throw the same exception type, but without the certificate
        throw RejectedHostnameException(certificate)
    }
}

private fun systemTrustManager(): X509ExtendedTrustManager =
    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers
        .filterIsInstance<X509ExtendedTrustManager>()
        .first()

private fun X509Certificate.toServerCertificate(session: SSLSession) = ServerCertificate(
    server = "${session.peerHost}:${session.peerPort}",
    issuedTo = subjectX500Principal.name,
    sha256Fingerprint = MessageDigest.getInstance("SHA-256").digest(encoded)
        .joinToString(":") { "%02X".format(Locale.ROOT, it) },
)

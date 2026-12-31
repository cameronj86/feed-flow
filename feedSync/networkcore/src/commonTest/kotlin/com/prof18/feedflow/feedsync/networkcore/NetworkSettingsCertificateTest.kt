package com.prof18.feedflow.feedsync.networkcore

import com.prof18.feedflow.core.model.ServerCertificate
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkSettingsCertificateTest {

    private val settings = NetworkSettings(MapSettings())
    private val certificate = ServerCertificate("rss.lan:443", issuedTo = "CN=rss.lan", sha256Fingerprint = "AB:CD")

    @Test
    fun `the default HTTPS port matches with and without being written`() {
        settings.trustCertificate(certificate)

        assertTrue(settings.hasTrustedCertificate("rss.lan"))
        assertTrue(settings.hasTrustedCertificate("rss.lan:443"))
        assertFalse(settings.hasTrustedCertificate("rss.lan:8443"))
        assertFalse(settings.hasTrustedCertificate("other.lan"))
    }

    @Test
    fun `only the exact certificate of that server is trusted until the account is removed`() {
        settings.trustCertificate(certificate)

        assertTrue(settings.isCertificateTrusted(certificate))
        assertFalse(settings.isCertificateTrusted(certificate.copy(sha256Fingerprint = "EF:01")))
        assertFalse(settings.isCertificateTrusted(certificate.copy(server = "other.lan:443")))

        settings.deleteAll()
        assertFalse(settings.isCertificateTrusted(certificate))
        assertFalse(settings.hasTrustedCertificate("rss.lan"))
    }
}

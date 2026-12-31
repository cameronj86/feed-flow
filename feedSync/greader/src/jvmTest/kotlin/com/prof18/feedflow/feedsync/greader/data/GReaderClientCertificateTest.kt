package com.prof18.feedflow.feedsync.greader.data

import co.touchlab.kermit.Logger
import com.prof18.feedflow.core.model.DataResult
import com.prof18.feedflow.core.model.NetworkFailure
import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.core.utils.AppEnvironment
import com.prof18.feedflow.core.utils.DispatcherProvider
import com.prof18.feedflow.feedsync.networkcore.NetworkSettings
import com.russhwolf.settings.MapSettings
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class GReaderClientCertificateTest {

    private val directory = Files.createTempDirectory("certificate-test").toFile()
    private val servers = mutableListOf<HttpsServer>()
    private val settings = NetworkSettings(MapSettings())
    private val client = GReaderClient(
        logger = Logger.withTag("GReaderClientCertificateTest"),
        networkSettings = settings,
        appEnvironment = AppEnvironment.Release,
        dispatcherProvider = TestDispatchers,
        appVersion = "test",
    )

    @AfterTest
    fun cleanup() {
        servers.forEach { it.stop(0) }
        directory.deleteRecursively()
    }

    @Test
    fun `a self-signed certificate is refused and described until it is trusted`() = runBlocking<Unit> {
        val keyStore = createKeyStore("CN=localhost", "-ext", "san=dns:localhost")
        val port = startServer(keyStore)

        val rejected = login(port).rejectedCertificate()

        assertEquals(ServerCertificate("localhost:$port", "CN=localhost", keyStore.fingerprint()), rejected)

        settings.trustCertificate(rejected)
        assertIs<DataResult.Success<String>>(login(port))

        settings.setSyncUrl(url(port))
        settings.setSyncPwd("token")
        assertIs<DataResult.Success<*>>(client.getFeedSourcesAndCategories())
    }

    @Test
    fun `trusting a certificate also accepts a host name it does not list`() = runBlocking<Unit> {
        val port = startServer(createKeyStore("CN=other.lan", "-ext", "san=dns:other.lan"))

        settings.trustCertificate(login(port).rejectedCertificate())

        assertIs<DataResult.Success<String>>(login(port))
    }

    @Test
    fun `a certificate from a known issuer for another host name can be reviewed and trusted`() = runBlocking<Unit> {
        val keyStore = createKeyStore("CN=other.lan", "-ext", "san=dns:other.lan")
        val port = startServer(keyStore)

        withSystemTrustStore(keyStore) {
            settings.trustCertificate(login(port).rejectedCertificate())
            assertIs<DataResult.Success<String>>(login(port))
        }
    }

    @Test
    fun `the trust does not cover another certificate or another server`() = runBlocking<Unit> {
        val trusted = createKeyStore("CN=localhost", "-ext", "san=dns:localhost")
        val port = startServer(trusted)
        settings.trustCertificate(login(port).rejectedCertificate())

        val otherServerPort = startServer(trusted)
        login(otherServerPort).rejectedCertificate()

        servers.first().stop(0)
        startServer(createKeyStore("CN=localhost", "-ext", "san=dns:localhost"), port)
        login(port).rejectedCertificate()
    }

    @Test
    fun `disconnecting forgets the trusted certificate`() = runBlocking<Unit> {
        val port = startServer(createKeyStore("CN=localhost", "-ext", "san=dns:localhost"))
        settings.trustCertificate(login(port).rejectedCertificate())
        assertIs<DataResult.Success<String>>(login(port))

        settings.deleteAll()

        login(port).rejectedCertificate()
    }

    private suspend fun login(port: Int) = client.login("user", "password", url(port))

    private fun url(port: Int) = "https://localhost:$port/api/greader.php"

    private fun DataResult<String>.rejectedCertificate(): ServerCertificate {
        val failure = assertIs<DataResult.Error>(this).failure
        return assertNotNull(assertIs<NetworkFailure.UntrustedCertificate>(failure).certificate)
    }

    private fun createKeyStore(subject: String, vararg options: String): File {
        val file = File.createTempFile("server", ".p12", directory).apply { delete() }
        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path,
            "-genkeypair", "-alias", "server", "-keyalg", "EC", "-dname", subject,
            "-storetype", "PKCS12", "-keystore", file.path, "-storepass", PASSWORD,
            *options,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(0, process.waitFor(), output)
        return file
    }

    private fun File.load(): KeyStore =
        KeyStore.getInstance("PKCS12").apply { inputStream().use { load(it, PASSWORD.toCharArray()) } }

    private fun File.fingerprint(): String =
        MessageDigest.getInstance("SHA-256").digest(load().getCertificate("server").encoded)
            .joinToString(":") { "%02X".format(it) }

    private fun startServer(keyStore: File, port: Int = 0): Int {
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore.load(), PASSWORD.toCharArray()) }
            .keyManagers
        val sslContext = SSLContext.getInstance("TLS").apply { init(keyManagers, null, null) }
        val server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0)
        server.httpsConfigurator = HttpsConfigurator(sslContext)
        server.createContext("/") { exchange ->
            val isLogin = exchange.requestURI.path.endsWith("ClientLogin")
            val body = (if (isLogin) "Auth=token" else """{"subscriptions":[]}""").toByteArray()
            exchange.responseHeaders.add("Content-Type", if (isLogin) "text/plain" else "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        servers += server
        return server.address.port
    }

    private inline fun withSystemTrustStore(keyStore: File, block: () -> Unit) {
        // Holds the certificate alone: a store with its private key is not read as a trust anchor
        val trustStore = File(directory, "trust.p12")
        KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setCertificateEntry("server", keyStore.load().getCertificate("server"))
            trustStore.outputStream().use { store(it, PASSWORD.toCharArray()) }
        }
        val properties = mapOf(
            "javax.net.ssl.trustStore" to trustStore.path,
            "javax.net.ssl.trustStoreType" to "PKCS12",
            "javax.net.ssl.trustStorePassword" to PASSWORD,
        )
        val previous = properties.mapValues { System.getProperty(it.key) }
        properties.forEach { (key, value) -> System.setProperty(key, value) }
        try {
            block()
        } finally {
            previous.forEach { (key, value) ->
                if (value == null) System.clearProperty(key) else System.setProperty(key, value)
            }
        }
    }

    private companion object {
        const val PASSWORD = "password"
    }
}

private object TestDispatchers : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Unconfined
    override val default: CoroutineDispatcher = Dispatchers.Unconfined
    override val io: CoroutineDispatcher = Dispatchers.IO
}

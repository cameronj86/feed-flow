package com.prof18.feedflow.android.ui.utils

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import coil3.request.ImageRequest
import com.prof18.feedflow.core.model.NetworkFailure
import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.feedsync.networkcore.NetworkSettings
import com.prof18.feedflow.feedsync.networkcore.createServerHttpClient
import com.prof18.feedflow.feedsync.networkcore.toNetworkFailure
import com.russhwolf.settings.MapSettings
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** Runs on Conscrypt, the TLS implementation of Android, against a real HTTPS server. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.ON)
class TrustedServerCertificateTest {

    private val directory = Files.createTempDirectory("certificate-test").toFile()
    private val networkSettings = NetworkSettings(MapSettings())
    private val servedIcons = AtomicInteger()
    private lateinit var server: HttpsServer

    @Before
    fun startServer() {
        server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            httpsConfigurator = HttpsConfigurator(createSslContext())
            createContext("/icon.png") { exchange ->
                servedIcons.incrementAndGet()
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, PNG_BYTES.size.toLong())
                exchange.responseBody.use { it.write(PNG_BYTES) }
            }
            start()
        }
    }

    @After
    fun stopServer() {
        server.stop(0)
        directory.deleteRecursively()
    }

    @Test
    fun `a self-signed certificate for another name is refused until it is trusted`() = runBlocking {
        assertEquals("Conscrypt", SSLContext.getInstance("TLS").provider.name)
        val rejected = rejectedCertificate()
        assertEquals("localhost:${server.address.port}", rejected.server)
        assertEquals("CN=rss.lan", rejected.issuedTo)

        networkSettings.trustCertificate(rejected)

        createServerHttpClient(networkSettings) {}.use { client ->
            assertArrayEquals(PNG_BYTES, client.get(iconUrl()).bodyAsBytes())
        }
    }

    @Test
    fun `feed icons load from the server once its certificate is trusted`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val imageLoader = coilImageLoader(context, debug = false, networkSettings = networkSettings)
        val request = ImageRequest.Builder(context).data(iconUrl()).build()
        try {
            imageLoader.execute(request)
            assertEquals(0, servedIcons.get())

            networkSettings.trustCertificate(rejectedCertificate())

            // Robolectric cannot decode the image, so this checks that the server was asked for it
            imageLoader.execute(request)
            assertEquals(1, servedIcons.get())
        } finally {
            imageLoader.shutdown()
        }
    }

    private suspend fun rejectedCertificate(): ServerCertificate {
        val failure = createServerHttpClient(networkSettings) {}.use { client ->
            runCatching { client.get(iconUrl()) }.exceptionOrNull()?.toNetworkFailure()
        }
        return checkNotNull((failure as? NetworkFailure.UntrustedCertificate)?.certificate) { "Got $failure" }
    }

    private fun iconUrl() = "https://localhost:${server.address.port}/icon.png"

    private fun createSslContext(): SSLContext {
        val file = File(directory, "server.p12")
        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path,
            "-genkeypair", "-alias", "server", "-keyalg", "RSA", "-dname", "CN=rss.lan",
            "-storetype", "PKCS12", "-keystore", file.path, "-storepass", PASSWORD,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(output, 0, process.waitFor())
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            file.inputStream().use { load(it, PASSWORD.toCharArray()) }
        }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore, PASSWORD.toCharArray()) }
            .keyManagers
        return SSLContext.getInstance("TLS").apply { init(keyManagers, null, null) }
    }

    private companion object {
        const val PASSWORD = "password"
        val PNG_BYTES: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
        )
    }
}

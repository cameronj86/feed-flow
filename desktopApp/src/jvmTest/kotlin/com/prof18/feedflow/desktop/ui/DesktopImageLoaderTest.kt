package com.prof18.feedflow.desktop.ui

import coil3.PlatformContext
import coil3.executeBlocking
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.feedsync.networkcore.NetworkSettings
import com.russhwolf.settings.MapSettings
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DesktopImageLoaderTest {

    @Test
    fun `network requests accept image content`() {
        val receivedAcceptHeader = AtomicReference<String?>()
        val server = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/image") { exchange ->
                receivedAcceptHeader.set(exchange.requestHeaders.getFirst("Accept"))
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, PNG_BYTES.size.toLong())
                exchange.responseBody.use { it.write(PNG_BYTES) }
            }
            start()
        }
        val imageLoader = coilImageLoader(
            context = PlatformContext.INSTANCE,
            debug = false,
            networkSettings = NetworkSettings(MapSettings()),
        )

        try {
            imageLoader.executeBlocking(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data("http://127.0.0.1:${server.address.port}/image")
                    .build(),
            )

            assertEquals("image/*", receivedAcceptHeader.get())
        } finally {
            imageLoader.shutdown()
            server.stop(0)
        }
    }

    @Test
    fun `svg favicons decode into an image`() {
        // On this platform Coil renders SVG through Skia, not the decoder the mobile apps use.
        val server = HttpServer.create(InetSocketAddress(0), 0).apply {
            createContext("/favicon.svg") { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/svg+xml")
                exchange.sendResponseHeaders(200, SVG_BYTES.size.toLong())
                exchange.responseBody.use { it.write(SVG_BYTES) }
            }
            start()
        }
        val imageLoader = coilImageLoader(
            context = PlatformContext.INSTANCE,
            debug = false,
            networkSettings = NetworkSettings(MapSettings()),
        )

        try {
            val result = imageLoader.executeBlocking(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data("http://127.0.0.1:${server.address.port}/favicon.svg")
                    .build(),
            )

            val image = assertIs<SuccessResult>(result).image
            assertEquals(expected = 24, actual = image.width)
            assertEquals(expected = 12, actual = image.height)
        } finally {
            imageLoader.shutdown()
            server.stop(0)
        }
    }

    @Test
    fun `icons load from a server with a trusted self-signed certificate`() {
        val directory = Files.createTempDirectory("image-certificate-test").toFile()
        val keyStore = createKeyStore(directory)
        val server = HttpsServer.create(InetSocketAddress(0), 0).apply {
            httpsConfigurator = HttpsConfigurator(keyStore.toSslContext())
            createContext("/icon") { exchange ->
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, PNG_BYTES.size.toLong())
                exchange.responseBody.use { it.write(PNG_BYTES) }
            }
            start()
        }
        val networkSettings = NetworkSettings(MapSettings())
        val imageLoader = coilImageLoader(
            context = PlatformContext.INSTANCE,
            debug = false,
            networkSettings = networkSettings,
        )
        val request = ImageRequest.Builder(PlatformContext.INSTANCE)
            .data("https://localhost:${server.address.port}/icon")
            .build()

        try {
            assertIs<ErrorResult>(imageLoader.executeBlocking(request))

            networkSettings.trustCertificate(
                ServerCertificate(
                    server = "localhost:${server.address.port}",
                    issuedTo = "CN=rss.lan",
                    sha256Fingerprint = keyStore.fingerprint(),
                ),
            )

            assertIs<SuccessResult>(imageLoader.executeBlocking(request))
        } finally {
            imageLoader.shutdown()
            server.stop(0)
            directory.deleteRecursively()
        }
    }

    private fun createKeyStore(directory: File): KeyStore {
        val file = File(directory, "server.p12")
        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path,
            "-genkeypair", "-alias", "server", "-keyalg", "EC", "-dname", "CN=rss.lan",
            "-storetype", "PKCS12", "-keystore", file.path, "-storepass", KEY_STORE_PASSWORD,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(expected = 0, actual = process.waitFor(), message = output)
        return KeyStore.getInstance("PKCS12").apply {
            file.inputStream().use { load(it, KEY_STORE_PASSWORD.toCharArray()) }
        }
    }

    private fun KeyStore.toSslContext(): SSLContext {
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(this@toSslContext, KEY_STORE_PASSWORD.toCharArray()) }
            .keyManagers
        return SSLContext.getInstance("TLS").apply { init(keyManagers, null, null) }
    }

    private fun KeyStore.fingerprint(): String =
        MessageDigest.getInstance("SHA-256").digest(getCertificate("server").encoded)
            .joinToString(":") { "%02X".format(it) }

    private companion object {
        const val KEY_STORE_PASSWORD = "password"
        val SVG_BYTES: ByteArray =
            """<svg xmlns="http://www.w3.org/2000/svg" width="24" height="12"><rect width="24" height="12" fill="#ff6600"/></svg>"""
                .toByteArray()

        val PNG_BYTES: ByteArray = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
        )
    }
}

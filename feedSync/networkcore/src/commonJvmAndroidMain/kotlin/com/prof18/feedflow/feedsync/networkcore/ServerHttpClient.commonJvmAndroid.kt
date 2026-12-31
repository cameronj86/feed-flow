package com.prof18.feedflow.feedsync.networkcore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp

actual fun createServerHttpClient(
    networkSettings: NetworkSettings,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(OkHttp) {
    engine {
        config { acceptTrustedCertificate(networkSettings) }
    }
    configure()
}

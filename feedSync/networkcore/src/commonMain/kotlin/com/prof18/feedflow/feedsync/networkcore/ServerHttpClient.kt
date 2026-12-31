package com.prof18.feedflow.feedsync.networkcore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * A client for a server the user typed in. On desktop and Android it also accepts the certificate the user chose to
 * trust, see [NetworkSettings.trustCertificate].
 */
expect fun createServerHttpClient(
    networkSettings: NetworkSettings,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient

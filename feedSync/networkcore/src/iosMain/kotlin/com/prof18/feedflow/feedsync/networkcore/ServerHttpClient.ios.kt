package com.prof18.feedflow.feedsync.networkcore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

actual fun createServerHttpClient(
    networkSettings: NetworkSettings,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient = HttpClient(configure)

package com.prof18.feedflow.desktop.ui

import coil3.ImageLoader
import coil3.Uri
import coil3.fetch.Fetcher
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import com.prof18.feedflow.feedsync.networkcore.NetworkSettings
import com.prof18.feedflow.feedsync.networkcore.acceptTrustedCertificate
import okhttp3.OkHttpClient

/**
 * FreshRSS serves the feed icons itself, so they need the certificate the user trusted at sign-in. Images
 * from every other server fall through to the default fetcher.
 */
internal class TrustedServerImageFetcherFactory(
    private val networkSettings: NetworkSettings,
) : Fetcher.Factory<Uri> {
    private val networkFetcherFactory = OkHttpNetworkFetcherFactory(
        callFactory = { OkHttpClient.Builder().acceptTrustedCertificate(networkSettings).build() },
    )

    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val trustedServer = networkSettings.getTrustedCertificateServer() ?: return null
        val authority = data.authority?.takeIf { data.scheme == "https" } ?: return null
        val isTrustedServer = authority == trustedServer || "$authority:$HTTPS_PORT" == trustedServer
        return if (isTrustedServer) networkFetcherFactory.create(data, options, imageLoader) else null
    }

    private companion object {
        const val HTTPS_PORT = 443
    }
}

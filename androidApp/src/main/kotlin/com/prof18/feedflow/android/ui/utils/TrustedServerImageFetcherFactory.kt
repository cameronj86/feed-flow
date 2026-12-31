package com.prof18.feedflow.android.ui.utils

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
        val authority = data.authority?.takeIf { data.scheme == "https" } ?: return null
        if (!networkSettings.hasTrustedCertificate(authority)) return null
        return networkFetcherFactory.create(data, options, imageLoader)
    }
}

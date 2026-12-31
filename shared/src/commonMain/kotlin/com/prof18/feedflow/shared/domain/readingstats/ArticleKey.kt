package com.prof18.feedflow.shared.domain.readingstats

/**
 * What makes two log entries the same article. Article IDs differ between the apps, so it is the URL
 * without the parts that depend on where the link came from.
 */
internal fun articleKey(url: String?): String? {
    val address = url?.trim()?.substringBefore('#')?.substringAfter("://").orEmpty()
    val page = address.substringBefore('?').trimEnd('/')
    if (page.isEmpty()) return null

    val host = page.substringBefore('/').lowercase().removePrefix("www.")
    val path = page.substringAfter('/', missingDelimiterValue = "")
    val query = address.substringAfter('?', missingDelimiterValue = "")
        .split('&')
        .filter { it.isNotEmpty() && !isTracking(it.substringBefore('=').lowercase()) }
    return "$host/$path" + if (query.isEmpty()) "" else query.joinToString(separator = "&", prefix = "?")
}

private fun isTracking(parameter: String): Boolean =
    parameter in TRACKING_PARAMETERS || TRACKING_PREFIXES.any(parameter::startsWith)

private val TRACKING_PREFIXES = listOf("utm_", "at_", "mc_", "_hs", "pk_", "mtm_")

// "ref" and "source" are missing on purpose: some sites use them to pick the page
private val TRACKING_PARAMETERS = setOf(
    "fbclid", "gclid", "dclid", "msclkid", "yclid", "twclid", "igshid", "igsh", "mkt_tok", "cmpid", "guccounter",
)

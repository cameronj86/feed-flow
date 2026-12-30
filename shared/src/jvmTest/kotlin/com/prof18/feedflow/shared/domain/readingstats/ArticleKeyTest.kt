package com.prof18.feedflow.shared.domain.readingstats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ArticleKeyTest {

    @Test
    fun `links to the same article are equal wherever they came from`() {
        val key = articleKey("https://example.com/2026/Story")
        listOf(
            "http://www.example.com/2026/Story/",
            " https://EXAMPLE.com/2026/Story#comments",
            "https://example.com/2026/Story?utm_source=rss&utm_medium=feed",
            "https://example.com/2026/Story/?fbclid=abc#top",
        ).forEach { assertEquals(key, articleKey(it), it) }
    }

    @Test
    fun `parameters that pick the article are kept`() {
        assertEquals(
            articleKey("https://news.ycombinator.com/item?id=1"),
            articleKey("https://news.ycombinator.com/item?utm_term=a&id=1"),
        )
        assertNotEquals(
            articleKey("https://news.ycombinator.com/item?id=1"),
            articleKey("https://news.ycombinator.com/item?id=2"),
        )
        assertNotEquals(articleKey("https://example.com/Story"), articleKey("https://example.com/story"))
    }

    @Test
    fun `no URL is no key`() {
        listOf(null, "", " ", "https://").forEach { assertNull(articleKey(it)) }
    }
}

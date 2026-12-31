package com.prof18.feedflow.shared.domain.readingstats

/** Counts the words in article HTML. Languages written without spaces are undercounted. */
internal fun countWords(html: String): Int =
    html.replace(IGNORED_HTML, " ")
        .replace(TAG, " ")
        .replace(SEPARATOR, " ")
        .replace(OTHER_ENTITY, "'")
        .split(' ')
        .count { word -> word.any { it.isLetterOrDigit() } }

private val IGNORED_HTML = Regex("<!--[\\s\\S]*?-->|<(script|style)\\b[\\s\\S]*?</\\1\\s*>", RegexOption.IGNORE_CASE)

// Only what starts like a tag, so "a < b" stays text
private val TAG = Regex("</?[a-zA-Z!?][^>]*>")

// Whitespace and dashes, also as entities. Other punctuation doesn't split words: "don't", "well-known", "3.5"
private val SEPARATOR =
    Regex("[\\s\u00a0\u2013\u2014]+|&(?:nbsp|#160|ensp|emsp|thinsp|ndash|#8211|mdash|#8212);")
private val OTHER_ENTITY = Regex("&#?[a-zA-Z0-9]{1,10};")

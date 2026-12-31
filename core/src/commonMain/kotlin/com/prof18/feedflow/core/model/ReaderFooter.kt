package com.prof18.feedflow.core.model

/** What the reader's footer shows. Tapping it moves on to the next one. */
enum class ReaderFooter {
    ARTICLES_TODAY,
    ARTICLES_THIS_YEAR,
    HIDDEN,
    ;

    fun next(): ReaderFooter = entries[(ordinal + 1) % entries.size]
}

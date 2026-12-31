package com.prof18.feedflow.core.model

import androidx.compose.runtime.Immutable

/**
 * @property swipeDistancePercent the part of the reader's width a swipe has to cover to open another article
 * @property pageTurnPercent how far a page turn scrolls, as a part of the visible page
 */
@Immutable
data class ReaderGestureSettings(
    val isTapZonesEnabled: Boolean = true,
    val isSwipeBetweenArticlesEnabled: Boolean = true,
    val swipeDistancePercent: Int = 50,
    val pageTurnPercent: Int = 95,
    val isFooterVisible: Boolean = true,
    val footerFirstStat: ReaderFooterStat = ReaderFooterStat.ARTICLES_TODAY,
    val footerSecondStat: ReaderFooterStat = ReaderFooterStat.ARTICLES_THIS_YEAR,
)

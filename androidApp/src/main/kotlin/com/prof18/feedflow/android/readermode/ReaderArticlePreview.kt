package com.prof18.feedflow.android.readermode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.prof18.feedflow.android.ui.preview.feedItemsForPreview
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.PreviewTheme
import com.prof18.feedflow.core.model.FeedItem

/** The article that comes in from the side during a swipe, and that stays until the article itself is there. */
@Composable
internal fun ReaderArticlePreview(
    article: FeedItem,
    isNext: Boolean,
    willOpen: Boolean,
    isOpening: Boolean,
    modifier: Modifier = Modifier,
) {
    val strings = LocalFeedFlowStrings.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        val imageUrl = article.imageUrl
        if (imageUrl.isNullOrBlank()) {
            Spacer(modifier = Modifier.statusBarsPadding())
        } else {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction = 0.35f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = if (isNext) strings.nextArticle else strings.previousArticle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 28.dp),
            )
            Text(
                text = article.title.orEmpty(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = listOfNotNull(article.feedSource.title, article.dateString).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Box(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .height(80.dp),
        ) {
            if (isOpening) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else {
                Text(
                    text = if (willOpen) strings.readerGesturesRelease else strings.readerGesturesKeepSwiping,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Preview
@Composable
private fun ReaderArticlePreviewPreview() {
    PreviewTheme {
        ReaderArticlePreview(
            article = feedItemsForPreview.first(),
            isNext = true,
            willOpen = false,
            isOpening = false,
        )
    }
}

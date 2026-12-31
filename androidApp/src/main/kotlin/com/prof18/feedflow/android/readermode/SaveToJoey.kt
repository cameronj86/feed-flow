package com.prof18.feedflow.android.readermode

import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.prof18.feedflow.core.model.FeedItemId
import com.prof18.feedflow.shared.domain.readingstats.ReadingLog
import org.koin.compose.koinInject

internal typealias SaveToJoey = (id: FeedItemId, url: String) -> Unit

/** Null without an app to save to. */
internal val LocalSaveToJoey = compositionLocalOf<SaveToJoey?> { null }

/** Sends an article to Joey and counts it in the reading stats. */
@Composable
internal fun rememberSaveToJoey(): SaveToJoey? {
    val context = LocalContext.current
    val readingLog = koinInject<ReadingLog>()
    var joey by remember { mutableStateOf<ComponentName?>(null) }
    // Joey may have been installed or removed in the meantime
    LifecycleResumeEffect(context) {
        joey = WallabagLauncher.findApp(context)
        onPauseOrDispose {}
    }
    return remember(context, readingLog, joey) {
        joey?.let { app ->
            { id, url -> if (WallabagLauncher.save(context, app, url)) readingLog.addSave(id) }
        }
    }
}

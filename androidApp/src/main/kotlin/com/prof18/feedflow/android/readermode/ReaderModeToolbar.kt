package com.prof18.feedflow.android.readermode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.easedVerticalGradient

/** Takes up the same height while it isn't visible, because the article is laid out below it. */
@Composable
internal fun ReaderModeToolbar(
    navigateBack: () -> Unit,
    onShowSettings: () -> Unit,
    isVisible: Boolean = true,
    isDetailFullscreen: Boolean = false,
    onToggleDetailFullscreen: (() -> Unit)? = null,
) {
    val buttonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = if (isSystemInDarkTheme()) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
    )
    Box {
        Column {
            Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(modifier = Modifier.height(TopAppBarDefaults.TopAppBarExpandedHeight))
        }
        Spacer(modifier = Modifier.height(120.dp))
        AnimatedVisibility(visible = isVisible, enter = fadeIn(), exit = fadeOut()) {
            Box {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(
                            Brush.easedVerticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surface,
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        FilledIconButton(
                            onClick = onToggleDetailFullscreen ?: navigateBack,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .testTag(ReaderModeE2eIds.BACK_BUTTON),
                            colors = buttonColors,
                        ) {
                            Icon(
                                imageVector = if (onToggleDetailFullscreen != null && !isDetailFullscreen) {
                                    Icons.Default.Fullscreen
                                } else {
                                    Icons.AutoMirrored.Filled.ArrowBack
                                },
                                contentDescription = null,
                            )
                        }
                    },
                    actions = {
                        FilledIconButton(
                            onClick = onShowSettings,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag(ReaderModeE2eIds.SETTINGS_BUTTON),
                            colors = buttonColors,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = LocalFeedFlowStrings.current.readerModeSettings,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}

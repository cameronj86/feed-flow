package com.prof18.feedflow.android.home.drawer

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.prof18.feedflow.android.ui.utils.LocalFeedFlowStrings
import com.prof18.feedflow.android.ui.utils.PreviewHelper

@Composable
internal fun DrawerReadingStatsItem(
    onClick: () -> Unit,
    drawerItemVisualStyle: DrawerItemVisualStyle,
) {
    NavigationDrawerItem(
        modifier = Modifier
            .testTag(DrawerE2eIds.READING_STATS)
            .padding(vertical = drawerItemVisualStyle.itemVerticalPadding)
            .height(drawerItemVisualStyle.itemMinHeight),
        selected = false,
        label = {
            Text(
                text = LocalFeedFlowStrings.current.readingStatsTitle,
            )
        },
        icon = {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = null,
            )
        },
        shape = drawerItemVisualStyle.itemShape,
        colors = drawerItemColors(drawerItemVisualStyle),
        onClick = onClick,
    )
}

@Preview
@Composable
private fun DrawerReadingStatsItemPreview() {
    PreviewHelper {
        DrawerReadingStatsItem(
            onClick = {},
            drawerItemVisualStyle = DefaultDrawerItemVisualStyle,
        )
    }
}

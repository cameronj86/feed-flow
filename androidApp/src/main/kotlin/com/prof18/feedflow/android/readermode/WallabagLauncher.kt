package com.prof18.feedflow.android.readermode

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Hands articles to Joey, or to the Wallabag app it is a fork of. They save the address on the device first and send
 * it to Wallabag when they next sync, so this needs no Wallabag login here and works offline.
 */
internal object WallabagLauncher {

    /** The app to save to, or null when none is installed. */
    fun findApp(context: Context): ComponentName? =
        context.packageManager.queryIntentActivities(sendIntent(), 0)
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
            .filter { it.className == SAVE_ACTIVITY }
            .minWithOrNull(compareBy({ it.priority() }, { it.packageName }))

    /** Whether the app took the article. It doesn't report back whether Wallabag has it. */
    fun save(context: Context, app: ComponentName, url: String): Boolean = try {
        context.startActivity(sendIntent().setComponent(app).putExtra(Intent.EXTRA_TEXT, url))
        true
    } catch (_: ActivityNotFoundException) {
        // Uninstalled since the button was shown
        false
    }

    private fun sendIntent() = Intent(Intent.ACTION_SEND).setType("text/plain")

    private fun ComponentName.priority(): Int =
        preferredPackages.indexOf(packageName).takeIf { it >= 0 } ?: preferredPackages.size

    private const val SAVE_ACTIVITY = "fr.gaulupeau.apps.Poche.ui.AddUrlProxyActivity"

    /** Joey, then the original app. Anything else, such as a test build of Joey, comes after them. */
    private val preferredPackages = listOf(
        "fr.gaulupeau.apps.InThePoche.debug",
        "fr.gaulupeau.apps.InThePoche",
    )
}

package com.prof18.feedflow.android.readermode

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WallabagLauncherTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val activity = Robolectric.buildActivity(Activity::class.java).get()

    @Test
    fun `no app without Joey, whatever else takes shared text`() {
        install("com.example.notes", activity = "com.example.notes.ShareActivity")

        assertNull(WallabagLauncher.findApp(context))
    }

    @Test
    fun `Joey comes before the original app and the test build`() {
        install("a.joey.test")
        install("fr.gaulupeau.apps.InThePoche")
        install("fr.gaulupeau.apps.InThePoche.debug")
        install("fr.gaulupeau.apps.InThePoche.statstest")

        assertEquals("fr.gaulupeau.apps.InThePoche.debug", WallabagLauncher.findApp(context)?.packageName)
    }

    @Test
    fun `a build with another ID is used when it is the only one`() {
        install("fr.gaulupeau.apps.InThePoche.statstest")

        assertEquals("fr.gaulupeau.apps.InThePoche.statstest", WallabagLauncher.findApp(context)?.packageName)
    }

    @Test
    fun `saving sends the address straight to the app`() {
        val app = install("fr.gaulupeau.apps.InThePoche.debug")

        assertTrue(WallabagLauncher.save(activity, app, URL))

        val intent = shadowOf(context).nextStartedActivity
        assertEquals(app, intent.component)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(URL, intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `saving fails when the app is gone`() {
        shadowOf(context).checkActivities(true)

        assertFalse(WallabagLauncher.save(activity, ComponentName("gone", SAVE_ACTIVITY), URL))
    }

    private fun install(packageName: String, activity: String = SAVE_ACTIVITY): ComponentName {
        val component = ComponentName(packageName, activity)
        val packageManager = shadowOf(context.packageManager)
        packageManager.addActivityIfNotPresent(component)
        packageManager.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_SEND).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataType("text/plain")
            },
        )
        return component
    }

    private companion object {
        const val URL = "https://example.com/article?id=1&lang=en"
        const val SAVE_ACTIVITY = "fr.gaulupeau.apps.Poche.ui.AddUrlProxyActivity"
    }
}

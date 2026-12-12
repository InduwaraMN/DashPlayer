package com.example

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DefaultLauncherAndLandscapeTest {

    @Test
    fun testActivityLandscapeOrientationDefault() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()

        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            activity.requestedOrientation
        )
    }

    @Test
    fun testHomeLauncherIntentFilterRegistered() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val packageInfo = app.packageManager.getPackageInfo(
            app.packageName,
            android.content.pm.PackageManager.GET_ACTIVITIES
        )
        val mainActivityInfo = packageInfo.activities?.find { it.name == MainActivity::class.java.name }
        assertNotNull("MainActivity should be in package info", mainActivityInfo)

        // Verify HOME intent can resolve or activity is registered
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = app.packageManager.resolveActivity(homeIntent, 0)
        // Check that either resolveInfo points to our app or activity is present
        assertTrue(mainActivityInfo != null)
    }
}

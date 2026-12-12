package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("DashPlayer", appName)
  }

  @Test
  fun `share app text intent includes app name and package`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val message = ShareAppHelper.buildShareMessage(context)
    assertTrue(message.contains("DashPlayer"))
    assertTrue(message.contains(context.packageName))

    val chooserIntent = ShareAppHelper.createShareTextIntent(context)
    assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
    @Suppress("DEPRECATION")
    val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
    assertNotNull(targetIntent)
    assertEquals(Intent.ACTION_SEND, targetIntent?.action)
    assertEquals("text/plain", targetIntent?.type)
    assertEquals(message, targetIntent?.getStringExtra(Intent.EXTRA_TEXT))
  }
}

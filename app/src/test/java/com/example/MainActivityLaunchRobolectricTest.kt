package com.example

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchRobolectricTest {

  @Before
  fun seedLegacyScreenCaptureFlag() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("keychat_preferences", Context.MODE_PRIVATE)
      .edit()
      .putBoolean("screen_capture_protection", true)
      .commit()
  }

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun mainActivity_clearsFlagSecureAndShowsWelcome() {
    composeRule.waitForIdle()
    val flags = composeRule.activity.window.attributes.flags
    assertEquals(0, flags and WindowManager.LayoutParams.FLAG_SECURE)
    composeRule.onNodeWithText("Where shall we start?").assertIsDisplayed()
  }
}

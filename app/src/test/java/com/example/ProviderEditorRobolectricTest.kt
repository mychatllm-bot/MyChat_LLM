package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.TestConnectionState
import com.example.ui.screens.ProviderEditorSheet
import com.example.ui.theme.KeyChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderEditorRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun addProviderSheet_rendersAndOpensDropdowns() {
    composeTestRule.setContent {
      KeyChatTheme {
        ProviderEditorSheet(
          existing = null,
          existingMaskedKey = "",
          testState = TestConnectionState(),
          onTestConnection = { _, _, _, _ -> },
          onClearTestState = {},
          onSave = { _, _, _, _, _, _, _, _, _, _ -> },
          onDelete = {},
          onDismiss = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Add LLM provider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("provider_dropdown").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Meta Llama (Groq)").assertIsDisplayed()
  }
}

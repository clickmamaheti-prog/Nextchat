package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.MarkdownText
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.NexaChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context returns NexaChat`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NexaChat", appName)
    }

    @Test
    fun `onboarding skip button triggers completion callback`() {
        var completed = false
        composeTestRule.setContent {
            NexaChatTheme {
                OnboardingScreen(onComplete = { completed = true })
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun `markdown text renders heading and code block`() {
        composeTestRule.setContent {
            NexaChatTheme {
                MarkdownText(
                    markdown = "## Contoh Kode\n```kotlin\nval x = 42\n```"
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Contoh Kode").assertIsDisplayed()
        composeTestRule.onNodeWithText("kotlin").assertIsDisplayed()
        composeTestRule.onNodeWithText("Salin").assertIsDisplayed()
    }
}

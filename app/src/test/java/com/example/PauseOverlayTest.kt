package com.example

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.PauseOverlay
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PauseOverlayTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun redeployShowsConfirmationAndCancelRestoresPauseMenu() {
        var resumeCount = 0
        var restartCount = 0
        var menuCount = 0

        composeTestRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = { resumeCount++ },
                    onRestart = { restartCount++ },
                    onReturnMenu = { menuCount++ },
                )
            }
        }

        composeTestRule.onNodeWithTag("pause_restart_button").performClick()

        assertEquals(0, restartCount)
        assertEquals(0, menuCount)
        assertEquals(0, resumeCount)
        composeTestRule.onNodeWithTag("pause_confirm_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("REDEPLOY MISSION?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Current wave progress will reset to Wave 1.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_confirm_cancel_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_confirm_action_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("pause_confirm_cancel_button").performClick()

        composeTestRule.onNodeWithTag("pause_confirm_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("resume_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_restart_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_menu_button").assertIsDisplayed()
        assertEquals(0, restartCount)
    }

    @Test
    fun confirmingRedeployInvokesOnRestartOnce() {
        var restartCount = 0
        var menuCount = 0

        composeTestRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = {},
                    onRestart = { restartCount++ },
                    onReturnMenu = { menuCount++ },
                )
            }
        }

        composeTestRule.onNodeWithTag("pause_restart_button").performClick()
        assertEquals(0, restartCount)

        composeTestRule.onNodeWithTag("pause_confirm_action_button").performClick()
        assertEquals(1, restartCount)
        assertEquals(0, menuCount)
    }

    @Test
    fun menuButtonShowsAbandonConfirmationAndConfirmInvokesOnReturnMenu() {
        var restartCount = 0
        var menuCount = 0

        composeTestRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = {},
                    onRestart = { restartCount++ },
                    onReturnMenu = { menuCount++ },
                )
            }
        }

        composeTestRule.onNodeWithTag("pause_menu_button").performClick()

        assertEquals(0, menuCount)
        composeTestRule.onNodeWithTag("pause_confirm_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("EXIT TO COMMAND MENU?").assertIsDisplayed()
        composeTestRule.onNodeWithText("CONFIRM EXIT").assertIsDisplayed()

        composeTestRule.onNodeWithTag("pause_confirm_action_button").performClick()

        assertEquals(1, menuCount)
        assertEquals(0, restartCount)
    }

    @Test
    fun systemBackDismissesConfirmationBeforeBubblingToOuterBackHandler() {
        var outerBackCount = 0
        var resumeCount = 0
        var restartCount = 0
        var menuCount = 0

        composeTestRule.setContent {
            AtomStrikeTheme {
                BackHandler(enabled = true) {
                    outerBackCount++
                }
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = { resumeCount++ },
                    onRestart = { restartCount++ },
                    onReturnMenu = { menuCount++ },
                )
            }
        }

        composeTestRule.onNodeWithTag("pause_menu_button").performClick()
        composeTestRule.onNodeWithTag("pause_confirm_card").assertIsDisplayed()

        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
            Snapshot.sendApplyNotifications()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pause_confirm_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("resume_button").assertIsDisplayed()
        assertEquals(0, outerBackCount)
        assertEquals(0, resumeCount)
        assertEquals(0, restartCount)
        assertEquals(0, menuCount)

        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
            Snapshot.sendApplyNotifications()
        }
        composeTestRule.waitForIdle()

        assertEquals(1, outerBackCount)
    }
}

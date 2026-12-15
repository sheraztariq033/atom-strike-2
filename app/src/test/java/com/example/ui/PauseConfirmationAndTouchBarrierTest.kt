package com.example.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.data.CareerProfile
import com.example.data.UpgradeCatalog
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PauseConfirmationAndTouchBarrierTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tappingRedeployShowsInlineConfirmationAndCancelRestoresPauseCard() {
        var restarts = 0
        var menuExits = 0

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    wave = 5,
                    score = 14_850,
                    kills = 64,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = {},
                    onRestart = { restarts++ },
                    onReturnMenu = { menuExits++ },
                )
            }
        }

        // Default pause controls are shown with intact test tags
        composeRule.onNodeWithTag("resume_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_restart_button").assertIsDisplayed().performClick()

        // Must NOT restart immediately; must show inline confirmation
        assertEquals(0, restarts)
        composeRule.onNodeWithTag("pause_confirm_card").assertIsDisplayed()
        composeRule.onNodeWithText("REDEPLOY MISSION?").assertIsDisplayed()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithText("14,850").assertIsDisplayed()
        composeRule.onNodeWithText("64").assertIsDisplayed()
        composeRule
            .onNodeWithText("Earned kills, wave record, and score will be saved to your career profile.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("CONFIRM REDEPLOY").assertIsDisplayed()

        // Cancel returns to default pause controls without ending run
        composeRule.onNodeWithTag("pause_confirm_cancel_button").performClick()
        assertEquals(0, restarts)
        assertEquals(0, menuExits)
        composeRule.onNodeWithTag("resume_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_restart_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_menu_button").assertIsDisplayed()
    }

    @Test
    fun confirmingRedeployAndMenuInvokeCallbacksOnce() {
        var restarts = 0
        var menuExits = 0

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    wave = 4,
                    score = 9_200,
                    kills = 42,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = {},
                    onRestart = { restarts++ },
                    onReturnMenu = { menuExits++ },
                )
            }
        }

        // Confirm REDEPLOY
        composeRule.onNodeWithTag("pause_restart_button").performClick()
        composeRule.onNodeWithTag("pause_confirm_action_button").performClick()
        assertEquals(1, restarts)
        assertEquals(0, menuExits)

        // Confirm EXIT TO COMMAND MENU
        composeRule.onNodeWithTag("pause_menu_button").performClick()
        composeRule.onNodeWithText("EXIT TO COMMAND MENU?").assertIsDisplayed()
        composeRule.onNodeWithText("CONFIRM EXIT").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_confirm_action_button").performClick()
        assertEquals(1, restarts)
        assertEquals(1, menuExits)
    }

    @Test
    fun systemBackDismissesPauseConfirmationBeforeResumingCombat() {
        var resumeCalls = 0

        composeRule.setContent {
            AtomStrikeTheme {
                var pendingAction by remember { mutableStateOf<PauseConfirmAction?>(null) }

                BackHandler(enabled = true) {
                    if (pendingAction != null) {
                        pendingAction = null
                    } else {
                        resumeCalls++
                    }
                }

                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    wave = 3,
                    score = 5_400,
                    kills = 27,
                    pendingAction = pendingAction,
                    onPendingActionChange = { pendingAction = it },
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = { resumeCalls++ },
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithTag("pause_menu_button").performClick()
        composeRule.onNodeWithText("EXIT TO COMMAND MENU?").assertIsDisplayed()

        // First Back press dismisses confirmation, does NOT resume combat
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(0, resumeCalls)
        composeRule.onNodeWithTag("resume_button").assertIsDisplayed()

        // Second Back press resumes combat
        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, resumeCalls)
    }

    @Test
    fun allFiveFullScreenModalBackdropsBlockUnderlyingTouches() {
        var leakedClicks = 0
        var activeOverlay by mutableStateOf(0)

        val draftHud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 2,
                upgradeChoices = UpgradeCatalog.all.take(3),
                draftRerollsRemaining = 1,
            )
        val gameOverHud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 5,
                score = 12_000,
                kills = 48,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Simulated underlying CombatHud / AtomStrikeGlView touch target
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .testTag("underlying_touch_layer")
                                .clickable { leakedClicks++ },
                    )

                    when (activeOverlay) {
                        0 -> {
                            PauseOverlay(
                                sfxEnabled = true,
                                hapticsEnabled = true,
                                onToggleSfx = {},
                                onToggleHaptics = {},
                                onResume = {},
                                onRestart = {},
                                onReturnMenu = {},
                            )
                        }

                        1 -> {
                            UpgradeDraftOverlay(
                                hud = draftHud,
                                onPickUpgrade = {},
                                onReroll = {},
                                onSkip = {},
                            )
                        }

                        2 -> {
                            LeaderboardOverlay(
                                scores = emptyList(),
                                onClose = {},
                            )
                        }

                        3 -> {
                            GameOverOverlay(
                                hud = gameOverHud,
                                profile = CareerProfile(),
                                onEquipSkin = {},
                                onRestart = {},
                                onOpenArmory = {},
                                onReturnMenu = {},
                            )
                        }

                        4 -> {
                            CodexOverlay(
                                onClose = {},
                            )
                        }
                    }
                }
            }
        }

        // Tap top-left corner of the dimmed backdrop on each of the 5 overlays
        for (overlayIndex in 0..4) {
            activeOverlay = overlayIndex
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("underlying_touch_layer").performTouchInput {
                click(Offset(4f, 4f))
            }
            composeRule.waitForIdle()
            assertEquals(
                "Expected overlay $overlayIndex backdrop to consume touch without leaking to underlying layer",
                0,
                leakedClicks,
            )
        }
    }
}

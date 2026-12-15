package com.example.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.OnboardingStep
import com.example.game.OnboardingUiState
import com.example.game.ProjectedTacticalCallout
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w840dp-h412dp-land")
class OnboardingHudUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun combatHudDisplaysOnboardingBannerWorldCalloutAndSkipButton() {
        var skipped = false
        val hud =
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 1,
                score = 420,
                waveEnemiesRemaining = 11,
                warheadMode = WarheadMode.CRYO_SHATTER,
                onboarding =
                    OnboardingUiState(
                        step = OnboardingStep.CRYO_SHATTER,
                        promptText = "TAP CRYO TO FREEZE, THEN FIRE RAIL FOR +55% SHATTER CRIT",
                        highlightedWarhead = WarheadMode.CRYO_SHATTER,
                        worldCallout =
                            ProjectedTacticalCallout(
                                label = "FROZEN • FIRE RAIL",
                                screenX = 0.55f,
                                screenY = 0.48f,
                                isPulsingRing = false,
                            ),
                    ),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                CombatHud(
                    hud = hud,
                    sfxEnabled = true,
                    onPause = {},
                    onToggleSfx = {},
                    onFireSuperweapon = {},
                    onSelectWarhead = {},
                    onSkipOnboarding = { skipped = true },
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_banner").assertIsDisplayed()
        composeRule.onNodeWithText("STEP 2 OF 4").assertIsDisplayed()
        composeRule.onNodeWithText("FROZEN • FIRE RAIL").assertIsDisplayed()
        composeRule
            .onNodeWithTag("onboarding_skip_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue("Expected SKIP button to invoke onSkipOnboarding", skipped)
    }

    @Test
    fun pauseOverlayDisplaysReplayTrainingAndInvokesCallback() {
        var replayed = false
        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = {},
                    onRestart = {},
                    onReturnMenu = {},
                    onReplayTraining = { replayed = true },
                )
            }
        }

        composeRule
            .onNodeWithTag("pause_replay_training_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue("Expected REPLAY TRAINING in PauseOverlay to invoke callback", replayed)
    }

    @Test
    fun codexOverlayDisplaysReplayTrainingAndInvokesCallback() {
        var replayed = false
        composeRule.setContent {
            AtomStrikeTheme {
                CodexOverlay(
                    onClose = {},
                    onReplayTraining = { replayed = true },
                )
            }
        }

        composeRule
            .onNodeWithTag("codex_replay_training_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue("Expected REPLAY TRAINING in CodexOverlay to invoke callback", replayed)
    }
}

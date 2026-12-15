package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.RunCheckpoint
import com.example.data.SiloSkin
import com.example.data.WarheadMode
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land")
class TitleOverlayCheckpointUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `TitleOverlay shows PLAY NOW when no checkpoint exists`() {
        var playClicks = 0
        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = CareerProfile(highestScore = 48920, highestWave = 12, totalKills = 412),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.STANDARD,
                    savedCheckpoint = null,
                    onSelectDifficulty = {},
                    onPlayNow = { playClicks++ },
                    onResumeRun = {},
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                )
            }
        }

        composeRule.onNodeWithTag("play_now_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("resume_run_button").assertDoesNotExist()
        composeRule.onNodeWithTag("new_run_button").assertDoesNotExist()
        composeRule.onNodeWithTag("saved_run_pill").assertDoesNotExist()
        assertEquals(1, playClicks)
    }

    @Test
    fun `TitleOverlay shows saved-run pill, RESUME WAVE 7, and NEW RUN when checkpoint exists`() {
        var resumeClicks = 0
        var newRunClicks = 0
        val checkpoint =
            RunCheckpoint(
                map = BattleMap.TOKYO,
                skin = SiloSkin.DESERT_VANGUARD,
                difficulty = DifficultyMode.HARDCORE,
                warheadMode = WarheadMode.THERMOBARIC,
                wave = 7,
                score = 14250,
                kills = 120,
                bossesDefeated = 1,
                hull = 90f,
                maxHull = 100f,
                shield = 80f,
                maxShield = 100f,
                empCharge = 50f,
                laserCharge = 70f,
                nukeCharge = 100f,
                upgradeStacks = emptyMap(),
                activePhase = GamePhase.PLAYING,
                pendingUpgradeChoices = emptyList(),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = CareerProfile(highestScore = 48920, highestWave = 12, totalKills = 412),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.HARDCORE,
                    savedCheckpoint = checkpoint,
                    onSelectDifficulty = {},
                    onPlayNow = { newRunClicks++ },
                    onResumeRun = { resumeClicks++ },
                    onOpenMaps = {},
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                )
            }
        }

        composeRule.onNodeWithTag("play_now_button").assertDoesNotExist()
        composeRule
            .onNodeWithTag("saved_run_pill")
            .assertIsDisplayed()
            .assertTextContains("WAVE 7", substring = true)
            .assertTextContains("14,250", substring = true)
        composeRule
            .onNodeWithTag("resume_run_button")
            .assertIsDisplayed()
            .assertTextContains("RESUME WAVE 7", substring = true)
            .performClick()
        composeRule
            .onNodeWithTag("new_run_button")
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, resumeClicks)
        assertEquals(1, newRunClicks)
    }

    @Test
    fun `OverwriteCheckpointDialog invokes confirm and dismiss callbacks`() {
        var confirmed = 0
        var dismissed = 0
        val checkpoint =
            RunCheckpoint(
                map = BattleMap.TOKYO,
                skin = SiloSkin.DESERT_VANGUARD,
                difficulty = DifficultyMode.HARDCORE,
                warheadMode = WarheadMode.THERMOBARIC,
                wave = 7,
                score = 14250,
                kills = 120,
                bossesDefeated = 1,
                hull = 90f,
                maxHull = 100f,
                shield = 80f,
                maxShield = 100f,
                empCharge = 50f,
                laserCharge = 70f,
                nukeCharge = 100f,
                upgradeStacks = emptyMap(),
                activePhase = GamePhase.PLAYING,
                pendingUpgradeChoices = emptyList(),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                OverwriteCheckpointDialog(
                    checkpoint = checkpoint,
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                )
            }
        }

        composeRule.onNodeWithTag("overwrite_checkpoint_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_new_run_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("confirm_new_run_button").assertIsDisplayed().performClick()

        assertEquals(1, dismissed)
        assertEquals(1, confirmed)
    }
}

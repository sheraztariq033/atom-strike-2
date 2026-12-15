package com.example.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w892dp-h412dp-land-xxhdpi")
class TacticalModalDialogTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val isDialogMatcher = SemanticsMatcher.expectValue(SemanticsProperties.IsDialog, Unit)

    private val hasNonEmptyPaneTitle =
        SemanticsMatcher("has non-empty paneTitle") { node ->
            node.config.contains(SemanticsProperties.PaneTitle) &&
                node.config[SemanticsProperties.PaneTitle].isNotBlank()
        }

    private val sampleUpgrades: List<UpgradeDefinition> =
        listOf(
            UpgradeCatalog.all.first { it.id == UpgradeId.REPAIR_NANOBOTS },
            UpgradeCatalog.all.first { it.id == UpgradeId.AEGIS_CAPACITOR },
            UpgradeCatalog.all.first { it.id == UpgradeId.CLUSTER_MUNITIONS },
        )

    private fun assertDialogSemanticsAndPaneTitle(modalTag: String) {
        composeRule.onNode(isDialogMatcher).assertExists()
        composeRule
            .onNodeWithTag(modalTag)
            .assertIsDisplayed()
            .assert(hasNonEmptyPaneTitle)
    }

    // =========================================================================
    // 1. ALL 7 OVERLAYS EXPOSE IsDialog AND NON-EMPTY paneTitle
    // =========================================================================

    @Test
    fun mapsOverlay_exposesDialogSemanticsPaneTitleAndZeroWindowDim() {
        composeRule.setContent {
            AtomStrikeTheme {
                MapsOverlay(
                    selectedMap = BattleMap.TOKYO,
                    onSelectMap = {},
                    onDeployNow = {},
                    onClose = {},
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("maps_modal")
        val dialogWindow = ShadowDialog.getLatestDialog()?.window
        assertNotNull("Expected active Android Dialog window for MapsOverlay", dialogWindow)
        assertEquals(0f, dialogWindow!!.attributes.dimAmount, 0.0001f)
        assertEquals(0, dialogWindow.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    @Test
    fun armoryOverlay_exposesDialogSemanticsPaneTitleAndZeroWindowDim() {
        composeRule.setContent {
            AtomStrikeTheme {
                ArmoryOverlay(
                    profile = CareerProfile(),
                    previewedSkin = SiloSkin.DESERT_VANGUARD,
                    onPreviewSkin = {},
                    onEquipSkin = {},
                    onClose = {},
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("armory_modal")
        val dialogWindow = ShadowDialog.getLatestDialog()?.window
        assertNotNull("Expected active Android Dialog window for ArmoryOverlay", dialogWindow)
        assertEquals(0f, dialogWindow!!.attributes.dimAmount, 0.0001f)
        assertEquals(0, dialogWindow.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    @Test
    fun codexOverlay_exposesDialogSemanticsAndPaneTitle() {
        composeRule.setContent {
            AtomStrikeTheme {
                CodexOverlay(onClose = {})
            }
        }

        assertDialogSemanticsAndPaneTitle("codex_modal")
    }

    @Test
    fun leaderboardOverlay_exposesDialogSemanticsAndPaneTitle() {
        composeRule.setContent {
            AtomStrikeTheme {
                LeaderboardOverlay(
                    scores =
                        listOf(
                            HighScoreRecord(
                                id = 1,
                                score = 42_000,
                                waveReached = 6,
                                kills = 90,
                                bossesDefeated = 1,
                                difficultyName = DifficultyMode.STANDARD.name,
                                skinName = SiloSkin.DESERT_VANGUARD.name,
                                mapName = BattleMap.TOKYO.name,
                            ),
                        ),
                    onClose = {},
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("leaderboard_modal")
    }

    @Test
    fun pauseOverlay_exposesDialogSemanticsAndPaneTitle() {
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
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("pause_modal")
    }

    @Test
    fun upgradeDraftOverlay_exposesDialogSemanticsAndPaneTitle() {
        composeRule.setContent {
            AtomStrikeTheme {
                UpgradeDraftOverlay(
                    hud =
                        GameHudState(
                            phase = GamePhase.UPGRADE_DRAFT,
                            wave = 2,
                            upgradeChoices = sampleUpgrades,
                        ),
                    onPickUpgrade = {},
                    onReroll = {},
                    onSkip = {},
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("upgrade_draft_modal")
    }

    @Test
    fun gameOverOverlay_exposesDialogSemanticsAndPaneTitle() {
        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = GameHudState(phase = GamePhase.GAME_OVER, wave = 4, score = 12_500),
                    profile = CareerProfile(),
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = {},
                    onReturnMenu = {},
                )
            }
        }

        assertDialogSemanticsAndPaneTitle("game_over_modal")
    }

    // =========================================================================
    // 2. FOCUS ISOLATION DURING GamePhase.PAUSED (NO LEAK TO CombatHud)
    // =========================================================================

    @Test
    fun pausedPhase_tabTraversalStaysInsidePauseOverlayAndNeverReachesCombatHud() {
        val pausedHud =
            GameHudState(
                phase = GamePhase.PAUSED,
                empCharge = 1f,
                laserCharge = 1f,
                nukeCharge = 1f,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                CombatHud(
                    hud = pausedHud,
                    sfxEnabled = true,
                    onPause = {},
                    onToggleSfx = {},
                    onFireSuperweapon = {},
                    onSelectWarhead = {},
                )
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
        }

        composeRule.waitForIdle()
        // Initial focus lands inside PauseOverlay dialog container
        composeRule.onNodeWithTag("pause_modal").assertIsFocused()

        val combatHudControlTags =
            listOf(
                "hud_sfx_toggle",
                "pause_button",
                "superweapon_emp_pulse",
                "superweapon_orbital_laser",
                "superweapon_atom_strike",
            )

        // Cycle Tab 12 times (more than all focusable items inside PauseOverlay)
        repeat(12) {
            composeRule.onNodeWithTag("pause_modal").performKeyInput { pressKey(Key.Tab) }
            composeRule.waitForIdle()
            combatHudControlTags.forEach { tag ->
                composeRule.onNodeWithTag(tag).assertIsNotFocused()
            }
        }
    }

    // =========================================================================
    // 3. BACK & ESCAPE DISMISSAL BEHAVIOR FOR ALL 7 OVERLAYS
    // =========================================================================

    @Test
    fun escapeAndBack_dismissAllSixDismissibleOverlays() {
        var dismissedCount = 0
        var activeOverlay by mutableStateOf(0)

        composeRule.setContent {
            AtomStrikeTheme {
                when (activeOverlay) {
                    0 -> {
                        MapsOverlay(
                            selectedMap = BattleMap.TOKYO,
                            onSelectMap = {},
                            onDeployNow = {},
                            onClose = { dismissedCount++ },
                        )
                    }

                    1 -> {
                        ArmoryOverlay(
                            profile = CareerProfile(),
                            previewedSkin = SiloSkin.DESERT_VANGUARD,
                            onPreviewSkin = {},
                            onEquipSkin = {},
                            onClose = { dismissedCount++ },
                        )
                    }

                    2 -> {
                        CodexOverlay(onClose = { dismissedCount++ })
                    }

                    3 -> {
                        LeaderboardOverlay(scores = emptyList(), onClose = { dismissedCount++ })
                    }

                    4 -> {
                        PauseOverlay(
                            sfxEnabled = true,
                            hapticsEnabled = true,
                            onToggleSfx = {},
                            onToggleHaptics = {},
                            onResume = { dismissedCount++ },
                            onRestart = {},
                            onReturnMenu = {},
                        )
                    }

                    5 -> {
                        GameOverOverlay(
                            hud = GameHudState(phase = GamePhase.GAME_OVER),
                            profile = CareerProfile(),
                            onEquipSkin = {},
                            onRestart = {},
                            onOpenArmory = {},
                            onReturnMenu = { dismissedCount++ },
                        )
                    }
                }
            }
        }

        val modalTags =
            listOf(
                "maps_modal",
                "armory_modal",
                "codex_modal",
                "leaderboard_modal",
                "pause_modal",
                "game_over_modal",
            )

        modalTags.forEachIndexed { index, tag ->
            activeOverlay = index
            composeRule.waitForIdle()

            val beforeEscape = dismissedCount
            composeRule.onNodeWithTag(tag).performKeyInput { pressKey(Key.Escape) }
            composeRule.waitForIdle()
            assertEquals("Escape should dismiss $tag", beforeEscape + 1, dismissedCount)

            val beforeBack = dismissedCount
            composeRule.runOnUiThread {
                ShadowDialog.getLatestDialog()?.onBackPressed()
            }
            composeRule.waitForIdle()
            assertEquals("Back should dismiss $tag", beforeBack + 1, dismissedCount)
        }
    }

    @Test
    fun upgradeDraftOverlay_blocksEscapeAndBack_andAllowsKeyboardCardActivation() {
        var picked: UpgradeDefinition? = null
        var skipped = false

        composeRule.setContent {
            AtomStrikeTheme {
                UpgradeDraftOverlay(
                    hud =
                        GameHudState(
                            phase = GamePhase.UPGRADE_DRAFT,
                            wave = 3,
                            upgradeChoices = sampleUpgrades,
                        ),
                    onPickUpgrade = { picked = it },
                    onReroll = {},
                    onSkip = { skipped = true },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("upgrade_draft_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.runOnUiThread {
            ShadowDialog.getLatestDialog()?.onBackPressed()
        }
        composeRule.waitForIdle()

        // Modal remains displayed and neither skipped nor dismissed
        composeRule.onNodeWithTag("upgrade_draft_modal").assertIsDisplayed()
        assertFalse(skipped)

        // All 3 upgrade cards are focusable and activatable
        for (i in 0..2) {
            composeRule
                .onNode(hasTestTag("upgrade_card_$i") and isFocusable())
                .assertIsDisplayed()
        }
        composeRule.onNodeWithTag("upgrade_card_1").performClick()
        assertEquals(UpgradeId.AEGIS_CAPACITOR, picked?.id)
    }

    @Test
    fun upgradeDraftOverlay_withOnPause_routesEscapeAndBackToPause() {
        var pauseCount = 0

        composeRule.setContent {
            AtomStrikeTheme {
                UpgradeDraftOverlay(
                    hud =
                        GameHudState(
                            phase = GamePhase.UPGRADE_DRAFT,
                            wave = 3,
                            upgradeChoices = sampleUpgrades,
                        ),
                    onPickUpgrade = {},
                    onReroll = {},
                    onSkip = {},
                    onPause = { pauseCount++ },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("upgrade_draft_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        assertEquals(1, pauseCount)

        composeRule.runOnUiThread {
            ShadowDialog.getLatestDialog()?.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(2, pauseCount)
    }

    @Test
    fun pauseOverlay_escapeAndBackCancelConfirmationBeforeResuming() {
        var resumeCount = 0

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onResume = { resumeCount++ },
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithTag("pause_menu_button").performClick()
        composeRule.onNodeWithTag("pause_confirm_panel").assertIsDisplayed()

        composeRule.onNodeWithTag("pause_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pause_confirm_panel").assertDoesNotExist()
        assertEquals(0, resumeCount)

        composeRule.onNodeWithTag("pause_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        assertEquals(1, resumeCount)
    }

    // =========================================================================
    // 4. FOCUS RESTORATION ON DIALOG CLOSE
    // =========================================================================

    @Test
    fun closingTitleModal_restoresFocusToTriggerButton() {
        var activeModal by mutableStateOf(ActiveModal.NONE)

        composeRule.setContent {
            var previousModal by remember { mutableStateOf(activeModal) }
            var restoreModal by remember { mutableStateOf<ActiveModal?>(null) }

            LaunchedEffect(activeModal) {
                if (activeModal == ActiveModal.NONE && previousModal != ActiveModal.NONE) {
                    restoreModal = previousModal
                }
                previousModal = activeModal
            }

            AtomStrikeTheme {
                when (activeModal) {
                    ActiveModal.NONE -> {
                        TitleOverlay(
                            profile = CareerProfile(),
                            selectedMap = BattleMap.TOKYO,
                            selectedDifficulty = DifficultyMode.STANDARD,
                            onSelectDifficulty = {},
                            onPlayNow = {},
                            onOpenMaps = { activeModal = ActiveModal.MAPS },
                            onOpenArmory = { activeModal = ActiveModal.ARMORY },
                            onOpenCodex = { activeModal = ActiveModal.CODEX },
                            onOpenLeaderboard = { activeModal = ActiveModal.LEADERBOARD },
                            onToggleSfx = {},
                            onToggleHaptics = {},
                            restoreFocusModal = restoreModal,
                            onFocusRestored = { restoreModal = null },
                        )
                    }

                    ActiveModal.MAPS -> {
                        MapsOverlay(
                            selectedMap = BattleMap.TOKYO,
                            onSelectMap = {},
                            onDeployNow = {},
                            onClose = { activeModal = ActiveModal.NONE },
                        )
                    }

                    else -> {
                        Unit
                    }
                }
            }
        }

        // Open MapsOverlay from TitleOverlay
        composeRule.onNodeWithTag("title_map_banner").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_modal").assertIsFocused()

        // Close MapsOverlay via Escape -> focus returns to title_map_banner
        composeRule.onNodeWithTag("maps_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("title_map_banner").assertIsFocused()
    }

    @Test
    fun resumingFromPause_restoresFocusToCombatHudPauseButton() {
        var phase by mutableStateOf(GamePhase.PAUSED)

        composeRule.setContent {
            var previousPhase by remember { mutableStateOf(phase) }
            val pauseFocusRequester = remember { FocusRequester() }

            LaunchedEffect(phase) {
                if (phase == GamePhase.PLAYING && previousPhase == GamePhase.PAUSED) {
                    withFrameNanos { }
                    runCatching { pauseFocusRequester.requestFocus() }
                }
                previousPhase = phase
            }

            AtomStrikeTheme {
                CombatHud(
                    hud = GameHudState(phase = phase),
                    sfxEnabled = true,
                    onPause = { phase = GamePhase.PAUSED },
                    onToggleSfx = {},
                    onFireSuperweapon = {},
                    onSelectWarhead = {},
                    pauseButtonFocusRequester = pauseFocusRequester,
                )
                if (phase == GamePhase.PAUSED) {
                    PauseOverlay(
                        sfxEnabled = true,
                        hapticsEnabled = true,
                        onToggleSfx = {},
                        onToggleHaptics = {},
                        onResume = { phase = GamePhase.PLAYING },
                        onRestart = {},
                        onReturnMenu = {},
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pause_modal").assertIsFocused()

        // Dismiss PauseOverlay with Escape -> focus restores to pause_button
        composeRule.onNodeWithTag("pause_modal").performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pause_button").assertIsFocused()
        assertTrue(phase == GamePhase.PLAYING)
    }
}

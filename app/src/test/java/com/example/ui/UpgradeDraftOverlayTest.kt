package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.OverclockCatalog
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.data.WaveMutator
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
@Config(sdk = [36], qualifiers = "w800dp-h360dp-land-xhdpi")
class UpgradeDraftOverlayTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sampleChoices: List<UpgradeDefinition> =
        listOf(
            UpgradeCatalog.all.first { it.id == UpgradeId.REPAIR_NANOBOTS },
            UpgradeCatalog.all.first { it.id == UpgradeId.AEGIS_CAPACITOR },
            UpgradeCatalog.all.first { it.id == UpgradeId.CLUSTER_MUNITIONS },
        )

    @Test
    fun displaysTelemetryBars_installedModules_andTriggersActions() {
        var picked: UpgradeDefinition? = null
        var rerollClicks = 0
        var skipClicks = 0

        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 4,
                hull = 32f,
                maxHull = 100f,
                shield = 65f,
                maxShield = 100f,
                upgradeChoices = sampleChoices,
                activeUpgrades =
                    mapOf(
                        UpgradeId.TWIN_SALVO to 1,
                        UpgradeId.THERMOBARIC_BLAST to 2,
                        UpgradeId.CIWS_RAILGUNS to 1,
                        UpgradeId.AEGIS_CAPACITOR to 1,
                    ),
                draftRerollsRemaining = 1,
                canRerollDraft = true,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    UpgradeDraftOverlay(
                        hud = hud,
                        onPickUpgrade = { picked = it },
                        onReroll = { rerollClicks++ },
                        onSkip = { skipClicks++ },
                    )
                }
            }
        }

        // Telemetry bars with exact current/max values
        composeRule.onNodeWithText("AEGIS SHIELD").assertIsDisplayed()
        composeRule.onNodeWithText("65/100").assertIsDisplayed()
        composeRule.onNodeWithText("SILO HULL").assertIsDisplayed()
        composeRule.onNodeWithText("32/100").assertIsDisplayed()

        // Installed module chips
        composeRule.onNodeWithText("INSTALLED MODULES").assertIsDisplayed()
        composeRule.onNodeWithText("SALVO x1").assertIsDisplayed()
        composeRule.onNodeWithText("BLAST x2").assertIsDisplayed()
        composeRule.onNodeWithText("CIWS x1").assertIsDisplayed()
        composeRule.onNodeWithText("AEGIS x1").assertIsDisplayed()

        // Action bar buttons: >= 48dp height and functional
        composeRule
            .onNodeWithTag("draft_reroll_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("REROLL (1 LEFT)").assertIsDisplayed()

        composeRule
            .onNodeWithTag("draft_skip_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("SKIP (+15% SHIELD)").assertIsDisplayed()

        // Single-tap card install
        composeRule.onNodeWithTag("upgrade_card_0").performClick()

        assertEquals(1, rerollClicks)
        assertEquals(1, skipClicks)
        assertEquals(UpgradeId.REPAIR_NANOBOTS, picked?.id)
    }

    @Test
    fun displaysEmptyStateOnWaveOne_andDisabledRerollWhenZeroLeft() {
        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 1,
                hull = 100f,
                maxHull = 100f,
                shield = 80f,
                maxShield = 100f,
                upgradeChoices = sampleChoices,
                activeUpgrades = emptyMap(),
                draftRerollsRemaining = 0,
                canRerollDraft = false,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    UpgradeDraftOverlay(
                        hud = hud,
                        onPickUpgrade = {},
                        onReroll = {},
                        onSkip = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("draft_no_modules_label").assertIsDisplayed()
        composeRule.onNodeWithText("NO MODULES INSTALLED").assertIsDisplayed()
        composeRule.onNodeWithText("REROLL (0 LEFT)").assertIsDisplayed()
        composeRule.onNodeWithTag("draft_reroll_button").assertIsNotEnabled()
    }

    @Test
    fun displaysAccessiblePauseButton_andInvokesOnPause() {
        var pauseClicks = 0
        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 3,
                hull = 68f,
                maxHull = 100f,
                shield = 42f,
                maxShield = 100f,
                upgradeChoices = sampleChoices,
                activeUpgrades = emptyMap(),
                draftRerollsRemaining = 1,
                canRerollDraft = true,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    UpgradeDraftOverlay(
                        hud = hud,
                        onPickUpgrade = {},
                        onReroll = {},
                        onSkip = {},
                        onPause = { pauseClicks++ },
                    )
                }
            }
        }

        composeRule
            .onNodeWithTag("draft_pause_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule
            .onNodeWithContentDescription("COMMAND PAUSED")
            .assertIsDisplayed()

        assertEquals(1, pauseClicks)
    }

    @Test
    fun displaysOverclockDraftCards_tierLabels_andNextWaveMutatorPreview() {
        var picked: UpgradeDefinition? = null
        val overclockChoices = OverclockCatalog.all.take(3)
        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 38,
                hull = 150f,
                maxHull = 150f,
                shield = 180f,
                maxShield = 180f,
                upgradeChoices = overclockChoices,
                activeUpgrades =
                    mapOf(
                        UpgradeId.TWIN_SALVO to 3,
                        UpgradeId.THERMOBARIC_BLAST to 4,
                        UpgradeId.AEGIS_CAPACITOR to 4,
                        UpgradeId.SUPERWEAPON_REACTOR to 3,
                        UpgradeId.OVERCLOCK_AEGIS_SURGE to 1,
                    ),
                draftRerollsRemaining = 1,
                canRerollDraft = true,
                nextWaveMutators = listOf(WaveMutator.ARMORED_PLATING, WaveMutator.ION_SQUALL),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    UpgradeDraftOverlay(
                        hud = hud,
                        onPickUpgrade = { picked = it },
                        onReroll = {},
                        onSkip = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("WAVE 38 CLEARED • OVERCLOCK DRAFT").assertIsDisplayed()
        composeRule.onNodeWithTag("draft_next_mutators_section").assertIsDisplayed()
        composeRule.onNodeWithText("NEXT WAVE MUTATORS").assertIsDisplayed()
        composeRule.onNodeWithTag("draft_next_mutator_armored_plating").assertIsDisplayed()
        composeRule.onNodeWithTag("draft_next_mutator_ion_squall").assertIsDisplayed()
        composeRule.onNodeWithText("OC +2").assertIsDisplayed()
        composeRule.onNodeWithTag("draft_reroll_button").assertIsDisplayed().assertIsEnabled()

        composeRule.onNodeWithTag("upgrade_card_1").performClick()
        assertEquals(UpgradeId.OVERCLOCK_AEGIS_SURGE, picked?.id)
    }
}

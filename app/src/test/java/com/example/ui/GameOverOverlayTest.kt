package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.EnemyArchetype
import com.example.data.SiloSkin
import com.example.data.UpgradeId
import com.example.game.DefeatSource
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w892dp-h412dp-land-xxhdpi")
class GameOverOverlayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun splitPaneDebriefDisplaysMetricsBuildDefeatCauseAndInlineSkinActions() {
        var profile by mutableStateOf(
            CareerProfile(
                totalKills = 142,
                totalBossesDefeated = 1,
                highestWave = 6,
                highestScore = 48250,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            ),
        )
        var equippedSkin: SiloSkin? = null
        var restarted = false
        var openedArmory = false
        var returnedMenu = false

        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 6,
                score = 48250,
                kills = 142,
                bossesDefeated = 1,
                peakCombo = 14,
                selectedMap = BattleMap.NEW_YORK,
                difficulty = DifficultyMode.HARDCORE,
                isNewHighScore = true,
                defeatSource = DefeatSource.COLOSSUS,
                activeUpgrades =
                    mapOf(
                        UpgradeId.TWIN_SALVO to 2,
                        UpgradeId.THERMOBARIC_BLAST to 3,
                        UpgradeId.CIWS_RAILGUNS to 2,
                        UpgradeId.AEGIS_CAPACITOR to 1,
                        UpgradeId.RAPID_AUTOLOADER to 2,
                    ),
                newlyUnlockedSkins = listOf(SiloSkin.ARCTIC_AEGIS),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = profile,
                    onEquipSkin = { skin ->
                        equippedSkin = skin
                        profile = profile.copy(selectedSkinName = skin.name)
                    },
                    onRestart = { restarted = true },
                    onOpenArmory = { openedArmory = true },
                    onReturnMenu = { returnedMenu = true },
                )
            }
        }

        val screenshotPath = System.getProperty("captureDebriefScreenshot")
        if (!screenshotPath.isNullOrBlank()) {
            composeRule.waitForIdle()
            // Allow AsyncHeroArtImage IO decode to complete if running on background thread
            Thread.sleep(250L)
            composeRule.waitForIdle()
            composeRule.runOnUiThread {
                val root = composeRule.activity.window.decorView
                if (root.width > 0 && root.height > 0) {
                    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    root.draw(canvas)
                    FileOutputStream(File(screenshotPath)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
        }

        // Header & 5 run counters
        composeRule.onNodeWithText("SILO COMPROMISED").assertIsDisplayed()
        composeRule.onNodeWithText("NEW RECORD").assertIsDisplayed()
        composeRule.onNodeWithText("New York · Manhattan · HARDCORE · 1.8x Score").assertIsDisplayed()
        composeRule.onNodeWithText("48,250").assertIsDisplayed()
        composeRule.onNodeWithText("x14").assertIsDisplayed()

        // Defeat cause card
        composeRule.onNodeWithText("COLOSSUS DREADNOUGHT").assertIsDisplayed()
        composeRule.onNodeWithText(EnemyArchetype.COLOSSUS.tacticalTip).assertIsDisplayed()

        // Installed upgrades with stack badges
        composeRule.onNodeWithText("Multi-Tube Salvo").assertIsDisplayed()
        composeRule.onNodeWithText("2/3").assertIsDisplayed()
        composeRule.onNodeWithText("Thermobaric Core").assertIsDisplayed()
        composeRule.onNodeWithText("3/4").assertIsDisplayed()
        composeRule.onNodeWithText("CIWS Flank Railguns").assertIsDisplayed()
        composeRule.onNodeWithText("Hydraulic Autoloader").assertIsDisplayed()
        composeRule.onAllNodesWithText("2/4").assertCountEquals(2)
        composeRule.onNodeWithText("Aegis Shield Capacitor").assertIsDisplayed()
        composeRule.onNodeWithText("1/4").assertIsDisplayed()

        // Newly unlocked skin inline equip flow
        composeRule.onNodeWithText("Arctic Aegis").assertIsDisplayed()
        composeRule.onNodeWithTag("debrief_equip_skin_arctic_aegis").assertIsEnabled().performClick()
        assertEquals(SiloSkin.ARCTIC_AEGIS, equippedSkin)
        composeRule.onNodeWithText("EQUIPPED").assertIsDisplayed()
        composeRule.onNodeWithTag("debrief_equip_skin_arctic_aegis").assertIsNotEnabled()

        // Locked skin progress bar label matches SiloSkin helper
        composeRule.onNodeWithText("Solar Titan").assertIsDisplayed()
        composeRule.onNodeWithText("Kills 142 / 150").assertIsDisplayed()

        // Footer actions
        composeRule.onNodeWithTag("gameover_redeploy_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("gameover_armory_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("gameover_menu_button").assertIsDisplayed().performClick()

        assertTrue(restarted)
        assertTrue(openedArmory)
        assertTrue(returnedMenu)
    }

    @Test
    fun waveOneDefeatShowsEmptyUpgradeStateAndMeteorDefeatCause() {
        val profile =
            CareerProfile(
                totalKills = 12,
                totalBossesDefeated = 0,
                highestWave = 1,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 1,
                score = 350,
                kills = 12,
                bossesDefeated = 0,
                peakCombo = 4,
                selectedMap = BattleMap.RED_CANYON,
                difficulty = DifficultyMode.STANDARD,
                defeatSource = DefeatSource.METEOR_STRIKE,
                activeUpgrades = emptyMap(),
                newlyUnlockedSkins = emptyList(),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = profile,
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("No ordnance modules installed yet").assertIsDisplayed()
        composeRule.onNodeWithText("METEOR STRIKE").assertIsDisplayed()
        composeRule.onNodeWithText(DefeatSource.METEOR_STRIKE.tacticalTip).assertIsDisplayed()
        composeRule.onNodeWithText("Wave 1 / 4").assertIsDisplayed()
    }

    @Test
    fun tappingUnlockBannerDisplaysAllUnlockedSkinsAndOpensArmoryWithFirstSkin() {
        var previewedSkin: SiloSkin? = null
        val profile =
            CareerProfile(
                totalKills = 160,
                totalBossesDefeated = 1,
                highestWave = 6,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 6,
                score = 52000,
                kills = 160,
                bossesDefeated = 1,
                peakCombo = 12,
                selectedMap = BattleMap.TOKYO,
                difficulty = DifficultyMode.HARDCORE,
                defeatSource = DefeatSource.COLOSSUS,
                newlyUnlockedSkins = listOf(SiloSkin.ARCTIC_AEGIS, SiloSkin.SOLAR_TITAN),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = profile,
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = { skin -> previewedSkin = skin },
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("OPEN ARMORY ▸").assertIsDisplayed()
        composeRule.onNodeWithText("Arctic Aegis").assertIsDisplayed()
        composeRule.onNodeWithText("Solar Titan").assertIsDisplayed()
        composeRule.onNodeWithTag("gameover_unlock_armory_button").assertIsDisplayed().performClick()

        assertEquals(SiloSkin.ARCTIC_AEGIS, previewedSkin)
    }

    @Test
    fun openArmoryFromGameOverTransitionsToTitleOpensArmoryAndPreviewsSkin() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = GameViewModel(application)
        try {
            viewModel.startGame()
            viewModel.simulation.drainPendingCommands()
            assertEquals(GamePhase.PLAYING, viewModel.hudState.value.phase)

            viewModel.openArmoryFromGameOver(SiloSkin.ARCTIC_AEGIS)
            viewModel.simulation.drainPendingCommands()

            assertEquals(GamePhase.TITLE, viewModel.hudState.value.phase)
            assertEquals(ActiveModal.ARMORY, viewModel.activeModal.value)
            assertEquals(SiloSkin.ARCTIC_AEGIS, viewModel.hudState.value.selectedSkin)

            // Closing Armory without equipping restores the persisted skin from careerProfile
            viewModel.closeModal()
            viewModel.simulation.drainPendingCommands()

            assertEquals(ActiveModal.NONE, viewModel.activeModal.value)
            assertEquals(SiloSkin.DESERT_VANGUARD, viewModel.hudState.value.selectedSkin)
        } finally {
            viewModel.soundEngine.release()
        }
    }
}

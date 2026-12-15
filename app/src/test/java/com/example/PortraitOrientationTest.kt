package com.example

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DefenseShip
import com.example.data.DifficultyMode
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.UpgradeId
import com.example.game.DefeatSource
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.CodexOverlay
import com.example.ui.GameOverOverlay
import com.example.ui.HangarOverlay
import com.example.ui.LeaderboardOverlay
import com.example.ui.MapsOverlay
import com.example.ui.PauseOverlay
import com.example.ui.TitleOverlay
import com.example.ui.UpgradeDraftOverlay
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
@Config(sdk = [36], qualifiers = "w390dp-h844dp-port-xxhdpi")
class PortraitOrientationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun maybeCaptureScreenshot(fileName: String) {
        val dir = System.getProperty("capturePortraitScreenshotDir")
        if (dir.isNullOrBlank()) return
        composeRule.waitForIdle()
        Thread.sleep(200L)
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            val root = composeRule.activity.window.decorView
            if (root.width > 0 && root.height > 0) {
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                root.draw(canvas)
                val outDir = File(dir)
                outDir.mkdirs()
                FileOutputStream(File(outDir, fileName)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }

    @Test
    fun orientationForPhase_unlocksAllNonGameplayPhases_andLocksOnlyPlaying() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationForPhase(GamePhase.TITLE))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, orientationForPhase(GamePhase.PLAYING))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationForPhase(GamePhase.PAUSED))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationForPhase(GamePhase.UPGRADE_DRAFT))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationForPhase(GamePhase.GAME_OVER))
    }

    @Test
    fun syncPhaseOrientation_updatesActivityRequestedOrientationAcrossPhases() {
        var phase by mutableStateOf(GamePhase.TITLE)

        composeRule.setContent {
            SyncPhaseOrientation(phase = phase)
        }

        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            composeRule.activity.requestedOrientation,
        )

        phase = GamePhase.PLAYING
        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            composeRule.activity.requestedOrientation,
        )

        phase = GamePhase.PAUSED
        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            composeRule.activity.requestedOrientation,
        )

        phase = GamePhase.UPGRADE_DRAFT
        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            composeRule.activity.requestedOrientation,
        )

        phase = GamePhase.GAME_OVER
        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            composeRule.activity.requestedOrientation,
        )

        phase = GamePhase.TITLE
        composeRule.waitForIdle()
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            composeRule.activity.requestedOrientation,
        )
    }

    @Test
    fun titleOverlay_rendersInPortrait_andAllControlsAreActionable() {
        var playClicks = 0
        var mapsClicks = 0
        var armoryClicks = 0
        var codexClicks = 0
        var scoresClicks = 0
        var sfxToggles = 0
        var hapticsToggles = 0
        var reducedMotionToggles = 0
        var selectedDiff = DifficultyMode.STANDARD

        val profile =
            CareerProfile(
                totalKills = 420,
                totalBossesDefeated = 7,
                highestWave = 14,
                highestScore = 148_250,
                totalRuns = 12,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
                selectedDifficultyName = DifficultyMode.STANDARD.name,
                selectedMapName = BattleMap.LONDON.name,
                sfxEnabled = true,
                hapticsEnabled = true,
                reducedMotionEnabled = false,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0A1019)),
                ) {
                    TitleOverlay(
                        profile = profile,
                        selectedDifficulty = selectedDiff,
                        selectedMap = BattleMap.LONDON,
                        onSelectDifficulty = { selectedDiff = it },
                        onPlayNow = { playClicks++ },
                        onOpenMaps = { mapsClicks++ },
                        onOpenArmory = { armoryClicks++ },
                        onOpenCodex = { codexClicks++ },
                        onOpenLeaderboard = { scoresClicks++ },
                        onToggleSfx = { sfxToggles++ },
                        onToggleHaptics = { hapticsToggles++ },
                        onToggleReducedMotion = { reducedMotionToggles++ },
                    )
                }
            }
        }

        maybeCaptureScreenshot("portrait_title.png")

        composeRule.onNodeWithText("ATOM STRIKE").assertIsDisplayed()
        composeRule.onNodeWithText("148,250").assertIsDisplayed()
        composeRule.onNodeWithText("420").assertIsDisplayed()
        composeRule.onNodeWithText("14").assertIsDisplayed()
        composeRule.onNodeWithText("3D CITY").assertIsDisplayed()
        composeRule.onNodeWithText("LONDON · THAMES").assertIsDisplayed()

        composeRule.onNodeWithTag("title_sfx_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("title_haptics_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("title_reduced_motion_toggle").assertIsDisplayed().performClick()

        composeRule.onNodeWithText("HARDCORE").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("title_map_banner").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("HANGAR").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("INTEL").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("LEADERBOARD").assertIsDisplayed().performClick()
        composeRule
            .onNodeWithText("PLAY NOW")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, sfxToggles)
        assertEquals(1, hapticsToggles)
        assertEquals(1, reducedMotionToggles)
        assertEquals(DifficultyMode.HARDCORE, selectedDiff)
        assertEquals(1, mapsClicks)
        assertEquals(1, armoryClicks)
        assertEquals(1, codexClicks)
        assertEquals(1, scoresClicks)
        assertEquals(1, playClicks)
    }

    @Test
    fun mapsAndArmoryOverlays_renderInPortrait_andCloseCleanly() {
        var selectedMap: BattleMap? = null
        var closedMaps = false

        composeRule.setContent {
            AtomStrikeTheme {
                MapsOverlay(
                    selectedMap = BattleMap.LONDON,
                    onSelectMap = { selectedMap = it },
                    onDeployNow = {},
                    onClose = { closedMaps = true },
                )
            }
        }

        composeRule.onNodeWithText("CITIES & ZONES").assertIsDisplayed()
        composeRule.onNodeWithText(BattleMap.entries.first().displayName, ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithTag("maps_close_button").assertIsDisplayed().performClick()
        assertTrue(closedMaps)
        assertEquals(null, selectedMap)
    }

    @Test
    fun armoryOverlay_rendersInPortrait_andClosesCleanly() {
        var closedHangar = false
        val profile =
            CareerProfile(
                totalKills = 420,
                totalBossesDefeated = 7,
                highestWave = 14,
                highestScore = 148_250,
                alloyBalance = 900,
                selectedShipName = DefenseShip.VANGUARD_SILO.name,
                unlockedShipNames = DefenseShip.VANGUARD_SILO.name,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                HangarOverlay(
                    profile = profile,
                    previewedShip = DefenseShip.VANGUARD_SILO,
                    previewedSkin = SiloSkin.DESERT_VANGUARD,
                    onPreviewShip = {},
                    onUnlockShip = {},
                    onEquipShip = {},
                    onDeployShip = {},
                    onPurchaseUpgrade = {},
                    onPreviewSkin = {},
                    onEquipSkin = {},
                    onClose = { closedHangar = true },
                )
            }
        }

        composeRule.onNodeWithText("HANGAR").assertIsDisplayed()
        composeRule.onNodeWithTag("hangar_close_button").assertIsDisplayed().performClick()
        assertTrue(closedHangar)
    }

    @Test
    fun codexOverlay_rendersInPortrait_andSwitchesTabs() {
        var closed = false

        composeRule.setContent {
            AtomStrikeTheme {
                CodexOverlay(onClose = { closed = true })
            }
        }

        maybeCaptureScreenshot("portrait_codex.png")

        composeRule.onNodeWithText("TACTICAL FIELD INTEL").assertIsDisplayed()
        composeRule.onNodeWithText("HOSTILES", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ARSENAL", substring = true).assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("codex_close_button").assertIsDisplayed().performClick()
        assertTrue(closed)
    }

    @Test
    fun leaderboardOverlay_rendersInPortrait_andFiltersScores() {
        var closed = false
        var selectedDifficulty by mutableStateOf<DifficultyMode?>(null)
        val allScores =
            listOf(
                HighScoreRecord(
                    id = 1,
                    score = 148_250,
                    waveReached = 14,
                    kills = 218,
                    bossesDefeated = 2,
                    difficultyName = DifficultyMode.OVERDRIVE.name,
                    skinName = SiloSkin.DESERT_VANGUARD.name,
                    mapName = BattleMap.TOKYO.name,
                ),
                HighScoreRecord(
                    id = 2,
                    score = 94_850,
                    waveReached = 10,
                    kills = 149,
                    bossesDefeated = 1,
                    difficultyName = DifficultyMode.HARDCORE.name,
                    skinName = SiloSkin.DESERT_VANGUARD.name,
                    mapName = BattleMap.LONDON.name,
                ),
            )

        composeRule.setContent {
            val visibleScores =
                selectedDifficulty?.let { diff ->
                    allScores.filter { it.difficultyName == diff.name }
                } ?: allScores
            AtomStrikeTheme {
                LeaderboardOverlay(
                    scores = visibleScores,
                    selectedDifficulty = selectedDifficulty,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onClose = { closed = true },
                )
            }
        }

        composeRule.onNodeWithText("LOCAL LEADERBOARD").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_filter_all").assertIsDisplayed()
        composeRule.onNodeWithText("148,250").assertIsDisplayed()
        composeRule.onNodeWithText("TOKYO · MINATO").assertIsDisplayed()
        composeRule.onNodeWithTag("leaderboard_filter_overdrive").performClick()
        assertEquals(DifficultyMode.OVERDRIVE, selectedDifficulty)
        composeRule.onNodeWithText("148,250").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("94,850").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("leaderboard_close_button").assertIsDisplayed().performClick()
        assertTrue(closed)
    }

    @Test
    fun upgradeDraftOverlay_rendersInPortrait_andTriggersActions() {
        var picked: UpgradeDefinition? = null
        var rerolls = 0
        var skips = 0
        val choices =
            listOf(
                UpgradeCatalog.all.first { it.id == UpgradeId.REPAIR_NANOBOTS },
                UpgradeCatalog.all.first { it.id == UpgradeId.AEGIS_CAPACITOR },
                UpgradeCatalog.all.first { it.id == UpgradeId.CLUSTER_MUNITIONS },
            )
        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 4,
                hull = 32f,
                maxHull = 100f,
                shield = 65f,
                maxShield = 100f,
                upgradeChoices = choices,
                activeUpgrades =
                    mapOf(
                        UpgradeId.TWIN_SALVO to 1,
                        UpgradeId.THERMOBARIC_BLAST to 2,
                    ),
                draftRerollsRemaining = 1,
                canRerollDraft = true,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                UpgradeDraftOverlay(
                    hud = hud,
                    onPickUpgrade = { picked = it },
                    onReroll = { rerolls++ },
                    onSkip = { skips++ },
                )
            }
        }

        maybeCaptureScreenshot("portrait_upgrade_draft.png")

        composeRule.onNodeWithText("WAVE 4 CLEARED", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("AEGIS SHIELD").assertIsDisplayed()
        composeRule.onNodeWithText("SILO HULL").assertIsDisplayed()
        composeRule
            .onNodeWithTag("draft_reroll_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule
            .onNodeWithTag("draft_skip_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("upgrade_card_0").assertIsDisplayed().performClick()

        assertEquals(1, rerolls)
        assertEquals(1, skips)
        assertEquals(UpgradeId.REPAIR_NANOBOTS, picked?.id)
    }

    @Test
    fun pauseAndGameOverOverlays_renderInPortrait_andTriggerActions() {
        var resumed = false
        val profile =
            CareerProfile(
                totalKills = 142,
                totalBossesDefeated = 1,
                highestWave = 6,
                highestScore = 48_250,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = profile.sfxEnabled,
                    hapticsEnabled = profile.hapticsEnabled,
                    reducedMotionEnabled = profile.reducedMotionEnabled,
                    onResume = { resumed = true },
                    onRestart = {},
                    onReturnMenu = {},
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                )
            }
        }

        composeRule.onNodeWithText("COMMAND PAUSED").assertIsDisplayed()
        composeRule.onNodeWithText("RESUME").assertIsDisplayed().performClick()
        assertTrue(resumed)
    }

    @Test
    fun gameOverOverlay_rendersInPortrait_withoutNestedScrollCrash() {
        var restarted = false
        var openedArmory = false
        var returnedMenu = false
        val profile =
            CareerProfile(
                totalKills = 142,
                totalBossesDefeated = 1,
                highestWave = 6,
                highestScore = 48_250,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 6,
                score = 48_250,
                kills = 142,
                bossesDefeated = 1,
                peakCombo = 14,
                selectedMap = BattleMap.TOKYO,
                difficulty = DifficultyMode.HARDCORE,
                isNewHighScore = true,
                defeatSource = DefeatSource.COLOSSUS,
                activeUpgrades =
                    mapOf(
                        UpgradeId.TWIN_SALVO to 2,
                        UpgradeId.THERMOBARIC_BLAST to 3,
                    ),
                newlyUnlockedSkins = listOf(SiloSkin.ARCTIC_AEGIS),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = profile,
                    onEquipSkin = {},
                    onRestart = { restarted = true },
                    onOpenArmory = { openedArmory = true },
                    onReturnMenu = { returnedMenu = true },
                )
            }
        }

        maybeCaptureScreenshot("portrait_game_over.png")

        composeRule.onNodeWithText("SILO COMPROMISED").assertIsDisplayed()
        composeRule.onNodeWithText("48,250").assertIsDisplayed()
        composeRule.onNodeWithText("REDEPLOY").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("HANGAR").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("COMMAND MENU").assertIsDisplayed().performClick()

        assertTrue(restarted)
        assertTrue(openedArmory)
        assertTrue(returnedMenu)
    }
}

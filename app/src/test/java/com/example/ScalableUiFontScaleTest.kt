package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.HighScoreRecord
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeCatalog
import com.example.data.UpgradeDefinition
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.CodexOverlay
import com.example.ui.CombatHud
import com.example.ui.GameOverOverlay
import com.example.ui.LeaderboardOverlay
import com.example.ui.LocalReducedMotion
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class ScalableUiFontScaleTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun LandscapeScaledHost(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        AtomStrikeTheme {
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density = 2f, fontScale = fontScale),
            ) {
                Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                    content()
                }
            }
        }
    }

    private fun assertMinTouchHeightByTag(
        tag: String,
        minDp: Dp = 48.dp,
    ): Dp {
        val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected node '$tag' height (${bounds.height}) >= $minDp",
            bounds.height >= minDp - 0.5.dp,
        )
        return bounds.height
    }

    private fun assertMinTouchHeightByText(
        text: String,
        minDp: Dp = 48.dp,
    ): Dp {
        val bounds = composeRule.onNodeWithText(text).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected text node '$text' height (${bounds.height}) >= $minDp",
            bounds.height >= minDp - 0.5.dp,
        )
        return bounds.height
    }

    @Test
    fun titleOverlay_scalesAndScrollsAt1xAnd2x() {
        var fontScale by mutableFloatStateOf(1.0f)
        var playClicks = 0
        var mapsClicks = 0
        var armoryClicks = 0
        var codexClicks = 0
        var leaderboardClicks = 0
        var selectedDifficulty = DifficultyMode.STANDARD

        composeRule.setContent {
            LandscapeScaledHost(fontScale = fontScale) {
                TitleOverlay(
                    profile = CareerProfile(highestScore = 148_250, highestWave = 14, totalKills = 612),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = selectedDifficulty,
                    reducedMotionEnabled = true,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onPlayNow = { playClicks++ },
                    onOpenMaps = { mapsClicks++ },
                    onOpenArmory = { armoryClicks++ },
                    onOpenCodex = { codexClicks++ },
                    onOpenLeaderboard = { leaderboardClicks++ },
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = {},
                )
            }
        }

        // Verify 1.0x scale touch targets and baseline visibility
        val playHeight1x = assertMinTouchHeightByTag("play_now_button")
        val mapsHeight1x = assertMinTouchHeightByTag("title_map_banner")
        assertMinTouchHeightByTag("armory_button")
        assertMinTouchHeightByTag("codex_button")
        assertMinTouchHeightByTag("leaderboard_button")
        assertMinTouchHeightByTag("difficulty_standard")
        assertMinTouchHeightByTag("difficulty_hardcore")
        assertMinTouchHeightByTag("difficulty_overdrive")

        // Switch to 2.0x font scale and verify scrolling, expansion, and clickability
        fontScale = 2.0f
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("difficulty_overdrive").performScrollTo().performClick()
        assertEquals(DifficultyMode.OVERDRIVE, selectedDifficulty)

        composeRule.onNodeWithTag("title_map_banner").performScrollTo().performClick()
        composeRule.onNodeWithTag("armory_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("codex_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("leaderboard_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("play_now_button").performScrollTo().performClick()

        val playHeight2x = assertMinTouchHeightByTag("play_now_button")
        val mapsHeight2x = assertMinTouchHeightByTag("title_map_banner")
        assertTrue("Expected play_now_button to grow or preserve height at 2.0x", playHeight2x >= playHeight1x)
        assertTrue("Expected title_map_banner to grow or preserve height at 2.0x", mapsHeight2x >= mapsHeight1x)

        assertEquals(1, playClicks)
        assertEquals(1, mapsClicks)
        assertEquals(1, armoryClicks)
        assertEquals(1, codexClicks)
        assertEquals(1, leaderboardClicks)
    }

    @Test
    fun combatHud_warheadsAndSuperweaponsExpandAndRemainClickableAt2x() {
        var fontScale by mutableFloatStateOf(1.0f)
        var lastWarhead: WarheadMode? = null
        var lastSuperweapon: SuperweaponType? = null

        val hud =
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 9,
                score = 92_400,
                kills = 128,
                combo = 6,
                overdriveActive = true,
                overdriveFraction = 0.8f,
                hull = 82f,
                maxHull = 100f,
                shield = 64f,
                maxShield = 100f,
                reloadProgress = 1f,
                empCharge = 1f,
                laserCharge = 1f,
                nukeCharge = 1f,
                activeBossName = "COLOSSUS DREADNOUGHT MK-IV",
                activeBossHpFraction = 0.62f,
            )

        composeRule.setContent {
            LandscapeScaledHost(fontScale = fontScale) {
                CombatHud(
                    hud = hud,
                    sfxEnabled = true,
                    onPause = {},
                    onToggleSfx = {},
                    onFireSuperweapon = { lastSuperweapon = it },
                    onSelectWarhead = { lastWarhead = it },
                )
            }
        }

        val empHeight1x = assertMinTouchHeightByTag("superweapon_emp_pulse")
        assertMinTouchHeightByTag("superweapon_orbital_laser")
        assertMinTouchHeightByTag("superweapon_atom_strike")
        assertMinTouchHeightByTag("warhead_thermobaric")
        assertMinTouchHeightByTag("warhead_cryo_shatter")
        assertMinTouchHeightByTag("warhead_rail_lance")

        fontScale = 2.0f
        composeRule.waitForIdle()

        val empHeight2x = assertMinTouchHeightByTag("superweapon_emp_pulse")
        assertMinTouchHeightByTag("superweapon_orbital_laser")
        assertMinTouchHeightByTag("superweapon_atom_strike")
        assertMinTouchHeightByTag("warhead_thermobaric")
        assertMinTouchHeightByTag("warhead_cryo_shatter")
        assertMinTouchHeightByTag("warhead_rail_lance")

        assertTrue(
            "Expected superweapon pad diameter to expand at 2.0x ($empHeight2x > $empHeight1x)",
            empHeight2x > empHeight1x,
        )

        composeRule.onNodeWithText("OVERDRIVE 2X").assertIsDisplayed()
        composeRule.onNodeWithText("COLOSSUS DREADNOUGHT MK-IV").assertIsDisplayed()

        composeRule.onNodeWithTag("warhead_rail_lance").performClick()
        assertEquals(WarheadMode.RAIL_LANCE, lastWarhead)

        composeRule.onNodeWithTag("superweapon_atom_strike").performClick()
        assertEquals(SuperweaponType.ATOM_STRIKE, lastSuperweapon)
    }

    @Test
    fun upgradeDraftOverlay_scrollsToAllCardsAndButtonsAt2x() {
        val choices = UpgradeCatalog.all.take(3)
        var picked: UpgradeDefinition? = null
        var rerolled = 0
        var skipped = 0

        val hud =
            GameHudState(
                phase = GamePhase.UPGRADE_DRAFT,
                wave = 4,
                hull = 60f,
                maxHull = 100f,
                shield = 50f,
                maxShield = 100f,
                upgradeChoices = choices,
                activeUpgrades = mapOf(choices.first().id to 1),
                canRerollDraft = true,
                draftRerollsRemaining = 1,
            )

        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                UpgradeDraftOverlay(
                    hud = hud,
                    onPickUpgrade = { picked = it },
                    onReroll = { rerolled++ },
                    onSkip = { skipped++ },
                )
            }
        }

        composeRule.onNodeWithTag("upgrade_card_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("upgrade_card_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("upgrade_card_2").performScrollTo().performClick()
        assertEquals(choices[2], picked)

        composeRule.onNodeWithTag("draft_reroll_button").performScrollTo()
        assertMinTouchHeightByTag("draft_reroll_button")
        composeRule.onNodeWithTag("draft_reroll_button").performClick()

        composeRule.onNodeWithTag("draft_skip_button").performScrollTo()
        assertMinTouchHeightByTag("draft_skip_button")
        composeRule.onNodeWithTag("draft_skip_button").performClick()

        assertEquals(1, rerolled)
        assertEquals(1, skipped)
    }

    @Test
    fun pauseOverlay_scrollsToTogglesAndActionsAt2x() {
        var reducedToggled = 0
        var resumed = 0
        var restarted = 0
        var returned = 0

        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = true,
                    reducedMotionEnabled = false,
                    systemReducedMotion = false,
                    onToggleSfx = {},
                    onToggleHaptics = {},
                    onToggleReducedMotion = { reducedToggled++ },
                    onResume = { resumed++ },
                    onRestart = { restarted++ },
                    onReturnMenu = { returned++ },
                )
            }
        }

        composeRule.onNodeWithTag("pause_reduced_motion_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("resume_button").performScrollTo()
        assertMinTouchHeightByTag("resume_button")
        composeRule.onNodeWithTag("resume_button").performClick()

        composeRule.onNodeWithTag("pause_restart_button").performScrollTo()
        assertMinTouchHeightByTag("pause_restart_button")
        composeRule.onNodeWithTag("pause_restart_button").performClick()

        composeRule.onNodeWithTag("pause_confirm_cancel_button").performScrollTo()
        assertMinTouchHeightByTag("pause_confirm_cancel_button")
        composeRule.onNodeWithTag("pause_confirm_action_button").performScrollTo()
        assertMinTouchHeightByTag("pause_confirm_action_button")
        composeRule.onNodeWithTag("pause_confirm_action_button").performClick()

        composeRule.onNodeWithTag("pause_menu_button").performScrollTo()
        assertMinTouchHeightByTag("pause_menu_button")
        composeRule.onNodeWithTag("pause_menu_button").performClick()

        composeRule.onNodeWithTag("pause_confirm_action_button").performScrollTo()
        assertMinTouchHeightByTag("pause_confirm_action_button")
        composeRule.onNodeWithTag("pause_confirm_action_button").performClick()

        assertEquals(1, reducedToggled)
        assertEquals(1, resumed)
        assertEquals(1, restarted)
        assertEquals(1, returned)
    }

    @Test
    fun gameOverOverlay_scrollsToDebriefCardsAndActionsAt2x() {
        var equippedSkin: SiloSkin? = null
        var redeployed = 0
        var openedArmory = 0
        var returned = 0

        val unlockedSkin = SiloSkin.entries.last()
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                wave = 11,
                score = 132_500,
                kills = 184,
                bossesDefeated = 2,
                peakCombo = 9,
                isNewHighScore = true,
                selectedMap = BattleMap.TOKYO,
                difficulty = DifficultyMode.HARDCORE,
                activeUpgrades = mapOf(UpgradeCatalog.all.first().id to 2),
                newlyUnlockedSkins = listOf(unlockedSkin),
            )

        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                GameOverOverlay(
                    hud = hud,
                    profile = CareerProfile(highestWave = 11, totalBossesDefeated = 2, totalKills = 500),
                    onEquipSkin = { equippedSkin = it },
                    onRestart = { redeployed++ },
                    onOpenArmory = { openedArmory++ },
                    onReturnMenu = { returned++ },
                )
            }
        }

        val equipTag = "debrief_equip_skin_${unlockedSkin.name.lowercase()}"
        composeRule.onNodeWithTag(equipTag).performScrollTo()
        assertMinTouchHeightByTag(equipTag)
        composeRule.onNodeWithTag(equipTag).performClick()
        assertEquals(unlockedSkin, equippedSkin)

        composeRule.onNodeWithTag("gameover_redeploy_button").performScrollTo()
        assertMinTouchHeightByTag("gameover_redeploy_button")
        composeRule.onNodeWithTag("gameover_redeploy_button").performClick()

        composeRule.onNodeWithTag("gameover_armory_button").performScrollTo()
        assertMinTouchHeightByTag("gameover_armory_button")
        composeRule.onNodeWithTag("gameover_armory_button").performClick()

        composeRule.onNodeWithTag("gameover_menu_button").performScrollTo()
        assertMinTouchHeightByTag("gameover_menu_button")
        composeRule.onNodeWithTag("gameover_menu_button").performClick()

        assertEquals(1, redeployed)
        assertEquals(1, openedArmory)
        assertEquals(1, returned)
    }

    @Test
    fun mapsCodexAndLeaderboard_filterChipsMeet48dpTouchTargetsAt2x() {
        var deployed = 0
        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                MapsOverlay(
                    selectedMap = BattleMap.TOKYO,
                    onSelectMap = {},
                    onDeployNow = { deployed++ },
                    onClose = {},
                )
            }
        }

        assertMinTouchHeightByTag("maps_filter_all")
        assertMinTouchHeightByTag("maps_filter_cities")
        assertMinTouchHeightByTag("maps_filter_wilds")
        assertMinTouchHeightByTag("maps_deploy_button")

        composeRule.onNodeWithTag("maps_filter_cities").performClick()
        composeRule.onNodeWithTag("maps_deploy_button").performClick()
        assertEquals(1, deployed)
    }

    @Test
    fun codexOverlay_tabsMeet48dpTouchTargetsAt2x() {
        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                CodexOverlay(onClose = {})
            }
        }

        assertMinTouchHeightByTag("codex_tab_hostiles")
        assertMinTouchHeightByTag("codex_tab_arsenal")
        composeRule.onNodeWithTag("codex_tab_arsenal").performClick()
        composeRule.onNodeWithText("TRI-WARHEAD SILO RACK").assertIsDisplayed()
    }

    @Test
    fun leaderboardOverlay_filterChipsMeet48dpTouchTargetsAt2x() {
        val sampleScores =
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
            )

        var selectedDifficulty: DifficultyMode? = null
        composeRule.setContent {
            LandscapeScaledHost(fontScale = 2.0f) {
                LeaderboardOverlay(
                    scores = sampleScores,
                    selectedDifficulty = selectedDifficulty,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onClose = {},
                )
            }
        }

        assertMinTouchHeightByTag("leaderboard_filter_all")
        assertMinTouchHeightByTag("leaderboard_filter_standard")
        assertMinTouchHeightByTag("leaderboard_filter_hardcore")
        assertMinTouchHeightByTag("leaderboard_filter_overdrive")
        composeRule.onNodeWithTag("leaderboard_filter_hardcore").performClick()
        assertEquals(DifficultyMode.HARDCORE, selectedDifficulty)
    }
}

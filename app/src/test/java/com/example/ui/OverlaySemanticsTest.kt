package com.example.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.BattleMap
import com.example.data.CareerProfile
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeCatalog
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h480dp-land")
class OverlaySemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun hasRole(expected: Role): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, expected)

    private fun hasOnClickLabel(expected: String): SemanticsMatcher =
        SemanticsMatcher("onClickLabel == '$expected'") { node ->
            node.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label == expected
        }

    private fun hasProgressRange(
        current: Float,
        range: ClosedFloatingPointRange<Float>,
    ): SemanticsMatcher =
        SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo(current, range),
        )

    private fun isInSelectableGroup(): SemanticsMatcher = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

    @Test
    fun titleOverlay_exposesHeadingTogglesActionCardAndDifficultyGroup() {
        var sfxToggled = false
        var hapticsToggled = false
        var reducedMotionToggled = false
        var mapsOpened = false
        var selectedDiff: DifficultyMode? = null

        composeRule.setContent {
            AtomStrikeTheme {
                TitleOverlay(
                    profile = CareerProfile(sfxEnabled = true, hapticsEnabled = false),
                    selectedMap = BattleMap.TOKYO,
                    selectedDifficulty = DifficultyMode.HARDCORE,
                    reducedMotionEnabled = false,
                    onSelectDifficulty = { selectedDiff = it },
                    onPlayNow = {},
                    onOpenMaps = { mapsOpened = true },
                    onOpenArmory = {},
                    onOpenCodex = {},
                    onOpenLeaderboard = {},
                    onToggleSfx = { sfxToggled = true },
                    onToggleHaptics = { hapticsToggled = true },
                    onToggleReducedMotion = { reducedMotionToggled = true },
                )
            }
        }

        // Heading
        composeRule.onNodeWithText("ATOM STRIKE").assert(isHeading())

        // Toggles: Role.Switch, ToggleableState, StateDescription, ContentDescription
        composeRule
            .onNodeWithTag("title_sfx_toggle")
            .assert(hasRole(Role.Switch))
            .assertIsOn()
            .assert(hasStateDescription("On"))
            .assertContentDescriptionContains("SFX Audio")
            .performClick()
        assertTrue(sfxToggled)

        composeRule
            .onNodeWithTag("title_haptics_toggle")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assertContentDescriptionContains("Haptic Blast")
            .performClick()
        assertTrue(hapticsToggled)

        composeRule
            .onNodeWithTag("title_reduced_motion_toggle")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assertContentDescriptionContains("Reduced Motion")
            .performClick()
        assertTrue(reducedMotionToggled)

        // Action card: Role.Button + onClickLabel
        composeRule
            .onNodeWithTag("title_map_banner")
            .assert(hasRole(Role.Button))
            .assert(hasOnClickLabel("Change battle map"))
            .performClick()
        assertTrue(mapsOpened)

        // Difficulty radio group
        composeRule
            .onNodeWithTag("difficulty_standard")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
        composeRule
            .onNodeWithTag("difficulty_hardcore")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsSelected()
        composeRule
            .onNodeWithTag("difficulty_overdrive")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()
        assertEquals(DifficultyMode.OVERDRIVE, selectedDiff)
    }

    @Test
    fun combatHud_exposesToggleMetersWarheadGroupAndSuperweaponSemantics() {
        composeRule.mainClock.autoAdvance = false

        var sfxToggled = false
        var selectedWarhead: WarheadMode? = null
        var firedSuperweapon: SuperweaponType? = null

        val hudState =
            GameHudState(
                wave = 5,
                score = 12500,
                combo = 4,
                overdriveActive = true,
                overdriveFraction = 0.6f,
                warheadMode = WarheadMode.CRYO_SHATTER,
                shield = 75f,
                maxShield = 100f,
                hull = 40f,
                maxHull = 100f,
                reloadProgress = 0.5f,
                empCharge = 0.45f,
                laserCharge = 1.0f,
                orbitalLaserActive = true,
                nukeCharge = 1.0f,
                activeBossName = "Colossus Dreadnought",
                activeBossHpFraction = 0.55f,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                CombatHud(
                    hud = hudState,
                    sfxEnabled = false,
                    onPause = {},
                    onToggleSfx = { sfxToggled = true },
                    onFireSuperweapon = { firedSuperweapon = it },
                    onSelectWarhead = { selectedWarhead = it },
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        // HUD SFX toggle
        composeRule
            .onNodeWithTag("hud_sfx_toggle")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assertContentDescriptionContains("SFX Audio")
            .performClick()
        assertTrue(sfxToggled)

        // Shield & Hull status meters
        composeRule
            .onNodeWithTag("hud_shield_meter")
            .assert(hasProgressRange(75f, 0f..100f))
            .assert(hasText("AEGIS SHIELD", substring = true))
        composeRule
            .onNodeWithTag("hud_hull_meter")
            .assert(hasProgressRange(40f, 0f..100f))
            .assert(hasText("SILO HULL", substring = true))

        // Overdrive meter
        composeRule
            .onNodeWithTag("hud_overdrive_meter")
            .assert(hasProgressRange(0.6f, 0f..1f))
            .assertContentDescriptionContains("Overdrive energy")
            .assert(hasStateDescription("60%"))

        // Boss HP meter
        composeRule
            .onNodeWithTag("hud_boss_hp_meter")
            .assert(hasProgressRange(0.55f, 0f..1f))
            .assertContentDescriptionContains("COLOSSUS DREADNOUGHT")

        // Reload strip meter
        composeRule
            .onNodeWithTag("hud_reload_meter")
            .assert(hasProgressRange(0.5f, 0f..1f))
            .assertContentDescriptionContains("Reload progress")
            .assert(hasStateDescription("50%"))

        // Warhead radio group
        composeRule
            .onNodeWithTag("warhead_thermobaric")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
        composeRule
            .onNodeWithTag("warhead_cryo_shatter")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsSelected()
        composeRule
            .onNodeWithTag("warhead_rail_lance")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()
        assertEquals(WarheadMode.RAIL_LANCE, selectedWarhead)

        // Superweapon pads: charging (clickable for charging toast feedback), active, ready
        composeRule
            .onNodeWithTag("superweapon_emp_pulse")
            .assert(hasRole(Role.Button))
            .assert(hasOnClickLabel("Activate EMP PULSE"))
            .assert(hasProgressRange(0.45f, 0f..1f))
            .assert(hasStateDescription("Charging 45%"))
            .assertIsEnabled()

        composeRule
            .onNodeWithTag("superweapon_orbital_laser")
            .assert(hasRole(Role.Button))
            .assert(hasOnClickLabel("Activate ORBITAL BEAM"))
            .assert(hasProgressRange(1f, 0f..1f))
            .assert(hasStateDescription("Active"))
            .assertIsEnabled()

        composeRule
            .onNodeWithTag("superweapon_atom_strike")
            .assert(hasRole(Role.Button))
            .assert(hasOnClickLabel("Activate ATOM STRIKE"))
            .assert(hasProgressRange(1f, 0f..1f))
            .assert(hasStateDescription("Ready"))
            .assertIsEnabled()
            .performClick()
        assertEquals(SuperweaponType.ATOM_STRIKE, firedSuperweapon)
    }

    @Test
    fun upgradeDraftOverlay_exposesHeadingAndActionCardSemantics() {
        val choices = UpgradeCatalog.all.take(3)
        var pickedTitle: String? = null

        composeRule.setContent {
            AtomStrikeTheme {
                UpgradeDraftOverlay(
                    hud =
                        GameHudState(
                            wave = 3,
                            upgradeChoices = choices,
                            activeUpgrades = emptyMap(),
                        ),
                    onPickUpgrade = { pickedTitle = it.title },
                    onReroll = {},
                    onSkip = {},
                )
            }
        }

        composeRule.onNodeWithText("WAVE 3 CLEARED", substring = true).assert(isHeading())

        composeRule
            .onNodeWithTag("upgrade_card_0")
            .assert(hasRole(Role.Button))
            .assert(hasOnClickLabel("Install ${choices[0].title}"))
            .performClick()
        assertEquals(choices[0].title, pickedTitle)
    }

    @Test
    fun armoryOverlay_exposesHeadingSelectableSkinsReachableEquipButtonAndUnlockMeters() {
        var previewed: SiloSkin? = null
        var equipped: SiloSkin? = null

        // highestWave = 4 unlocks OBSIDIAN_STEALTH; ARCTIC_AEGIS & SOLAR_TITAN remain locked
        val profile =
            CareerProfile(
                highestWave = 4,
                totalBossesDefeated = 0,
                totalKills = 75,
                selectedSkinName = SiloSkin.DESERT_VANGUARD.name,
            )

        composeRule.setContent {
            AtomStrikeTheme {
                ArmoryOverlay(
                    profile = profile,
                    previewedSkin = SiloSkin.DESERT_VANGUARD,
                    onPreviewSkin = { previewed = it },
                    onEquipSkin = { equipped = it },
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("HANGAR").assert(isHeading())

        // Selectable skin items inside selectableGroup
        composeRule
            .onNodeWithTag("skin_item_desert_vanguard")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsSelected()

        composeRule
            .onNodeWithTag("skin_item_obsidian_stealth")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()
        assertEquals(SiloSkin.OBSIDIAN_STEALTH, previewed)

        // Nested Equip button remains independently reachable and clickable
        composeRule
            .onNodeWithTag("equip_skin_obsidian_stealth")
            .assert(hasRole(Role.Button))
            .assertIsEnabled()
            .assertHasClickAction()
            .performClick()
        assertEquals(SiloSkin.OBSIDIAN_STEALTH, equipped)

        // Locked skin unlock progress meter
        composeRule
            .onNodeWithTag("skin_unlock_progress_solar_titan")
            .assert(hasProgressRange(0.5f, 0f..1f))
            .assertContentDescriptionContains("Solar Titan unlock progress")
            .assert(hasStateDescription("Kills 75 / 150"))
    }

    @Test
    fun leaderboardOverlay_exposesHeadingAndFilterTabs() {
        var selectedDifficulty by mutableStateOf<DifficultyMode?>(null)

        composeRule.setContent {
            AtomStrikeTheme {
                LeaderboardOverlay(
                    scores = emptyList(),
                    selectedDifficulty = selectedDifficulty,
                    onSelectDifficulty = { selectedDifficulty = it },
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("LOCAL LEADERBOARD").assert(isHeading())

        composeRule
            .onNodeWithTag("leaderboard_tab_scores")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsSelected()

        composeRule
            .onNodeWithTag("leaderboard_tab_milestones")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()

        composeRule
            .onNodeWithText("ALL")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsSelected()

        composeRule
            .onNodeWithText("HARDCORE")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()

        composeRule.onNodeWithText("HARDCORE").assertIsSelected()
        composeRule.onNodeWithText("ALL").assertIsNotSelected()
    }

    @Test
    fun pauseOverlay_exposesHeadingAndMergedSwitchRows() {
        var sfxToggled = false
        var hapticsToggled = false
        var reducedFlashToggled = false
        var reducedMotionToggled = false

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    hapticsEnabled = false,
                    reducedFlashAndShake = false,
                    reducedMotionEnabled = false,
                    systemReducedMotion = false,
                    onToggleSfx = { sfxToggled = true },
                    onToggleHaptics = { hapticsToggled = true },
                    onToggleReducedFlashAndShake = { reducedFlashToggled = true },
                    onToggleReducedMotion = { reducedMotionToggled = true },
                    onResume = {},
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("COMMAND PAUSED").assert(isHeading())

        composeRule
            .onNodeWithTag("pause_sfx_switch")
            .assert(hasRole(Role.Switch))
            .assertIsOn()
            .assert(hasStateDescription("On"))
            .assert(hasText("SFX Audio"))
            .performClick()
        assertTrue(sfxToggled)

        composeRule
            .onNodeWithTag("pause_haptics_switch")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assert(hasText("Haptic Blast"))
            .performClick()
        assertTrue(hapticsToggled)

        composeRule
            .onNodeWithTag("pause_reduced_flash_switch")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assert(hasText("Reduce Flash & Shake"))
            .performClick()
        assertTrue(reducedFlashToggled)

        composeRule
            .onNodeWithTag("pause_reduced_motion_switch")
            .assert(hasRole(Role.Switch))
            .assertIsOff()
            .assert(hasStateDescription("Off"))
            .assert(hasText("Reduced Motion"))
            .performClick()
        assertTrue(reducedMotionToggled)

        // Ensure there are only 4 switch nodes total (no duplicate nested Switch semantics)
        val switchNodes =
            composeRule
                .onAllNodes(
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
                ).fetchSemanticsNodes()
        assertEquals(4, switchNodes.size)
    }

    @Test
    fun gameOverOverlay_exposesHeading() {
        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = GameHudState(score = 9000, wave = 6, kills = 42, bossesDefeated = 1),
                    profile = CareerProfile(),
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("SILO COMPROMISED").assert(isHeading())
    }

    @Test
    fun mapsOverlay_exposesHeadingFilterTabsAndSelectableMapCards() {
        var selected: BattleMap? = null

        composeRule.setContent {
            AtomStrikeTheme {
                MapsOverlay(
                    selectedMap = BattleMap.TOKYO,
                    onSelectMap = { selected = it },
                    onDeployNow = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("CITIES & ZONES").assert(isHeading())

        composeRule
            .onNodeWithTag("maps_filter_all")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsSelected()
        composeRule
            .onNodeWithTag("maps_filter_cities")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()
        composeRule.onNodeWithTag("maps_filter_cities").assertIsSelected()

        composeRule
            .onNode(hasScrollAction())
            .performScrollToNode(hasTestTag("map_card_tokyo"))
        composeRule
            .onNodeWithTag("map_card_tokyo")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsSelected()

        composeRule
            .onNode(hasScrollAction())
            .performScrollToNode(hasTestTag("map_card_new_york"))
        composeRule
            .onNodeWithTag("map_card_new_york")
            .assert(hasRole(Role.RadioButton))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()
        assertEquals(BattleMap.NEW_YORK, selected)
    }

    @Test
    fun codexOverlay_exposesHeadingAndSelectableTabGroup() {
        composeRule.setContent {
            AtomStrikeTheme {
                CodexOverlay(onClose = {})
            }
        }

        composeRule.onNodeWithText("TACTICAL FIELD INTEL").assert(isHeading())

        composeRule
            .onNodeWithTag("codex_tab_hostiles")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsSelected()

        composeRule
            .onNodeWithTag("codex_tab_arsenal")
            .assert(hasRole(Role.Tab))
            .assert(isInSelectableGroup())
            .assertIsNotSelected()
            .performClick()

        composeRule.onNodeWithTag("codex_tab_arsenal").assertIsSelected()
        composeRule.onNodeWithTag("codex_tab_hostiles").assertIsNotSelected()
    }
}

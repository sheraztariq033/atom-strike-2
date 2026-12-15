package com.example.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.SuperweaponChargingNotice
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class CombatHudWave1Test {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun wave1AimHintShowsUntilTwoSalvosFiredAndRespectsActiveWarnings() {
        var hudState by mutableStateOf(
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 1,
                salvosFiredInRun = 0,
                waveBannerText = "WAVE 1 • HIGH NOON",
            ),
        )

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    CombatHud(
                        hud = hudState,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                    )
                }
            }
        }

        // Wave 1 start shows aim hint immediately
        composeRule.onNodeWithText("TAP OR DRAG BATTLEFIELD TO LAUNCH").assertIsDisplayed()

        // Active meteor warning overrides Wave 1 aim hint
        composeRule.runOnIdle {
            hudState = hudState.copy(meteorStormActive = true)
        }
        composeRule.onNodeWithText("METEOR STORM DETECTED").assertIsDisplayed()

        // Active orbital laser hint overrides meteor & Wave 1 hint
        composeRule.runOnIdle {
            hudState = hudState.copy(orbitalLaserActive = true)
        }
        composeRule.onNodeWithText("TAP, USE KEYS, OR ENABLE AUTO-SWEEP TO GUIDE ORBITAL BEAM").assertIsDisplayed()

        // After clearing warnings and firing 2 salvos, Wave 1 hint dismisses
        composeRule.runOnIdle {
            hudState =
                hudState.copy(
                    orbitalLaserActive = false,
                    meteorStormActive = false,
                    salvosFiredInRun = 2,
                    waveBannerText = null,
                )
        }
        composeRule.onNodeWithText("TAP OR DRAG BATTLEFIELD TO LAUNCH").assertDoesNotExist()
    }

    @Test
    fun warheadDockDisplaysPlainLanguageRolesAndWave1SwitchConfirmationPill() {
        var hudState by mutableStateOf(
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 1,
                warheadMode = WarheadMode.THERMOBARIC,
            ),
        )

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    CombatHud(
                        hud = hudState,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = { next -> hudState = hudState.copy(warheadMode = next) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("warhead_role_text").assertIsDisplayed()
        composeRule.onNodeWithText("HE • Wide blast for swarms").assertIsDisplayed()
        composeRule.onNodeWithTag("warhead_switch_pill").assertDoesNotExist()

        // Switch to CRYO on Wave 1 -> updates role text and shows confirmation pill
        composeRule.onNodeWithTag("warhead_cryo_shatter").performClick()
        composeRule.onNodeWithTag("warhead_switch_pill").assertIsDisplayed()

        // Switch to RAIL on Wave 1 -> updates role text
        composeRule.onNodeWithTag("warhead_rail_lance").performClick()
        composeRule.onNodeWithTag("warhead_switch_pill").assertIsDisplayed()
    }

    @Test
    fun superweaponPadsShowChargePercentagesRemainClickableAndShowChargingToast() {
        val tappedTypes = mutableListOf<SuperweaponType>()
        var hudState by mutableStateOf(
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 1,
                salvosFiredInRun = 0,
                empCharge = 0.62f,
                laserCharge = 1.0f,
                nukeCharge = 0.25f,
                orbitalLaserActive = false,
            ),
        )

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    CombatHud(
                        hud = hudState,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = { type ->
                            tappedTypes.add(type)
                            if (type == SuperweaponType.EMP_PULSE) {
                                hudState =
                                    hudState.copy(
                                        chargingNotice = SuperweaponChargingNotice(SuperweaponType.EMP_PULSE, 62),
                                    )
                            }
                        },
                        onSelectWarhead = {},
                    )
                }
            }
        }

        // Displays integer percentage for charging pads and READY for 100% pad
        composeRule.onNodeWithText("62%").assertIsDisplayed()
        composeRule.onNodeWithText("READY").assertIsDisplayed()
        composeRule.onNodeWithText("25%").assertIsDisplayed()

        // Tapping undercharged EMP pad invokes callback and shows charging toast alongside Wave 1 hint
        composeRule.onNodeWithTag("superweapon_emp_pulse").performClick()
        assertEquals(listOf(SuperweaponType.EMP_PULSE), tappedTypes)
        composeRule.onNodeWithText("EMP CHARGING • 62%").assertIsDisplayed()
        composeRule.onNodeWithText("TAP OR DRAG BATTLEFIELD TO LAUNCH").assertIsDisplayed()

        // Active orbital laser shows LIVE
        composeRule.runOnIdle {
            hudState = hudState.copy(orbitalLaserActive = true)
        }
        composeRule.onNodeWithText("LIVE").assertIsDisplayed()
    }
}

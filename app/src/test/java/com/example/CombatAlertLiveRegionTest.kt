package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.example.data.CareerProfile
import com.example.data.SiloSkin
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.CombatHud
import com.example.ui.GameOverOverlay
import com.example.ui.LocalReducedMotion
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CombatAlertLiveRegionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun hasLiveRegion(mode: LiveRegionMode): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, mode)

    private fun hasNoLiveRegion(): SemanticsMatcher = SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion)

    private fun setCombatHudContent(
        hud: GameHudState,
        reducedMotion: Boolean = true,
    ) {
        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                    CombatHud(
                        hud = hud,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                    )
                }
            }
        }
    }

    @Test
    fun `meteor storm alert banner uses assertive live region`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                meteorStormActive = true,
            ),
        )

        composeRule
            .onNodeWithText("METEOR STORM DETECTED")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Assertive))
    }

    @Test
    fun `orbital laser alert banner uses assertive live region`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                orbitalLaserActive = true,
            ),
        )

        composeRule
            .onNodeWithText("TAP, USE KEYS, OR ENABLE AUTO-SWEEP TO GUIDE ORBITAL BEAM")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Assertive))
    }

    @Test
    fun `wave banner uses polite live region`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                waveBannerText = "WAVE 3 INCOMING",
            ),
        )

        composeRule
            .onNodeWithText("WAVE 3 INCOMING")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Polite))
    }

    @Test
    fun `callout banner uses polite live region`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                calloutBanner = "SUPPLY DROP INBOUND",
            ),
        )

        composeRule
            .onNodeWithText("SUPPLY DROP INBOUND")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Polite))
    }

    @Test
    fun `overdrive badge uses polite live region`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                overdriveActive = true,
                overdriveFraction = 0.75f,
            ),
        )

        composeRule
            .onNodeWithText("OVERDRIVE 2X")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Polite))
    }

    @Test
    fun `boss name uses assertive live region while boss hp percentage stays unset`() {
        setCombatHudContent(
            GameHudState(
                phase = GamePhase.PAUSED,
                activeBossName = "Colossus Dreadnought",
                activeBossHpFraction = 0.75f,
            ),
        )

        composeRule
            .onNodeWithText("COLOSSUS DREADNOUGHT")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Assertive))

        composeRule
            .onNodeWithText("75%")
            .assertIsDisplayed()
            .assert(hasNoLiveRegion())
    }

    @Test
    fun `alert banner retains last text during exit fade-out instead of emitting empty string`() {
        var hudState by mutableStateOf(
            GameHudState(
                phase = GamePhase.PAUSED,
                calloutBanner = "REINFORCEMENTS DEPLOYED",
            ),
        )

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides false) {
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

        composeRule
            .onNodeWithText("REINFORCEMENTS DEPLOYED")
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Polite))

        composeRule.mainClock.autoAdvance = false
        hudState = hudState.copy(calloutBanner = null)
        composeRule.mainClock.advanceTimeBy(50L)

        // Mid-fade-out, the banner retains its last non-null text rather than emitting ""
        composeRule
            .onNodeWithText("REINFORCEMENTS DEPLOYED")
            .assert(hasLiveRegion(LiveRegionMode.Polite))
        composeRule.onNodeWithText("").assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.onNodeWithText("REINFORCEMENTS DEPLOYED").assertDoesNotExist()
    }

    @Test
    fun `skin unlocked banner in game over overlay uses polite live region`() {
        val hud =
            GameHudState(
                phase = GamePhase.GAME_OVER,
                newlyUnlockedSkins = listOf(SiloSkin.ARCTIC_AEGIS),
            )

        composeRule.setContent {
            AtomStrikeTheme {
                GameOverOverlay(
                    hud = hud,
                    profile = CareerProfile(selectedSkinName = SiloSkin.DESERT_VANGUARD.name),
                    onEquipSkin = {},
                    onRestart = {},
                    onOpenArmory = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule
            .onNodeWithTag("debrief_unlocked_skin_arctic_aegis")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasLiveRegion(LiveRegionMode.Polite))

        composeRule.onNodeWithTag("gameover_redeploy_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("gameover_menu_button").performScrollTo().assertIsDisplayed()
    }
}

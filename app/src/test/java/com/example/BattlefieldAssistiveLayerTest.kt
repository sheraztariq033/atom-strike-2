package com.example

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.ui.BATTLEFIELD_ASSISTIVE_LAYER_TAG
import com.example.ui.BattlefieldAssistiveLayer
import com.example.ui.CombatHud
import com.example.ui.buildBattlefieldStateDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BattlefieldAssistiveLayerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun keyboardRouting_dispatchesAllCombatActions() {
        val moves = mutableListOf<Pair<Float, Float>>()
        val cycles = mutableListOf<Pair<Int, Boolean>>()
        var fireCount = 0
        val warheads = mutableListOf<WarheadMode>()
        val superweapons = mutableListOf<SuperweaponType>()
        var pauseCount = 0

        composeRule.setContent {
            BattlefieldAssistiveLayer(
                hud = GameHudState(phase = GamePhase.PLAYING, waveEnemiesRemaining = 4),
                onFocusChanged = {},
                onMoveReticle = { dx, dz -> moves.add(dx to dz) },
                onCycleTarget = { dir, wrap ->
                    cycles.add(dir to wrap)
                    true
                },
                onFireAtReticle = { fireCount++ },
                onRedirectOrbitalBeam = { true },
                onSelectWarhead = { warheads.add(it) },
                onFireSuperweapon = { superweapons.add(it) },
                onPause = { pauseCount++ },
            )
        }

        val node = composeRule.onNodeWithTag(BATTLEFIELD_ASSISTIVE_LAYER_TAG)
        node.requestFocus()
        node.performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.W)
            pressKey(Key.DirectionDown)
            pressKey(Key.S)
            pressKey(Key.DirectionLeft)
            pressKey(Key.A)
            pressKey(Key.DirectionRight)
            pressKey(Key.D)
            pressKey(Key.Tab)
            withKeyDown(Key.ShiftLeft) {
                pressKey(Key.Tab)
            }
            pressKey(Key.N)
            pressKey(Key.P)
            pressKey(Key.Spacebar)
            pressKey(Key.Enter)
            pressKey(Key.One)
            pressKey(Key.Two)
            pressKey(Key.Three)
            pressKey(Key.Q)
            pressKey(Key.E)
            pressKey(Key.R)
            pressKey(Key.Escape)
        }

        assertEquals(8, moves.size)
        assertTrue(moves[0].second < 0f)
        assertTrue(moves[1].second < 0f)
        assertTrue(moves[2].second > 0f)
        assertTrue(moves[3].second > 0f)
        assertTrue(moves[4].first < 0f)
        assertTrue(moves[5].first < 0f)
        assertTrue(moves[6].first > 0f)
        assertTrue(moves[7].first > 0f)

        assertEquals(
            listOf(1 to false, -1 to false, 1 to true, -1 to true),
            cycles,
        )
        assertEquals(2, fireCount)
        assertEquals(
            listOf(WarheadMode.THERMOBARIC, WarheadMode.CRYO_SHATTER, WarheadMode.RAIL_LANCE),
            warheads,
        )
        assertEquals(
            listOf(SuperweaponType.EMP_PULSE, SuperweaponType.ORBITAL_LASER, SuperweaponType.ATOM_STRIKE),
            superweapons,
        )
        assertEquals(1, pauseCount)
    }

    @Test
    fun semantics_exposesRoleStateDescriptionAndCustomActions() {
        val invoked = mutableListOf<String>()

        composeRule.setContent {
            BattlefieldAssistiveLayer(
                hud =
                    GameHudState(
                        phase = GamePhase.PLAYING,
                        warheadMode = WarheadMode.CRYO_SHATTER,
                        lockedTargetLabel = "Ironclad Walker",
                        waveEnemiesRemaining = 3,
                        orbitalLaserActive = true,
                        orbitalLaserAutoSweep = true,
                    ),
                onFocusChanged = {},
                onMoveReticle = { _, _ -> },
                onCycleTarget = { dir, _ ->
                    invoked.add(if (dir > 0) "next" else "prev")
                    true
                },
                onFireAtReticle = { invoked.add("fire") },
                onRedirectOrbitalBeam = {
                    invoked.add("redirect")
                    true
                },
                onSelectWarhead = {},
                onFireSuperweapon = {},
                onPause = {},
            )
        }

        val node = composeRule.onNodeWithTag(BATTLEFIELD_ASSISTIVE_LAYER_TAG)
        node.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
        )
        node.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Battlefield tactical targeting area"),
            ),
        )
        node.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                buildBattlefieldStateDescription(
                    warheadMode = WarheadMode.CRYO_SHATTER,
                    lockedTargetLabel = "Ironclad Walker",
                    orbitalLaserActive = true,
                    orbitalLaserAutoSweep = true,
                    waveEnemiesRemaining = 3,
                ),
            ),
        )

        val semanticsNode = node.fetchSemanticsNode()
        val actions = semanticsNode.config[SemanticsActions.CustomActions]
        assertEquals(
            listOf("Cycle next target", "Cycle previous target", "Fire salvo", "Redirect orbital beam"),
            actions.map { it.label },
        )

        actions.forEach { it.action() }
        assertEquals(listOf("next", "prev", "fire", "redirect"), invoked)
    }

    @Test
    fun combatHud_marksAlertBannerAssertiveLiveRegion_andExposesAutoSweepToggle() {
        var sweepToggleClicks = 0

        composeRule.setContent {
            CombatHud(
                hud =
                    GameHudState(
                        phase = GamePhase.PLAYING,
                        orbitalLaserActive = true,
                        orbitalLaserAutoSweep = false,
                        waveEnemiesRemaining = 5,
                    ),
                sfxEnabled = true,
                onPause = {},
                onToggleSfx = {},
                onFireSuperweapon = {},
                onSelectWarhead = {},
                onToggleOrbitalAutoSweep = { sweepToggleClicks++ },
            )
        }

        composeRule
            .onNodeWithTag("combat_alert_banner")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))

        composeRule
            .onNodeWithTag("orbital_auto_sweep_toggle")
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, sweepToggleClicks)
    }
}

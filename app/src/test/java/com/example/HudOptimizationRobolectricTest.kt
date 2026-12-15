package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.UpgradeId
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.GameSimulation
import com.example.game.ProjectedEnemyBar
import com.example.game.ProjectedFloatingText
import com.example.game.ProjectedOverlayState
import com.example.game.SimulationListener
import com.example.ui.CombatHud
import com.example.ui.GameViewModel
import com.example.ui.LocalReducedMotion
import com.example.ui.SuperweaponPad
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.AtomStrikeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h360dp-land-xhdpi")
class HudOptimizationRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `root AtomStrikeScreen does not recompose across 60 simulated 50ms gameplay ticks`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModelStore = ViewModelStore()
        val viewModel =
            ViewModelProvider(
                viewModelStore,
                ViewModelProvider.AndroidViewModelFactory.getInstance(app),
            )[GameViewModel::class.java]

        try {
            // Transition to PLAYING before mounting so initial composition is in active combat
            viewModel.onHudSnapshot(
                GameHudState(
                    phase = GamePhase.PLAYING,
                    wave = 3,
                    score = 1000,
                    hull = 100f,
                    maxHull = 100f,
                    shield = 100f,
                    maxShield = 100f,
                    empCharge = 0.4f,
                    laserCharge = 0.5f,
                    nukeCharge = 0.2f,
                ),
            )

            var rootComposeCount = 0
            composeRule.setContent {
                AtomStrikeTheme {
                    AtomStrikeScreen(
                        viewModel = viewModel,
                        mountGlView = false,
                        onRootCompose = { rootComposeCount++ },
                    )
                }
            }
            composeRule.waitForIdle()

            val baselineRootCount = rootComposeCount
            assertTrue("Expected initial root composition", baselineRootCount >= 1)

            // Simulate 60 ticks at 50 ms intervals (3 seconds of active combat)
            for (tick in 1..60) {
                viewModel.onHudSnapshot(
                    GameHudState(
                        phase = GamePhase.PLAYING,
                        wave = 3,
                        score = 1000 + tick * 25,
                        hull = (100f - tick * 0.5f).coerceAtLeast(10f),
                        shield = (100f - tick * 1.0f).coerceAtLeast(0f),
                        reloadProgress = (tick % 10) / 10f,
                        empCharge = (tick / 80f).coerceAtMost(0.95f),
                        laserCharge = (tick / 90f).coerceAtMost(0.95f),
                        nukeCharge = (tick / 100f).coerceAtMost(0.95f),
                    ),
                )
                viewModel.onProjectedOverlaySnapshot(sampleProjectedOverlay(tick))
                viewModel.onNukeFlashAlpha(if (tick in 10..20) (21 - tick) * 0.04f else 0f)
                composeRule.waitForIdle()
            }

            assertEquals(
                "AtomStrikeScreen must not recompose on steady 20 Hz gameplay HUD, overlay, or flash updates",
                baselineRootCount,
                rootComposeCount,
            )

            // Verify HUD telemetry and projected overlays still updated on screen
            composeRule.onNodeWithText("2,500").assertIsDisplayed()
            composeRule.onAllNodesWithTag("projected_enemy_bars_canvas").assertCountEquals(1)
            composeRule.onAllNodesWithText("+160").assertCountEquals(13)
            composeRule.onNodeWithText("CRIT 14").assertIsDisplayed()
        } finally {
            viewModelStore.clear()
        }
    }

    @Test
    fun `CombatHud does not recompose when only projected overlays update and batches 14 bars in one Canvas`() {
        val hud =
            GameHudState(
                phase = GamePhase.PLAYING,
                wave = 4,
                score = 4200,
                empCharge = 0.3f,
                laserCharge = 0.4f,
                nukeCharge = 0.5f,
            )
        val overlayFlow = MutableStateFlow(sampleProjectedOverlay(0))
        var hudScopeComposeCount = 0

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides false) {
                    SideEffect { hudScopeComposeCount++ }
                    CombatHud(
                        hud = hud,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                        isPaused = false,
                        projectedOverlayStateFlow = overlayFlow,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val baselineHudCount = hudScopeComposeCount

        for (tick in 1..60) {
            overlayFlow.value = sampleProjectedOverlay(tick)
            composeRule.waitForIdle()
        }

        assertEquals(
            "CombatHud must not recompose when only ProjectedOverlayState emits",
            baselineHudCount,
            hudScopeComposeCount,
        )

        // Single Canvas node renders all 14 enemy health bars
        composeRule.onAllNodesWithTag("projected_enemy_bars_canvas").assertCountEquals(1)
        // Verify floating damage popups are displayed (13 standard + 1 crit = 14)
        composeRule.onAllNodesWithText("+160").assertCountEquals(13)
        composeRule.onNodeWithText("CRIT 14").assertIsDisplayed()
    }

    @Test
    fun `SuperweaponPad does not recompose during pulse animation frames when ready or when idle or paused`() {
        composeRule.mainClock.autoAdvance = false

        var padComposeCount = 0
        var charge by mutableStateOf(0.5f)
        var freezePulses by mutableStateOf(false)

        composeRule.setContent {
            AtomStrikeTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    SideEffect { padComposeCount++ }
                    SuperweaponPad(
                        type = SuperweaponType.EMP_PULSE,
                        charge = charge,
                        icon = Icons.Filled.Bolt,
                        accentColor = AegisCyan,
                        isActive = false,
                        freezePulses = freezePulses,
                        onActivate = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        // 1. Idle (charging, not ready): advancing 1 second triggers zero recompositions
        val idleBaseline = padComposeCount
        repeat(60) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        composeRule.waitForIdle()
        assertEquals("Idle SuperweaponPad must not recompose during animation clock ticks", idleBaseline, padComposeCount)

        // 2. Ready and unpaused: transition animates in drawBehind only -> zero recompositions during frames
        composeRule.runOnIdle {
            charge = 1.0f
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.waitForIdle()
        val readyBaseline = padComposeCount
        assertTrue("Expected recomposition when charge transitioned to ready", readyBaseline > idleBaseline)
        repeat(60) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        composeRule.waitForIdle()
        assertEquals(
            "Ready SuperweaponPad must isolate pulse reads to drawBehind without recomposing",
            readyBaseline,
            padComposeCount,
        )

        // 3. Paused while ready: freezePulses = true stops transition -> zero recompositions
        composeRule.runOnIdle {
            freezePulses = true
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.waitForIdle()
        val pausedBaseline = padComposeCount
        repeat(60) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        composeRule.waitForIdle()
        assertEquals("Paused SuperweaponPad must not recompose", pausedBaseline, padComposeCount)
    }

    @Test
    fun `CombatHud isolates overdrive pulse animations and keeps sibling HUD panels quiet`() {
        composeRule.mainClock.autoAdvance = false

        var hudState by mutableStateOf(
            GameHudState(
                phase = GamePhase.PLAYING,
                overdriveActive = false,
                overdriveFraction = 0f,
                empCharge = 0.2f,
                laserCharge = 0.3f,
                nukeCharge = 0.4f,
            ),
        )
        var isPaused by mutableStateOf(false)
        var siblingComposeCount = 0

        composeRule.setContent {
            AtomStrikeTheme {
                CompositionLocalProvider(LocalReducedMotion provides false) {
                    SideEffect { siblingComposeCount++ }
                    CombatHud(
                        hud = hudState,
                        sfxEnabled = true,
                        onPause = {},
                        onToggleSfx = {},
                        onFireSuperweapon = {},
                        onSelectWarhead = {},
                        isPaused = isPaused,
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.waitForIdle()

        // Overdrive OFF: advancing clock causes 0 recompositions
        val offBaseline = siblingComposeCount
        repeat(60) { composeRule.mainClock.advanceTimeBy(16L) }
        composeRule.waitForIdle()
        assertEquals(offBaseline, siblingComposeCount)

        // Overdrive ON during PLAYING: isolated leaf composables animate without recomposing CombatHud
        composeRule.runOnIdle {
            hudState = hudState.copy(overdriveActive = true, overdriveFraction = 0.9f)
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OVERDRIVE 2X").assertIsDisplayed()

        val activeBaseline = siblingComposeCount
        repeat(60) { composeRule.mainClock.advanceTimeBy(16L) }
        composeRule.waitForIdle()
        assertEquals(
            "Active Overdrive pulse must not recompose CombatHud or sibling panels",
            activeBaseline,
            siblingComposeCount,
        )

        // Paused while Overdrive ON: freezes animations cleanly
        composeRule.runOnIdle {
            isPaused = true
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.waitForIdle()
        val pausedBaseline = siblingComposeCount
        repeat(60) { composeRule.mainClock.advanceTimeBy(16L) }
        composeRule.waitForIdle()
        assertEquals(pausedBaseline, siblingComposeCount)
    }

    @Test
    fun `CombatHud preserves all testTags and click callbacks`() {
        var pauseClicks = 0
        var sfxClicks = 0
        val firedSuperweapons = mutableListOf<SuperweaponType>()
        val selectedWarheads = mutableListOf<WarheadMode>()

        composeRule.setContent {
            AtomStrikeTheme {
                CombatHud(
                    hud =
                        GameHudState(
                            phase = GamePhase.PLAYING,
                            empCharge = 1.0f,
                            laserCharge = 1.0f,
                            nukeCharge = 1.0f,
                        ),
                    sfxEnabled = true,
                    onPause = { pauseClicks++ },
                    onToggleSfx = { sfxClicks++ },
                    onFireSuperweapon = { firedSuperweapons.add(it) },
                    onSelectWarhead = { selectedWarheads.add(it) },
                )
            }
        }

        composeRule.onNodeWithTag("hud_sfx_toggle").performClick()
        composeRule.onNodeWithTag("pause_button").performClick()
        composeRule.onNodeWithTag("warhead_thermobaric").performClick()
        composeRule.onNodeWithTag("warhead_cryo_shatter").performClick()
        composeRule.onNodeWithTag("warhead_rail_lance").performClick()
        composeRule.onNodeWithTag("superweapon_emp_pulse").performClick()
        composeRule.onNodeWithTag("superweapon_orbital_laser").performClick()
        composeRule.onNodeWithTag("superweapon_atom_strike").performClick()

        assertEquals(1, sfxClicks)
        assertEquals(1, pauseClicks)
        assertEquals(
            listOf(WarheadMode.THERMOBARIC, WarheadMode.CRYO_SHATTER, WarheadMode.RAIL_LANCE),
            selectedWarheads,
        )
        assertEquals(
            listOf(SuperweaponType.EMP_PULSE, SuperweaponType.ORBITAL_LASER, SuperweaponType.ATOM_STRIKE),
            firedSuperweapons,
        )
    }

    @Test
    fun `GameSimulation emitHudNow reuses cached activeUpgradesSnapshot across steady gameplay ticks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        val sim = GameSimulation(soundEngine)
        val snapshots = mutableListOf<GameHudState>()

        sim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    snapshots.add(state)
                }

                override fun onRunEnded(
                    runId: Long,
                    score: Int,
                    wave: Int,
                    kills: Int,
                    bossesDefeated: Int,
                    difficulty: DifficultyMode,
                    skin: SiloSkin,
                    map: BattleMap,
                ) = Unit
            }

        try {
            sim.startNewRun()
            sim.drainPendingCommands()
            snapshots.clear()

            // Emit multiple steady PLAYING ticks without changing upgrades
            sim.emitHudNow()
            sim.emitHudNow()
            sim.emitHudNow()

            assertEquals(3, snapshots.size)
            assertSame(
                "Steady PLAYING ticks must reuse cached activeUpgradesSnapshot instance",
                snapshots[0].activeUpgrades,
                snapshots[1].activeUpgrades,
            )
            assertSame(snapshots[1].activeUpgrades, snapshots[2].activeUpgrades)

            // Mutate upgrade stacks and verify snapshot refreshes and is then reused
            val beforeUpgrade = snapshots.last().activeUpgrades
            sim.setUpgradeStackForTest(UpgradeId.RAPID_AUTOLOADER, 2)
            val afterUpgrade = snapshots.last().activeUpgrades
            assertNotSame(beforeUpgrade, afterUpgrade)
            assertEquals(2, afterUpgrade[UpgradeId.RAPID_AUTOLOADER])

            sim.emitHudNow()
            assertSame(
                "Steady ticks after upgrade must reuse the new cached snapshot",
                afterUpgrade,
                snapshots.last().activeUpgrades,
            )
        } finally {
            soundEngine.release()
        }
    }

    private fun sampleProjectedOverlay(tick: Int): ProjectedOverlayState {
        val bars =
            (1..14).map { idx ->
                ProjectedEnemyBar(
                    id = idx,
                    screenX = ((idx * 0.06f) + tick * 0.002f).coerceIn(0.05f, 0.95f),
                    screenY = (0.20f + (idx % 5) * 0.12f).coerceIn(0.1f, 0.85f),
                    hpFraction = (1f - (idx * 0.05f) - tick * 0.003f).coerceIn(0.05f, 1f),
                    isFrozen = idx % 4 == 0,
                    isBoss = idx == 14,
                )
            }
        val popups =
            (1..14).map { idx ->
                ProjectedFloatingText(
                    id = idx,
                    text = if (idx == 14) "CRIT 14" else "+${100 + tick}",
                    screenX = (0.10f + idx * 0.055f).coerceIn(0.05f, 0.95f),
                    screenY = (0.30f + (idx % 4) * 0.10f - tick * 0.001f).coerceIn(0.1f, 0.85f),
                    alpha = (1f - tick * 0.01f).coerceIn(0.2f, 1f),
                    colorHex = if (idx == 14) 0xFFFFD166 else 0xFFF3F6FA,
                    isLarge = idx == 14,
                )
            }
        return ProjectedOverlayState(projectedBars = bars, projectedPopups = popups)
    }
}

package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.GameSimulation
import com.example.game.SimulationListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationPauseTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState? = null

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        simulation.setTutorialCompleted(true)
        simulation.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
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
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    private fun enterUpgradeDraft() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        val pendingSpawnsField = GameSimulation::class.java.getDeclaredField("pendingSpawns")
        pendingSpawnsField.isAccessible = true
        val pendingSpawns = pendingSpawnsField.get(simulation) as ArrayDeque<*>
        pendingSpawns.clear()
        simulation.enemies.clear()
        simulation.step(0.016f)
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertTrue(latestHud?.upgradeChoices?.isNotEmpty() == true)
    }

    @Test
    fun togglePauseRoundTripsFromPlaying() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)
    }

    @Test
    fun togglePauseRoundTripsFromUpgradeDraftKeepingChoicesIntact() {
        enterUpgradeDraft()
        val initialChoices = latestHud!!.upgradeChoices

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)
        assertEquals(initialChoices, latestHud!!.upgradeChoices)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertEquals(initialChoices, latestHud!!.upgradeChoices)
    }

    @Test
    fun pauseIfPlayingWhilePausedFromDraftDoesNotOverwritePhaseBeforePause() {
        enterUpgradeDraft()
        val initialChoices = latestHud!!.upgradeChoices

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        // Simulates lifecycle ON_PAUSE calling viewModel.pauseIfPlaying() -> simulation.pauseIfPlaying()
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.UPGRADE_DRAFT, simulation.phase)
        assertEquals(initialChoices, latestHud!!.upgradeChoices)
    }

    @Test
    fun startNewRunAndReturnToTitleResetPhaseBeforePause() {
        enterUpgradeDraft()
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)
        simulation.togglePause()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        enterUpgradeDraft()
        simulation.togglePause()
        simulation.drainPendingCommands()
        simulation.returnToTitle()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.TITLE, simulation.phase)
    }
}

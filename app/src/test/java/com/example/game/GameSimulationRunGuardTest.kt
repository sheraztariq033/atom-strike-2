package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationRunGuardTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState = GameHudState()
    private val endedRunIds = mutableListOf<Long>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine = ProceduralSoundEngine(context)
        simulation = GameSimulation(soundEngine)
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
                ) {
                    endedRunIds.add(runId)
                }
            }
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    @Test
    fun `matching runId updates game over badges`() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.triggerGameOverForTest()

        assertEquals(1, endedRunIds.size)
        val runId = endedRunIds.single()

        simulation.markRunSaveResult(
            runId = runId,
            isNewBest = true,
            unlocked = listOf(SiloSkin.OBSIDIAN_STEALTH),
        )
        simulation.drainPendingCommands()

        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertTrue(latestHud.isNewHighScore)
        assertEquals(listOf(SiloSkin.OBSIDIAN_STEALTH), latestHud.newlyUnlockedSkins)
    }

    @Test
    fun `calling startNewRun before markRunSaveResult discards late callback`() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.triggerGameOverForTest()
        val firstRunId = endedRunIds.single()

        // Player taps Play Again before async save callback arrives
        simulation.startNewRun()
        simulation.markRunSaveResult(
            runId = firstRunId,
            isNewBest = true,
            unlocked = listOf(SiloSkin.ARCTIC_AEGIS),
        )
        simulation.drainPendingCommands()

        assertEquals(GamePhase.PLAYING, latestHud.phase)
        assertFalse(latestHud.isNewHighScore)
        assertTrue(latestHud.newlyUnlockedSkins.isEmpty())

        // Even if the second run also ends, the stale firstRunId callback is still rejected
        simulation.triggerGameOverForTest()
        assertEquals(2, endedRunIds.size)
        assertTrue(endedRunIds[1] > firstRunId)

        simulation.markRunSaveResult(
            runId = firstRunId,
            isNewBest = true,
            unlocked = listOf(SiloSkin.SOLAR_TITAN),
        )
        simulation.drainPendingCommands()

        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertFalse(latestHud.isNewHighScore)
        assertTrue(latestHud.newlyUnlockedSkins.isEmpty())
    }

    @Test
    fun `calling returnToTitle before markRunSaveResult discards late callback`() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.triggerGameOverForTest()
        val firstRunId = endedRunIds.single()

        // Player returns to title before async save callback arrives
        simulation.returnToTitle()
        simulation.markRunSaveResult(
            runId = firstRunId,
            isNewBest = true,
            unlocked = listOf(SiloSkin.SOLAR_TITAN),
        )
        simulation.drainPendingCommands()

        assertEquals(GamePhase.TITLE, latestHud.phase)
        assertFalse(latestHud.isNewHighScore)
        assertTrue(latestHud.newlyUnlockedSkins.isEmpty())
    }
}

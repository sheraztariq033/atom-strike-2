package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.WaveMutator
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
class WaveMutatorAndEliteSimulationTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState = GameHudState()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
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
                ) = Unit
            }
        simulation.startNewRun()
        simulation.drainPendingCommands()
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    @Test
    fun waveMutators_activateAtWave6_andStackTwoDistinctMutatorsAtWave16() {
        for (waveNum in 1..5) {
            simulation.startWaveForTest(waveNum)
            assertTrue("Wave $waveNum should have no mutators", latestHud.activeMutators.isEmpty())
        }

        for (waveNum in 6..15) {
            simulation.startWaveForTest(waveNum)
            assertEquals("Wave $waveNum should have 1 active mutator", 1, latestHud.activeMutators.size)
            val expectedNext = latestHud.nextWaveMutators
            simulation.startWaveForTest(waveNum + 1)
            assertEquals("Next-wave mutator preview must match next wave's active mutators", expectedNext, latestHud.activeMutators)
        }

        for (waveNum in 16..22) {
            simulation.startWaveForTest(waveNum)
            assertEquals("Wave $waveNum should have 2 stacked mutators", 2, latestHud.activeMutators.size)
            assertEquals("Stacked mutators must be distinct", 2, latestHud.activeMutators.toSet().size)
        }
    }

    @Test
    fun excessWaveBudgetPast48_convertsIntoElitePromotions_andCapsConcurrentEnemies() {
        // Wave 20: countBase = 8 + 20 * 3 = 68 > 48 cap -> excessBudget = 20
        simulation.startWaveForTest(20)
        // Boss wave adds Colossus + 2 elite escorts on top of the 48 capped regular units
        assertEquals(51, simulation.pendingSpawnCountForTest())
        val eliteCount = simulation.pendingEliteCountForTest()
        assertTrue(
            "Expected excess wave budget past 48 to convert into high elite count, got $eliteCount",
            eliteCount >= 35,
        )

        // Step long enough to saturate spawner and verify concurrent enemy cap holds
        repeat(400) {
            simulation.step(0.05f)
        }
        assertTrue(
            "Concurrent active enemies (${simulation.enemies.size}) must stay within MAX_CONCURRENT_ENEMIES",
            simulation.enemies.size <= GameSimulation.MAX_CONCURRENT_ENEMIES,
        )
        assertTrue(
            "Expected spawned wave to contain elite enemies",
            simulation.enemies.any { it.isElite },
        )
    }

    @Test
    fun multiAxisWaveScaling_respectsUpperBoundsAndDamageSteps() {
        assertEquals(1.0f, GameSimulation.waveSpeedMultiplier(1), 0.0001f)
        assertEquals(1.0f, GameSimulation.waveSpeedMultiplier(5), 0.0001f)
        assertTrue(GameSimulation.waveSpeedMultiplier(10) > 1.0f)
        assertEquals(1.35f, GameSimulation.waveSpeedMultiplier(100), 0.0001f)

        assertEquals(1.0f, GameSimulation.waveAttackCadenceMultiplier(5), 0.0001f)
        assertTrue(GameSimulation.waveAttackCadenceMultiplier(10) > 1.0f)
        assertEquals(1.30f, GameSimulation.waveAttackCadenceMultiplier(100), 0.0001f)

        assertEquals(1.00f, GameSimulation.waveDamageMultiplier(5), 0.0001f)
        assertEquals(1.05f, GameSimulation.waveDamageMultiplier(6), 0.0001f)
        assertEquals(1.10f, GameSimulation.waveDamageMultiplier(11), 0.0001f)
        assertEquals(1.15f, GameSimulation.waveDamageMultiplier(16), 0.0001f)
    }

    @Test
    fun ionSquallMutator_reducesShieldRegenRate() {
        simulation.startWaveForTest(1)
        val baselineRegen = simulation.currentShieldRegenRateForTest()

        // Find a wave with ION_SQUALL active
        var ionWave = 6
        while (ionWave < 20) {
            simulation.startWaveForTest(ionWave)
            if (WaveMutator.ION_SQUALL in latestHud.activeMutators) break
            ionWave++
        }
        assertTrue("Expected to find a wave with ION_SQUALL", WaveMutator.ION_SQUALL in latestHud.activeMutators)
        assertEquals(baselineRegen * 0.60f, simulation.currentShieldRegenRateForTest(), 0.01f)
    }
}

package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DailyOpsGenerator
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyOperationDeterminismTest {
    private lateinit var soundA: ProceduralSoundEngine
    private lateinit var soundB: ProceduralSoundEngine
    private lateinit var simA: GameSimulation
    private lateinit var simB: GameSimulation
    private var hudA: GameHudState = GameHudState()
    private var hudB: GameHudState = GameHudState()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundA =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        soundB =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simA =
            GameSimulation(soundA).apply {
                listener =
                    object : SimulationListener {
                        override fun onHudSnapshot(state: GameHudState) {
                            hudA = state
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
        simB =
            GameSimulation(soundB).apply {
                listener =
                    object : SimulationListener {
                        override fun onHudSnapshot(state: GameHudState) {
                            hudB = state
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
    }

    @After
    fun tearDown() {
        simA.listener = null
        simB.listener = null
        soundA.release()
        soundB.release()
    }

    @Test
    fun sameUtcDailyOperationSeed_producesIdenticalSpawnsDepotsAndDraftChoices() {
        val opConfig = DailyOpsGenerator.toOperationConfig(DailyOpsGenerator.generateOperation(20_555L))

        simA.startDailyOperation(opConfig)
        simB.startDailyOperation(opConfig)
        simA.drainPendingCommands()
        simB.drainPendingCommands()

        assertNotNull(hudA.activeDailyOperation)
        assertEquals(opConfig, hudA.activeDailyOperation)
        assertEquals(opConfig, hudB.activeDailyOperation)
        assertEquals(opConfig.map, hudA.selectedMap)
        assertEquals(opConfig.difficulty, hudA.difficulty)

        // Fuel depots spawned at wave 1 must be byte-for-byte identical
        assertEquals(simA.fuelDepots.size, simB.fuelDepots.size)
        simA.fuelDepots.zip(simB.fuelDepots).forEach { (a, b) ->
            assertEquals(a.x, b.x, 0.0001f)
            assertEquals(a.z, b.z, 0.0001f)
        }

        // Step 120 frames (~2 seconds) so multiple enemies spawn and move
        repeat(120) {
            simA.step(1f / 60f)
            simB.step(1f / 60f)
        }

        assertTrue("Expected enemies to spawn during seeded Daily Op", simA.enemies.isNotEmpty())
        assertEquals(simA.enemies.size, simB.enemies.size)
        simA.enemies.zip(simB.enemies).forEach { (a, b) ->
            assertEquals(a.archetype, b.archetype)
            assertEquals(a.x, b.x, 0.0001f)
            assertEquals(a.z, b.z, 0.0001f)
            assertEquals(a.maxHp, b.maxHp, 0.0001f)
            assertEquals(a.hp, b.hp, 0.0001f)
        }

        // Open upgrade draft on both simulations and verify identical choices
        simA.openUpgradeDraft()
        simB.openUpgradeDraft()

        assertEquals(GamePhase.UPGRADE_DRAFT, hudA.phase)
        assertEquals(GamePhase.UPGRADE_DRAFT, hudB.phase)
        assertEquals(
            hudA.upgradeChoices.map { it.id },
            hudB.upgradeChoices.map { it.id },
        )

        // Reroll draft must also be deterministic
        simA.rerollUpgradeDraft()
        simB.rerollUpgradeDraft()
        simA.drainPendingCommands()
        simB.drainPendingCommands()
        assertEquals(
            hudA.upgradeChoices.map { it.id },
            hudB.upgradeChoices.map { it.id },
        )
    }
}

package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.RunCheckpoint
import com.example.data.SiloSkin
import com.example.data.UpgradeId
import com.example.data.WarheadMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameSimulationCheckpointTest {
    private lateinit var soundEngine: ProceduralSoundEngine

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    @Test
    fun `clearing wave 1 emits UPGRADE_DRAFT checkpoint and restoring preserves exact 3 upgrade choices`() {
        val sim = GameSimulation(soundEngine)
        val checkpoints = mutableListOf<RunCheckpoint>()
        var latestHud = GameHudState()
        sim.listener =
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

                override fun onCheckpointReady(checkpoint: RunCheckpoint) {
                    checkpoints.add(checkpoint)
                }
            }

        sim.setTutorialCompleted(true)
        sim.selectMap(BattleMap.OBSIDIAN_CALDERA)
        sim.setSkin(SiloSkin.OBSIDIAN_STEALTH)
        sim.setDifficulty(DifficultyMode.HARDCORE)
        sim.startNewRun()
        sim.selectWarheadMode(WarheadMode.RAIL_LANCE)
        sim.drainPendingCommands()

        // Drain all Wave 1 enemies and step once to trigger openUpgradeDraft()
        val pendingField = GameSimulation::class.java.getDeclaredField("pendingSpawns")
        pendingField.isAccessible = true
        (pendingField.get(sim) as ArrayDeque<*>).clear()
        sim.enemies.clear()
        sim.step(0.016f)

        assertEquals(GamePhase.UPGRADE_DRAFT, sim.phase)
        assertEquals(1, checkpoints.size)
        val draftCheckpoint = checkpoints.last()
        assertEquals(GamePhase.UPGRADE_DRAFT, draftCheckpoint.activePhase)
        assertEquals(1, draftCheckpoint.wave)
        assertEquals(3, draftCheckpoint.pendingUpgradeChoices.size)
        assertEquals(BattleMap.OBSIDIAN_CALDERA, draftCheckpoint.map)
        assertEquals(SiloSkin.OBSIDIAN_STEALTH, draftCheckpoint.skin)
        assertEquals(DifficultyMode.HARDCORE, draftCheckpoint.difficulty)
        assertEquals(WarheadMode.RAIL_LANCE, draftCheckpoint.warheadMode)

        // Restore into a fresh GameSimulation instance (simulating process death & relaunch)
        val restoredSim = GameSimulation(soundEngine)
        var restoredHud = GameHudState()
        restoredSim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    restoredHud = state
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
        restoredSim.restoreCheckpoint(draftCheckpoint)
        restoredSim.drainPendingCommands()

        assertEquals(GamePhase.UPGRADE_DRAFT, restoredSim.phase)
        assertEquals(draftCheckpoint.pendingUpgradeChoices, restoredHud.upgradeChoices.map { it.id })
        assertEquals(BattleMap.OBSIDIAN_CALDERA, restoredSim.selectedMap)
        assertEquals(BattleMap.OBSIDIAN_CALDERA, TerrainHeightfield.activeMap)
        assertEquals(SiloSkin.OBSIDIAN_STEALTH, restoredSim.selectedSkin)
        assertEquals(DifficultyMode.HARDCORE, restoredSim.difficulty)
        assertEquals(WarheadMode.RAIL_LANCE, restoredSim.warheadMode)
        assertEquals(latestHud.upgradeChoices.map { it.id }, restoredHud.upgradeChoices.map { it.id })
    }

    @Test
    fun `selecting upgrade emits wave 2 PLAYING checkpoint and restoring starts wave 2 with exact stats`() {
        val sim = GameSimulation(soundEngine)
        val checkpoints = mutableListOf<RunCheckpoint>()
        var latestHud = GameHudState()
        sim.listener =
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

                override fun onCheckpointReady(checkpoint: RunCheckpoint) {
                    checkpoints.add(checkpoint)
                }
            }

        sim.setTutorialCompleted(true)
        sim.selectMap(BattleMap.GLACIER_OUTPOST)
        sim.setSkin(SiloSkin.ARCTIC_AEGIS)
        sim.setDifficulty(DifficultyMode.OVERDRIVE)
        sim.startNewRun()
        sim.drainPendingCommands()

        // Clear Wave 1 into UPGRADE_DRAFT
        val pendingField = GameSimulation::class.java.getDeclaredField("pendingSpawns")
        pendingField.isAccessible = true
        (pendingField.get(sim) as ArrayDeque<*>).clear()
        sim.enemies.clear()
        sim.step(0.016f)

        val picked = latestHud.upgradeChoices.first()
        sim.selectUpgrade(picked)
        sim.drainPendingCommands()

        assertEquals(GamePhase.PLAYING, sim.phase)
        assertTrue(checkpoints.size >= 2)
        val wave2Checkpoint = checkpoints.last()
        assertEquals(GamePhase.PLAYING, wave2Checkpoint.activePhase)
        assertEquals(2, wave2Checkpoint.wave)
        assertEquals(1, wave2Checkpoint.upgradeStacks[picked.id])
        assertTrue(wave2Checkpoint.pendingUpgradeChoices.isEmpty())

        // Restore Wave 2 into a brand new simulation
        val restoredSim = GameSimulation(soundEngine)
        var restoredHud = GameHudState()
        restoredSim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    restoredHud = state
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
        restoredSim.restoreCheckpoint(wave2Checkpoint)
        restoredSim.drainPendingCommands()

        assertEquals(GamePhase.PLAYING, restoredSim.phase)
        assertEquals(2, restoredHud.wave)
        assertEquals(BattleMap.GLACIER_OUTPOST, restoredHud.selectedMap)
        assertEquals(SiloSkin.ARCTIC_AEGIS, restoredHud.selectedSkin)
        assertEquals(DifficultyMode.OVERDRIVE, restoredHud.difficulty)
        assertEquals(mapOf(picked.id to 1), restoredHud.activeUpgrades)
        assertEquals(wave2Checkpoint.hull, restoredHud.hull, 0.01f)
        assertEquals(wave2Checkpoint.maxHull, restoredHud.maxHull, 0.01f)
        assertEquals(wave2Checkpoint.shield, restoredHud.shield, 0.01f)
        assertEquals(wave2Checkpoint.maxShield, restoredHud.maxShield, 0.01f)
        assertTrue(restoredHud.waveEnemiesRemaining > 0)
    }

    @Test
    fun `captureCheckpoint returns null on TITLE and non-null on PAUSED`() {
        val sim = GameSimulation(soundEngine)
        val emitted = mutableListOf<RunCheckpoint>()
        sim.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) = Unit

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

                override fun onCheckpointReady(checkpoint: RunCheckpoint) {
                    emitted.add(checkpoint)
                }
            }
        assertNull(sim.captureCheckpoint())

        sim.startNewRun()
        sim.pauseIfPlaying()
        sim.requestCheckpoint()
        sim.drainPendingCommands()
        val pausedCheckpoint = sim.captureCheckpoint()
        assertNotNull(pausedCheckpoint)
        assertEquals(GamePhase.PAUSED, pausedCheckpoint!!.activePhase)
        assertEquals(1, emitted.size)
        assertEquals(GamePhase.PAUSED, emitted.first().activePhase)

        sim.returnToTitle()
        sim.drainPendingCommands()
        assertNull(sim.captureCheckpoint())
    }
}

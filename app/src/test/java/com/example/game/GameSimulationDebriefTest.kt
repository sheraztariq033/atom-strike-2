package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.EnemyArchetype
import com.example.data.SiloSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationDebriefTest {
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState = GameHudState()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation =
            GameSimulation(soundEngine).apply {
                setTutorialCompleted(true)
            }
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

    @Test
    fun enemyBeamDestroyingSiloRecordsExactDefeatSource() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        repeat(8) { idx ->
            simulation.enemies.add(
                EnemyUnit(
                    id = 990 + idx,
                    archetype = EnemyArchetype.COLOSSUS,
                    x = TerrainHeightfield.SILO_X,
                    y = 0f,
                    z = TerrainHeightfield.SILO_Z - 5f,
                    hp = 50_000f,
                    maxHp = 50_000f,
                    attackCooldown = 0.01f,
                ),
            )
        }

        // Step until Colossus beam destroys shield + hull
        var steps = 0
        while (latestHud.phase == GamePhase.PLAYING && steps < 600) {
            simulation.step(0.05f)
            steps++
        }

        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertEquals(DefeatSource.COLOSSUS, latestHud.defeatSource)
        assertEquals(EnemyArchetype.COLOSSUS.label, latestHud.defeatSource?.displayName)
        assertEquals(EnemyArchetype.COLOSSUS.tacticalTip, latestHud.defeatSource?.tacticalTip)
    }

    @Test
    fun enemyShotDestroyingSiloRecordsExactDefeatSource() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        simulation.enemyShots.clear()
        simulation.enemyShots.add(
            EnemyShot(
                x = TerrainHeightfield.SILO_X,
                y = 2f,
                z = TerrainHeightfield.SILO_Z - 4f,
                targetX = TerrainHeightfield.SILO_X,
                targetY = 1.6f,
                targetZ = TerrainHeightfield.SILO_Z,
                startX = TerrainHeightfield.SILO_X,
                startY = 2f,
                startZ = TerrainHeightfield.SILO_Z - 4f,
                duration = 0.02f,
                damage = 500f,
                isLaserBolt = false,
                source = DefeatSource.MORTAR,
            ),
        )

        simulation.step(0.05f)

        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertEquals(DefeatSource.MORTAR, latestHud.defeatSource)
        assertEquals(EnemyArchetype.MORTAR.tacticalTip, latestHud.defeatSource?.tacticalTip)
    }

    @Test
    fun meteorStrikeDestroyingSiloRecordsMeteorDefeatSource() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        simulation.meteors.clear()
        // Spawn enough near-silo meteors to deplete shield + hull in one step
        repeat(12) { idx ->
            simulation.meteors.add(
                MeteorStrike(
                    id = 1000 + idx,
                    targetX = TerrainHeightfield.SILO_X,
                    targetY = 0f,
                    targetZ = TerrainHeightfield.SILO_Z - 2f,
                    startX = TerrainHeightfield.SILO_X,
                    startY = 10f,
                    startZ = TerrainHeightfield.SILO_Z - 2f,
                    duration = 0.02f,
                ),
            )
        }

        simulation.step(0.05f)

        assertEquals(GamePhase.GAME_OVER, latestHud.phase)
        assertEquals(DefeatSource.METEOR_STRIKE, latestHud.defeatSource)
        assertEquals("Meteor Strike", latestHud.defeatSource?.displayName)
    }

    @Test
    fun peakComboPersistsAfterComboExpiresAndResetsOnRedeploy() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        simulation.fuelDepots.clear()
        simulation.fuelDepots.add(FuelDepot(id = 500, x = 0f, y = 0f, z = -10f))
        // Keep an alive enemy far away so wave doesn't end immediately
        simulation.enemies.add(
            EnemyUnit(
                id = 501,
                archetype = EnemyArchetype.COLOSSUS,
                x = 0f,
                y = 0f,
                z = -40f,
                hp = 9999f,
                maxHp = 9999f,
                attackCooldown = 99f,
            ),
        )
        // Fire a warhead directly onto the fuel depot (adds +3 combo)
        simulation.missiles.add(
            MissileProjectile(
                id = 502,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 3f,
                startZ = 0f,
                targetX = 0f,
                targetY = 0f,
                targetZ = -10f,
                apexHeight = 5f,
                duration = 0.02f,
                damage = 50f,
                blastRadius = 4f,
            ),
        )

        simulation.step(0.05f)
        assertTrue("Expected peakCombo >= 3, got ${latestHud.peakCombo}", latestHud.peakCombo >= 3)
        val recordedPeak = latestHud.peakCombo

        // Advance past 4.0s combo timer so active combo drops to 0
        repeat(100) { simulation.step(0.05f) }
        assertEquals(0, latestHud.combo)
        assertEquals(recordedPeak, latestHud.peakCombo)

        // Redeploy resets peakCombo and defeatSource
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(0, latestHud.peakCombo)
        assertNull(latestHud.defeatSource)
    }
}

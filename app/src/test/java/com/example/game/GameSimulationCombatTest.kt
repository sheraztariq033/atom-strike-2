package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.EnemyArchetype
import com.example.data.SiloSkin
import com.example.data.WarheadMode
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
class GameSimulationCombatTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private var latestHud: GameHudState = GameHudState()
    private var latestOverlay: ProjectedOverlayState = ProjectedOverlayState()
    private var nextTestId = 10_000
    private var anchorEnemyId = -1

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        simulation.screenProjector = { _, _, _, out ->
            out[0] = 0.5f
            out[1] = 0.5f
            true
        }
        simulation.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud = state
                }

                override fun onProjectedOverlaySnapshot(state: ProjectedOverlayState) {
                    latestOverlay = state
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
        simulation.setTutorialCompleted(true)
        simulation.selectMap(BattleMap.TOKYO)
        simulation.startNewRun()
        simulation.drainPendingCommands()
        clearFieldWithAnchorEnemy()
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    /** Clears active entities and keeps one distant immortal enemy so the wave stays active. */
    private fun clearFieldWithAnchorEnemy() {
        simulation.enemies.clear()
        simulation.missiles.clear()
        simulation.enemyShots.clear()
        simulation.fuelDepots.clear()
        simulation.supplyPods.clear()
        simulation.meteors.clear()
        anchorEnemyId = nextTestId++
        simulation.enemies.add(
            EnemyUnit(
                id = anchorEnemyId,
                archetype = EnemyArchetype.COLOSSUS,
                x = 0f,
                y = 0f,
                z = -42f,
                hp = 100_000f,
                maxHp = 100_000f,
                attackCooldown = 999f,
            ),
        )
    }

    private fun killEnemies(
        count: Int,
        x: Float = 0f,
        z: Float = -18f,
    ) {
        repeat(count) {
            simulation.enemies.add(
                EnemyUnit(
                    id = nextTestId++,
                    archetype = EnemyArchetype.ARACHNID,
                    x = x,
                    y = TerrainHeightfield.getHeight(x, z),
                    z = z,
                    hp = 10f,
                    maxHp = 10f,
                    attackCooldown = 99f,
                ),
            )
        }
        simulation.missiles.add(
            MissileProjectile(
                id = nextTestId++,
                kind = WarheadKind.STANDARD,
                startX = x,
                startY = 4f,
                startZ = z,
                targetX = x,
                targetY = TerrainHeightfield.getHeight(x, z),
                targetZ = z,
                apexHeight = 2f,
                duration = 0.02f,
                damage = 100f,
                blastRadius = 4f,
            ),
        )
        simulation.step(0.05f)
    }

    @Test
    fun overdriveTriggersAtComboEightFromKills() {
        killEnemies(7)
        assertEquals(7, latestHud.combo)
        assertFalse(latestHud.overdriveActive)

        killEnemies(1)
        assertEquals(8, latestHud.combo)
        assertTrue(latestHud.overdriveActive)
        assertTrue(simulation.overdriveTimer > 7.0f)
    }

    @Test
    fun overdriveTriggersOnFuelDepotComboJumpWithoutDoubleTriggeringChainedDepots() {
        killEnemies(6)
        assertEquals(6, latestHud.combo)
        assertFalse(latestHud.overdriveActive)

        val x = 0f
        val z = -15f
        val y = TerrainHeightfield.getHeight(x, z)
        // Two adjacent fuel depots that will chain-detonate in the same blast (+3 and +3 combo)
        simulation.fuelDepots.add(FuelDepot(id = nextTestId++, x = x, y = y, z = z))
        simulation.fuelDepots.add(FuelDepot(id = nextTestId++, x = x + 3f, y = y, z = z))
        simulation.missiles.add(
            MissileProjectile(
                id = nextTestId++,
                kind = WarheadKind.STANDARD,
                startX = x,
                startY = 4f,
                startZ = z,
                targetX = x,
                targetY = y,
                targetZ = z,
                apexHeight = 2f,
                duration = 0.02f,
                damage = 50f,
                blastRadius = 4f,
            ),
        )

        simulation.step(0.05f)

        assertEquals(12, latestHud.combo)
        assertTrue(latestHud.overdriveActive)
        assertEquals("OVERDRIVE FEVER! 2x FIRE RATE & SCORE", latestHud.calloutBanner)
        val overdrivePopups = latestOverlay.projectedPopups.count { it.text == "OVERDRIVE!" }
        assertEquals("Chained depots must only trigger Overdrive once", 1, overdrivePopups)
    }

    private fun stepKeepingOnlyAnchor(dt: Float = 0.05f) {
        simulation.enemies.removeAll { it.id != anchorEnemyId }
        simulation.step(dt)
    }

    @Test
    fun overdriveRetriggersAfterEightNewComboPointsPostExpiryAndResetsOnComboDrop() {
        // Trigger first Overdrive at combo 8
        killEnemies(8)
        assertTrue(latestHud.overdriveActive)

        // Keep combo alive with periodic kills while Overdrive expires (7.5s duration, 4.0s combo timer).
        var elapsed = 0f
        var sinceLastKill = 0f
        while (simulation.overdriveTimer > 0f && elapsed < 12f) {
            if (sinceLastKill >= 2.6f) {
                killEnemies(1)
                sinceLastKill = 0f
            }
            stepKeepingOnlyAnchor(0.05f)
            elapsed += 0.05f
            sinceLastKill += 0.05f
        }
        assertFalse("Overdrive should have expired", latestHud.overdriveActive)
        val comboAtExpiry = latestHud.combo
        assertTrue("Combo should remain active after Overdrive expires", comboAtExpiry >= 8)

        // 7 more kills should not retrigger Overdrive yet
        simulation.enemies.removeAll { it.id != anchorEnemyId }
        killEnemies(7)
        assertEquals(comboAtExpiry + 7, latestHud.combo)
        assertFalse(latestHud.overdriveActive)

        // 8th new combo point retriggers Overdrive
        simulation.enemies.removeAll { it.id != anchorEnemyId }
        killEnemies(1)
        assertEquals(comboAtExpiry + 8, latestHud.combo)
        assertTrue(latestHud.overdriveActive)

        // Let both Overdrive and combo fully expire; next threshold must reset to 8
        repeat(200) { stepKeepingOnlyAnchor(0.05f) }
        assertEquals(0, latestHud.combo)
        assertFalse(latestHud.overdriveActive)

        simulation.enemies.removeAll { it.id != anchorEnemyId }
        killEnemies(8)
        assertEquals(8, latestHud.combo)
        assertTrue(latestHud.overdriveActive)
    }

    @Test
    fun overdriveAppliesTwoXPlayerFireRateAndMatchesHudReloadProgress() {
        // Emerald Wasteland has fireRateMultiplier = 1.0f; Thermobaric cooldownMult = 1.0f -> base cooldown = 0.44s.
        simulation.selectMap(BattleMap.EMERALD_WASTELAND)
        simulation.startNewRun()
        simulation.drainPendingCommands()
        clearFieldWithAnchorEnemy()
        simulation.selectWarheadMode(WarheadMode.THERMOBARIC)
        simulation.drainPendingCommands()

        // Without Overdrive: firing sets cooldown to 0.44s, so after 0.25s a second shot is blocked.
        simulation.onBattlefieldTouchDown(0f, 0f, -14f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals(1, simulation.missiles.size)

        repeat(5) { stepKeepingOnlyAnchor(0.05f) } // 0.25s elapsed
        simulation.onBattlefieldTouchDown(0f, 0f, -14f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals("Second shot should still be on cooldown without Overdrive", 1, simulation.missiles.size)

        // Wait for cooldown to finish and clear missiles, then activate Overdrive.
        repeat(10) { stepKeepingOnlyAnchor(0.05f) }
        simulation.missiles.clear()
        killEnemies(8)
        assertTrue(latestHud.overdriveActive)
        simulation.missiles.clear()

        // During Overdrive (2.0x fire rate): cooldown = 0.44f / 2.0f = 0.22s.
        simulation.onBattlefieldTouchDown(0f, 0f, -14f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals(1, simulation.missiles.size)

        // After 0.10s (2 steps of 0.05s), reloadProgress = 1 - (0.12 / 0.22) ~= 0.4545
        stepKeepingOnlyAnchor(0.05f)
        stepKeepingOnlyAnchor(0.05f)
        val expectedCd = 0.44f / (GameSimulation.OVERDRIVE_FIRE_RATE_MULT * BattleMap.EMERALD_WASTELAND.fireRateMultiplier)
        val expectedProgress = 1f - ((expectedCd - 0.10f) / expectedCd)
        assertEquals(expectedProgress, latestHud.reloadProgress, 0.02f)

        // After another 0.15s (total 0.25s > 0.22s), second shot must fire immediately.
        repeat(3) { stepKeepingOnlyAnchor(0.05f) }
        simulation.onBattlefieldTouchDown(0f, 0f, -14f)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()
        assertEquals("Second shot should fire at 2.0x Overdrive fire rate", 2, simulation.missiles.size)
    }

    @Test
    fun railLancePrecisionHitAppliesCritMultiplierAndStacksWithFrozenShatter() {
        val x = 0f
        val z = -16f
        val y = TerrainHeightfield.getHeight(x, z)
        val baseDamage = 100f

        val normalTarget =
            EnemyUnit(
                id = nextTestId++,
                archetype = EnemyArchetype.COLOSSUS,
                x = x,
                y = y,
                z = z,
                hp = 1000f,
                maxHp = 1000f,
                attackCooldown = 99f,
            )
        simulation.enemies.add(normalTarget)
        simulation.missiles.add(
            MissileProjectile(
                id = nextTestId++,
                kind = WarheadKind.RAIL,
                startX = x,
                startY = 4f,
                startZ = z,
                targetX = x,
                targetY = y,
                targetZ = z,
                apexHeight = 2f,
                duration = 0.02f,
                damage = baseDamage,
                blastRadius = 4f,
            ),
        )
        simulation.step(0.05f)

        val expectedCritDamage = baseDamage * GameSimulation.RAIL_CRIT_MULT
        assertEquals(1000f - expectedCritDamage, normalTarget.hp, 0.05f)
        assertTrue(
            "Expected CRIT popup matching dealt damage",
            latestOverlay.projectedPopups.any { it.text == "CRIT ${expectedCritDamage.toInt()}!" },
        )

        // Frozen target hit by Rail Lance center should apply both shatter (1.55x) and rail crit (1.25x)
        // while keeping SHATTER callout priority.
        val frozenTarget =
            EnemyUnit(
                id = nextTestId++,
                archetype = EnemyArchetype.COLOSSUS,
                x = x + 12f,
                y = TerrainHeightfield.getHeight(x + 12f, z),
                z = z,
                hp = 1000f,
                maxHp = 1000f,
                freezeTimer = 4.0f,
                attackCooldown = 99f,
            )
        simulation.enemies.add(frozenTarget)
        simulation.missiles.add(
            MissileProjectile(
                id = nextTestId++,
                kind = WarheadKind.RAIL,
                startX = frozenTarget.x,
                startY = 4f,
                startZ = z,
                targetX = frozenTarget.x,
                targetY = frozenTarget.y,
                targetZ = z,
                apexHeight = 2f,
                duration = 0.02f,
                damage = baseDamage,
                blastRadius = 4f,
            ),
        )
        simulation.step(0.05f)

        val expectedShatterRailDamage = baseDamage * 1.55f * GameSimulation.RAIL_CRIT_MULT
        assertEquals(1000f - expectedShatterRailDamage, frozenTarget.hp, 0.05f)
        assertTrue(
            "Expected SHATTER popup priority on frozen Rail Lance crit",
            latestOverlay.projectedPopups.any { it.text == "SHATTER ${expectedShatterRailDamage.toInt()}!" },
        )
    }

    @Test
    fun emeraldWastelandPreservesSupplyPodRateMultiplierAcrossRespawns() {
        simulation.selectMap(BattleMap.EMERALD_WASTELAND)
        simulation.startNewRun()
        simulation.drainPendingCommands()
        clearFieldWithAnchorEnemy()

        // Initial wave supply pod timer: 8.0f / 1.5f = 5.333s
        var initialElapsed = 0f
        while (simulation.supplyPods.isEmpty() && initialElapsed < 10f) {
            simulation.step(0.05f)
            initialElapsed += 0.05f
        }
        assertEquals(1, simulation.supplyPods.size)
        assertEquals(8.0f / 1.5f, initialElapsed, 0.15f)

        // Subsequent respawns: (10..17) / 1.5f = [6.667s, 11.333s]
        val minExpected = 10f / BattleMap.EMERALD_WASTELAND.supplyPodRateMultiplier - 0.1f
        val maxExpected = 17f / BattleMap.EMERALD_WASTELAND.supplyPodRateMultiplier + 0.15f
        repeat(10) { attempt ->
            simulation.supplyPods.clear()
            var respawnElapsed = 0f
            while (simulation.supplyPods.isEmpty() && respawnElapsed < 20f) {
                simulation.step(0.05f)
                respawnElapsed += 0.05f
            }
            assertEquals("Pod should spawn on attempt $attempt", 1, simulation.supplyPods.size)
            assertTrue(
                "Respawn $attempt took ${respawnElapsed}s; expected in [$minExpected, $maxExpected]",
                respawnElapsed in minExpected..maxExpected,
            )
        }
    }
}

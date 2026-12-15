package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.EnemyArchetype
import com.example.data.SiloSkin
import com.example.data.UpgradeId
import com.example.data.WarheadMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.atan2

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationRefactorVerificationTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private val latestHud = AtomicReference<GameHudState?>(null)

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
                    latestHud.set(state)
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

    private fun startCleanRun(map: BattleMap = BattleMap.TOKYO) {
        simulation.setMap(map)
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.enemies.clear()
        simulation.fuelDepots.clear()
        simulation.supplyPods.clear()
        simulation.meteors.clear()
        simulation.missiles.clear()
        simulation.explosions.clear()
        simulation.shockwaves.clear()
        simulation.particles.clear()
        simulation.tracers.clear()
        simulation.reticles.clear()
        simulation.craters.clear()
        simulation.shieldRipples.clear()
    }

    @Test
    fun fireCooldownAndHudReloadProgressMatchAcrossUpgradesModesAndMaps() {
        val cases =
            listOf(
                Triple(BattleMap.TOKYO, WarheadMode.THERMOBARIC, 0),
                Triple(BattleMap.NEW_YORK, WarheadMode.CRYO_SHATTER, 2),
                Triple(BattleMap.LONDON, WarheadMode.RAIL_LANCE, 5),
            )

        for ((map, mode, autoloaderStacks) in cases) {
            startCleanRun(map)
            simulation.selectWarheadMode(mode)
            simulation.drainPendingCommands()
            simulation.setUpgradeStackForTest(UpgradeId.RAPID_AUTOLOADER, autoloaderStacks)

            val expectedBonus = (1f + autoloaderStacks * 0.22f) * map.fireRateMultiplier
            val expectedCooldown = (0.44f * mode.cooldownMult / expectedBonus).coerceAtLeast(0.11f)

            // Fire a single salvo (tap down + up)
            simulation.onBattlefieldTouchDown(0f, 0f, -12f)
            simulation.onBattlefieldTouchUp()
            simulation.drainPendingCommands()
            assertEquals(1, simulation.missiles.size)

            simulation.emitHudNow()
            assertEquals(0f, latestHud.get()!!.reloadProgress, 0.0001f)

            // Step by a small delta and verify HUD reloadProgress matches 1 - (cd - dt) / cd = dt / cd
            val dt = 0.05f
            simulation.step(dt)
            simulation.emitHudNow()
            val expectedProgress = (dt / expectedCooldown).coerceIn(0f, 1f)
            assertEquals(expectedProgress, latestHud.get()!!.reloadProgress, 0.001f)

            // Attempting to fire while still on cooldown must not launch a second missile immediately
            val remainingCooldown = expectedCooldown - dt
            val tapBuffered = dt < expectedCooldown - 0.01f && remainingCooldown <= GameSimulation.FIRE_INPUT_BUFFER_SEC
            if (dt < expectedCooldown - 0.01f) {
                simulation.onBattlefieldTouchDown(2f, 0f, -12f)
                simulation.onBattlefieldTouchUp()
                simulation.drainPendingCommands()
                assertEquals(1, simulation.missiles.size)
            }

            // Step past remaining cooldown and verify a second salvo fires (automatically if buffered, or on next tap)
            var elapsed = dt
            while (elapsed < expectedCooldown + 0.02f) {
                simulation.step(0.05f)
                elapsed += 0.05f
            }
            simulation.emitHudNow()
            if (tapBuffered) {
                assertEquals(2, simulation.missiles.size)
            } else {
                assertEquals(1f, latestHud.get()!!.reloadProgress, 0.0001f)

                simulation.onBattlefieldTouchDown(2f, 0f, -12f)
                simulation.onBattlefieldTouchUp()
                simulation.drainPendingCommands()
                assertEquals(2, simulation.missiles.size)
            }
        }
    }

    @Test
    fun launchedMissileAndReticleMatchCurrentPreviewRadius() {
        val cases =
            listOf(
                Triple(BattleMap.TOKYO, WarheadMode.THERMOBARIC, 0),
                Triple(BattleMap.GLACIER_OUTPOST, WarheadMode.CRYO_SHATTER, 2),
                Triple(BattleMap.OBSIDIAN_CALDERA, WarheadMode.RAIL_LANCE, 3),
            )

        for ((map, mode, blastStacks) in cases) {
            startCleanRun(map)
            simulation.selectWarheadMode(mode)
            simulation.drainPendingCommands()
            simulation.setUpgradeStackForTest(UpgradeId.THERMOBARIC_BLAST, blastStacks)

            val expectedRadius =
                4.6f * (1f + blastStacks * 0.25f) * mode.radiusMult * map.blastRadiusMultiplier
            assertEquals(expectedRadius, simulation.currentPreviewRadius, 0.0001f)

            simulation.onBattlefieldTouchDown(0f, 0f, -15f)
            simulation.onBattlefieldTouchUp()
            simulation.drainPendingCommands()

            assertEquals(1, simulation.missiles.size)
            assertEquals(1, simulation.reticles.size)
            assertEquals(simulation.currentPreviewRadius, simulation.missiles.first().blastRadius, 0.0001f)
            assertEquals(simulation.currentPreviewRadius, simulation.reticles.first().radius, 0.0001f)
        }
    }

    @Test
    fun standardSplashChecksSupplyPodsBeforeFuelDepots() {
        startCleanRun()
        val ty = TerrainHeightfield.getHeight(0f, -12f)

        // Place a supply pod and a fuel depot inside the missile's blast radius
        // but far enough apart (>11f) that neither's chain blast overlaps the other
        simulation.supplyPods.add(
            SupplyPod(id = 1, x = -3.0f, y = ty, z = -12f, groundY = ty, landed = true),
        )
        simulation.fuelDepots.add(
            FuelDepot(id = 2, x = 3.0f, y = ty, z = -12f),
        )
        simulation.enemies.add(
            EnemyUnit(id = 3, archetype = EnemyArchetype.ARACHNID, x = 0f, y = ty, z = -12f, hp = 10f, maxHp = 10f),
        )

        simulation.missiles.add(
            MissileProjectile(
                id = 10,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 3.4f,
                startZ = TerrainHeightfield.SILO_Z,
                targetX = 0f,
                targetY = ty,
                targetZ = -12f,
                apexHeight = 10f,
                duration = 0.05f,
                damage = 50f,
                blastRadius = 4.6f,
                elapsed = 0.04f,
            ),
        )

        simulation.step(0.02f)

        assertTrue("Enemy should be killed by splash", simulation.enemies.isEmpty())
        assertTrue("Supply pod should be detonated", simulation.supplyPods.isEmpty())
        assertTrue("Fuel depot should be detonated", simulation.fuelDepots.isEmpty())

        // Supply pod shockwave (r=0.25, g=1.0, b=0.78) must precede fuel depot shockwave (r=1.0, g=0.55, b=0.14)
        val podIdx = simulation.shockwaves.indexOfFirst { it.r == 0.25f && it.g == 1.0f && it.b == 0.78f }
        val depotIdx = simulation.shockwaves.indexOfFirst { it.r == 1.0f && it.g == 0.55f && it.b == 0.14f }
        assertTrue("Expected supply pod shockwave", podIdx >= 0)
        assertTrue("Expected fuel depot shockwave", depotIdx >= 0)
        assertTrue(
            "applySplashImpact must check supply pods before fuel depots (podIdx=$podIdx, depotIdx=$depotIdx)",
            podIdx < depotIdx,
        )
    }

    @Test
    fun fuelDepotChainReactionRecursesOnDepotsBeforeSupplyPods() {
        startCleanRun()
        val ty = TerrainHeightfield.getHeight(0f, -12f)

        // Depot A is triggered directly by the missile (within blastRadius * 1.12 + 1.5).
        // Depot B and Pod P are outside the missile's direct radius, but within Depot A's 9.5f chain radius.
        simulation.fuelDepots.add(FuelDepot(id = 1, x = 0f, y = ty, z = -12f))
        simulation.fuelDepots.add(FuelDepot(id = 2, x = 8.0f, y = ty, z = -12f))
        simulation.supplyPods.add(
            SupplyPod(id = 3, x = -8.0f, y = ty, z = -12f, groundY = ty, landed = true),
        )

        simulation.missiles.add(
            MissileProjectile(
                id = 11,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 3.4f,
                startZ = TerrainHeightfield.SILO_Z,
                targetX = 0f,
                targetY = ty,
                targetZ = -12f,
                apexHeight = 10f,
                duration = 0.05f,
                damage = 50f,
                blastRadius = 3.0f,
                elapsed = 0.04f,
            ),
        )

        simulation.step(0.02f)

        assertTrue("Both fuel depots should chain-detonate", simulation.fuelDepots.isEmpty())
        assertTrue("Nearby supply pod should chain-detonate", simulation.supplyPods.isEmpty())

        // Depot A and recursive Depot B shockwaves (r=1.0, g=0.55, b=0.14) must BOTH precede Pod P's shockwave (r=0.25, g=1.0, b=0.78)
        val depotIndices =
            simulation.shockwaves.mapIndexedNotNull { idx, sw ->
                if (sw.r == 1.0f && sw.g == 0.55f && sw.b == 0.14f) idx else null
            }
        val podIdx = simulation.shockwaves.indexOfFirst { it.r == 0.25f && it.g == 1.0f && it.b == 0.78f }

        assertEquals("Expected 2 chained fuel depot shockwaves", 2, depotIndices.size)
        assertTrue("Expected chained supply pod shockwave", podIdx >= 0)
        assertTrue(
            "checkFuelDepotsInRadius must recurse into chained depots before checking supply pods (depots=$depotIndices, pod=$podIdx)",
            depotIndices.last() < podIdx,
        )
    }

    @Test
    fun vfxExpirationAndParticlesGravityAndPausedShieldRipples() {
        startCleanRun()
        // Keep an enemy alive so stepping doesn't transition to UPGRADE_DRAFT
        simulation.enemies.add(
            EnemyUnit(id = 1, archetype = EnemyArchetype.COLOSSUS, x = 0f, y = 0f, z = -35f, hp = 5000f, maxHp = 5000f, stunTimer = 10f),
        )

        simulation.explosions.add(ExplosionVfx(0f, 0f, -10f, 3f, duration = 0.04f, r = 1f, g = 0.5f, b = 0.2f))
        simulation.shockwaves.add(ShockwaveRing(0f, 0f, -10f, 5f, duration = 0.04f, r = 1f, g = 0.5f, b = 0.2f))
        simulation.tracers.add(BeamTracer(0f, 1f, 0f, 0f, 1f, -10f, 1f, 1f, 1f, 0.2f, duration = 0.04f))
        simulation.reticles.add(TargetReticle(0f, 0f, -10f, duration = 0.04f))
        simulation.shieldRipples.add(ShieldRipple(0f, 1f, 0f, duration = 0.04f))

        val particle =
            DebrisParticle(
                x = 0f,
                y = 5f,
                z = -10f,
                vx = 2f,
                vy = 10f,
                vz = -4f,
                size = 0.2f,
                r = 1f,
                g = 0.5f,
                b = 0.1f,
                lifetime = 0.08f,
                affectedByGravity = true,
            )
        simulation.particles.add(particle)

        // Step 0.02f: all VFX advance but stay alive; particle integrates gravity
        simulation.step(0.02f)
        assertEquals(1, simulation.explosions.size)
        assertEquals(1, simulation.shockwaves.size)
        assertEquals(1, simulation.tracers.size)
        assertEquals(1, simulation.reticles.size)
        assertEquals(1, simulation.shieldRipples.size)
        assertEquals(1, simulation.particles.size)
        assertEquals(0.02f, simulation.explosions.first().elapsed, 0.0001f)
        assertEquals(10f - 22f * 0.02f, particle.vy, 0.001f)
        assertEquals(2f * 0.02f, particle.x, 0.001f)

        // Step another 0.03f: all 0.04f timed VFX expire, while 0.08f particle survives
        simulation.step(0.03f)
        assertTrue(simulation.explosions.isEmpty())
        assertTrue(simulation.shockwaves.isEmpty())
        assertTrue(simulation.tracers.isEmpty())
        assertTrue(simulation.reticles.isEmpty())
        assertTrue(simulation.shieldRipples.isEmpty())
        assertEquals(1, simulation.particles.size)

        // Step another 0.04f: particle expires
        simulation.step(0.04f)
        assertTrue(simulation.particles.isEmpty())

        // Verify shieldRipples still expire while PAUSED, whereas explosions freeze
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)

        simulation.explosions.add(ExplosionVfx(0f, 0f, -10f, 3f, duration = 0.04f, r = 1f, g = 0.5f, b = 0.2f))
        simulation.shieldRipples.add(ShieldRipple(0f, 1f, 0f, duration = 0.04f))
        simulation.step(0.05f)

        assertTrue("Shield ripples must expire during PAUSED", simulation.shieldRipples.isEmpty())
        assertEquals("Other VFX must remain frozen during PAUSED", 1, simulation.explosions.size)
        assertEquals(0f, simulation.explosions.first().elapsed, 0.0001f)
    }

    @Test
    fun autoTurretsStepBothLeftAndRightWithMatchingYawAndDamage() {
        startCleanRun()
        val target =
            EnemyUnit(
                id = 50,
                archetype = EnemyArchetype.IRONCLAD,
                x = 1.5f,
                y = TerrainHeightfield.getHeight(1.5f, 2f),
                z = 2f,
                hp = 500f,
                maxHp = 500f,
                stunTimer = 10f,
            )
        simulation.enemies.add(target)

        // Step 0.55s in 0.05s increments so both left (initial cd 0.25s) and right (initial cd 0.5s) fire
        repeat(12) { simulation.step(0.05f) }

        val expectedLeftYaw = atan2(target.x - (-3.1f), target.z - TerrainHeightfield.SILO_Z)
        val expectedRightYaw = atan2(target.x - 3.1f, target.z - TerrainHeightfield.SILO_Z)

        assertEquals(expectedLeftYaw, simulation.leftTurretYaw, 0.001f)
        assertEquals(expectedRightYaw, simulation.rightTurretYaw, 0.001f)
        assertTrue("Target should have taken turret damage", target.hp < 500f)
    }

    @Test
    fun missileSteppingHandlesTitleAttractMeteorInterceptAndClusterChildren() {
        // 1. TITLE attract mode: does not intercept meteors, spawns explosion + crater on arrival
        assertEquals(GamePhase.TITLE, simulation.phase)
        val ty = TerrainHeightfield.getHeight(0f, -10f)
        simulation.meteors.add(
            MeteorStrike(
                id = 1,
                targetX = 0f,
                targetY = ty,
                targetZ = -10f,
                startX = 0f,
                startY = ty + 10f,
                startZ = -10f,
                duration = 2f,
                x = 0f,
                y = ty + 5f,
                z = -10f,
            ),
        )
        simulation.missiles.add(
            MissileProjectile(
                id = 2,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = ty + 5f,
                startZ = -10f,
                targetX = 0f,
                targetY = ty,
                targetZ = -10f,
                apexHeight = 0f,
                duration = 0.04f,
                damage = 0f,
                blastRadius = 4.2f,
                elapsed = 0.03f,
            ),
        )
        simulation.step(0.02f)
        assertTrue("Title attract missile should complete and be removed", simulation.missiles.isEmpty())
        assertEquals("Title attract mode must not intercept meteors", 1, simulation.meteors.size)
        assertTrue("Title attract arrival should spawn explosion", simulation.explosions.isNotEmpty())
        assertTrue("Title attract arrival should add crater", simulation.craters.isNotEmpty())

        // 2. PLAYING mode: mid-air meteor interception removes both missile and meteor and awards score
        startCleanRun()
        simulation.enemies.add(
            EnemyUnit(id = 99, archetype = EnemyArchetype.COLOSSUS, x = 0f, y = 0f, z = -35f, hp = 5000f, maxHp = 5000f, stunTimer = 10f),
        )
        simulation.meteors.add(
            MeteorStrike(
                id = 3,
                targetX = 0f,
                targetY = ty,
                targetZ = -10f,
                startX = 0f,
                startY = 10f,
                startZ = -10f,
                duration = 10f,
                x = 0f,
                y = 10f,
                z = -10f,
            ),
        )
        simulation.missiles.add(
            MissileProjectile(
                id = 4,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 10f,
                startZ = -10f,
                targetX = 0f,
                targetY = 10f,
                targetZ = -20f,
                apexHeight = 0f,
                duration = 1.0f,
                damage = 50f,
                blastRadius = 4.6f,
            ),
        )
        simulation.step(0.02f)
        simulation.emitHudNow()
        assertTrue("Intercepted meteor should be removed", simulation.meteors.isEmpty())
        assertTrue("Intercepting missile should be removed", simulation.missiles.isEmpty())
        assertNotNull(latestHud.get())
        assertTrue("Meteor interception should award score", latestHud.get()!!.score > 0)

        // 3. PLAYING mode: arrival with CLUSTER_MUNITIONS appends cluster children
        startCleanRun()
        simulation.enemies.add(
            EnemyUnit(id = 100, archetype = EnemyArchetype.COLOSSUS, x = 0f, y = 0f, z = -35f, hp = 5000f, maxHp = 5000f, stunTimer = 10f),
        )
        simulation.setUpgradeStackForTest(UpgradeId.CLUSTER_MUNITIONS, 1)
        simulation.missiles.add(
            MissileProjectile(
                id = 5,
                kind = WarheadKind.STANDARD,
                startX = 0f,
                startY = 3.4f,
                startZ = TerrainHeightfield.SILO_Z,
                targetX = 0f,
                targetY = ty,
                targetZ = -12f,
                apexHeight = 10f,
                duration = 0.05f,
                damage = 46f,
                blastRadius = 4.6f,
                elapsed = 0.04f,
            ),
        )
        simulation.step(0.02f)
        assertEquals(3, simulation.missiles.size)
        assertTrue(simulation.missiles.all { it.kind == WarheadKind.CLUSTER_CHILD })
        assertFalse(simulation.explosions.isEmpty())
    }
}

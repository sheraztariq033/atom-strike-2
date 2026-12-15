package com.example

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.EnemyArchetype
import com.example.data.SuperweaponType
import com.example.game.EnemyUnit
import com.example.game.FuelDepot
import com.example.game.GameSimulation
import com.example.game.TerrainHeightfield
import com.example.render.AtomStrikeGlView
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationAssistiveTest {
    private lateinit var context: Context
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        simulation.startNewRun()
        simulation.drainPendingCommands()
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    @Test
    fun moveReticle_clampsWithinPlayableBounds() {
        simulation.moveReticle(-999f, -999f)
        simulation.drainPendingCommands()
        assertTrue(simulation.reticleActive)
        assertEquals(TerrainHeightfield.PLAYABLE_MIN_X, simulation.reticleX, 0.001f)
        assertEquals(TerrainHeightfield.PLAYABLE_MIN_Z, simulation.reticleZ, 0.001f)

        simulation.moveReticle(999f, 999f)
        simulation.drainPendingCommands()
        assertEquals(TerrainHeightfield.PLAYABLE_MAX_X, simulation.reticleX, 0.001f)
        assertEquals(TerrainHeightfield.PLAYABLE_MAX_Z, simulation.reticleZ, 0.001f)
    }

    @Test
    fun cycleReticleTarget_cyclesAcrossEnemiesAndDepots_andRespectsNonWrapBoundary() {
        simulation.enemies.clear()
        simulation.fuelDepots.clear()

        val enemyA =
            EnemyUnit(
                id = 101,
                archetype = EnemyArchetype.ARACHNID,
                x = -4f,
                y = TerrainHeightfield.getHeight(-4f, -10f),
                z = -10f,
                hp = 40f,
                maxHp = 40f,
            )
        val depot =
            FuelDepot(
                id = 202,
                x = 6f,
                y = TerrainHeightfield.getHeight(6f, -20f),
                z = -20f,
            )
        simulation.enemies.add(enemyA)
        simulation.fuelDepots.add(depot)
        simulation.setReticleFocusActive(true)
        simulation.drainPendingCommands()

        // Non-wrapping forward cycle (Tab behavior) visits enemy, then depot, then releases focus
        assertTrue(simulation.cycleReticleTarget(direction = 1, wrap = false))
        simulation.drainPendingCommands()
        assertEquals(101, simulation.lockedTargetId)
        assertEquals(EnemyArchetype.ARACHNID.label, simulation.lockedTargetLabel)

        assertTrue(simulation.cycleReticleTarget(direction = 1, wrap = false))
        simulation.drainPendingCommands()
        assertEquals(202, simulation.lockedTargetId)
        assertEquals("Volatile Fuel Depot", simulation.lockedTargetLabel)

        assertFalse(simulation.cycleReticleTarget(direction = 1, wrap = false))
        simulation.drainPendingCommands()

        // Wrapping cycle (N/P & TalkBack custom actions) wraps around cleanly
        assertTrue(simulation.cycleReticleTarget(direction = 1, wrap = true))
        simulation.drainPendingCommands()
        assertEquals(101, simulation.lockedTargetId)
        assertTrue(simulation.cycleReticleTarget(direction = -1, wrap = true))
        simulation.drainPendingCommands()
        assertEquals(202, simulation.lockedTargetId)
    }

    @Test
    fun fireAtReticle_launchesMissileTowardReticlePosition() {
        simulation.moveReticle(4.5f, -6.0f)
        simulation.drainPendingCommands()
        val expectedX = simulation.reticleX
        val expectedZ = simulation.reticleZ

        simulation.fireAtReticle()
        simulation.drainPendingCommands()

        assertTrue("Expected missile to be launched", simulation.missiles.isNotEmpty())
        val missile = simulation.missiles.last()
        assertEquals(expectedX, missile.targetX, 0.01f)
        assertEquals(expectedZ, missile.targetZ, 0.01f)
    }

    @Test
    fun singleTapOrbitalBeam_smoothlyInterpolatesToWaypointWithoutDragging() {
        engageOrbitalLaser()
        val startX = simulation.orbitalLaserX
        val startZ = simulation.orbitalLaserZ

        // Single tap far from current beam position (no ACTION_MOVE drag)
        val tapX = 12f
        val tapZ = -28f
        simulation.onBattlefieldTouchDown(tapX, TerrainHeightfield.getHeight(tapX, tapZ), tapZ)
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()

        // Should NOT teleport instantaneously on tap down
        assertEquals(startX, simulation.orbitalLaserX, 0.001f)
        assertEquals(startZ, simulation.orbitalLaserZ, 0.001f)
        assertEquals(tapX, simulation.orbitalLaserTargetX, 0.001f)
        assertEquals(tapZ, simulation.orbitalLaserTargetZ, 0.001f)

        // Stepping simulation glides the beam monotonically toward waypoint
        simulation.step(0.05f)
        assertTrue("Beam should move toward tapX", simulation.orbitalLaserX > startX)
        assertTrue("Beam should move toward tapZ", simulation.orbitalLaserZ < startZ)

        repeat(40) { simulation.step(0.05f) }
        assertEquals(tapX, simulation.orbitalLaserX, 0.05f)
        assertEquals(tapZ, simulation.orbitalLaserZ, 0.05f)
    }

    @Test
    fun orbitalBeamAutoSweep_tracksActiveThreatsWithoutDragging() {
        simulation.enemies.clear()
        simulation.fuelDepots.clear()
        val threat =
            EnemyUnit(
                id = 303,
                archetype = EnemyArchetype.IRONCLAD,
                x = -12f,
                y = TerrainHeightfield.getHeight(-12f, -24f),
                z = -24f,
                hp = 500f,
                maxHp = 500f,
            )
        simulation.enemies.add(threat)

        engageOrbitalLaser()
        assertFalse(simulation.orbitalLaserAutoSweep)

        simulation.toggleOrbitalLaserAutoSweep()
        simulation.drainPendingCommands()
        assertTrue(simulation.orbitalLaserAutoSweep)

        val initialDist =
            kotlin.math.hypot(
                (threat.x - simulation.orbitalLaserX).toDouble(),
                (threat.z - simulation.orbitalLaserZ).toDouble(),
            )

        repeat(10) { simulation.step(0.05f) }

        val newDist =
            kotlin.math.hypot(
                (threat.x - simulation.orbitalLaserX).toDouble(),
                (threat.z - simulation.orbitalLaserZ).toDouble(),
            )
        assertTrue("Auto-sweep beam should converge toward active threat", newDist < initialDist)
    }

    @Test
    fun redirectOrbitalBeamToReticle_returnsTrueWhenActiveAndSetsWaypoint() {
        assertFalse(simulation.redirectOrbitalBeamToReticle())

        engageOrbitalLaser()
        simulation.moveReticle(8f, -10f)
        simulation.drainPendingCommands()
        val targetX = simulation.reticleX
        val targetZ = simulation.reticleZ

        assertTrue(simulation.redirectOrbitalBeamToReticle())
        simulation.drainPendingCommands()
        assertEquals(targetX, simulation.orbitalLaserTargetX, 0.001f)
        assertEquals(targetZ, simulation.orbitalLaserTargetZ, 0.001f)
    }

    @Test
    fun atomStrikeGlView_hasAccessibilityMetadataAndPerformClick() {
        val glView = AtomStrikeGlView(context, simulation)
        assertNotNull(glView.contentDescription)
        assertEquals(
            context.getString(R.string.battlefield_content_description),
            glView.contentDescription.toString(),
        )
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, glView.importantForAccessibility)
        assertTrue(glView.performClick())
    }

    private fun engageOrbitalLaser() {
        val field = GameSimulation::class.java.getDeclaredField("laserCharge")
        field.isAccessible = true
        field.setFloat(simulation, SuperweaponType.ORBITAL_LASER.chargeRequired)
        simulation.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
        simulation.drainPendingCommands()
        assertTrue(simulation.orbitalLaserActive)
    }
}

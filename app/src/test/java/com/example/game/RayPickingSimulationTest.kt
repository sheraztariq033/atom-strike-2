package com.example.game

import android.content.Context
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.EnemyArchetype
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import com.example.render.AtomStrikeGlView
import com.example.render.AtomStrikeRenderer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RayPickingSimulationTest {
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
        simulation.enemies.clear()
        simulation.fuelDepots.clear()
        simulation.supplyPods.clear()
        simulation.meteors.clear()
        simulation.missiles.clear()
        simulation.reticles.clear()
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    private fun rayFromCameraTo(
        tx: Float,
        ty: Float,
        tz: Float,
    ): FloatArray {
        val ox = 0f
        val oy = 16.0f
        val oz = 26.6f
        val dx = tx - ox
        val dy = ty - oy
        val dz = tz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        return floatArrayOf(ox, oy, oz, dx / len, dy / len, dz / len)
    }

    @Test
    fun `ray picking selects candidate with smallest angular distance over earlier list match`() {
        // Earlier in list: meteor offset 1.4 units from the ray
        val met =
            MeteorStrike(
                id = 101,
                targetX = 1.4f,
                targetY = 0f,
                targetZ = -10f,
                startX = 1.4f,
                startY = 12f,
                startZ = -10f,
                duration = 2.35f,
                elapsed = 0f,
                x = 1.4f,
                y = 12f,
                z = -10f,
            )
        simulation.meteors.add(met)

        // Later in candidate evaluation: aerial Viper directly on the ray (0 angular error)
        val viper =
            EnemyUnit(
                id = 102,
                archetype = EnemyArchetype.VIPER,
                x = 0f,
                y = 10f,
                z = -20f,
                hp = 52f,
                maxHp = 52f,
                stunTimer = 5f,
            )
        simulation.enemies.add(viper)

        val ray = rayFromCameraTo(0f, 10f, -20f)
        val outPos = FloatArray(3)
        val isAerial =
            simulation.resolveRayTarget(
                ray[0],
                ray[1],
                ray[2],
                ray[3],
                ray[4],
                ray[5],
                WarheadKind.RAIL,
                outPos,
            )

        assertTrue(isAerial)
        assertEquals(0f, outPos[0], 0.05f)
        assertEquals(10f, outPos[1], 0.05f)
        assertEquals(-20f, outPos[2], 0.05f)
    }

    @Test
    fun `tapping aerial Viper at spawn fires directly at Viper without clamping to PLAYABLE_MIN_Z and places aerial reticle`() {
        val spawnZ = -44f
        val groundY = TerrainHeightfield.getHeight(2f, spawnZ)
        val spawnY = groundY + 7.8f

        simulation.enemies.add(
            EnemyUnit(
                id = 201,
                archetype = EnemyArchetype.VIPER,
                x = 2f,
                y = spawnY,
                z = spawnZ,
                hp = 52f,
                maxHp = 52f,
                stunTimer = 3f,
            ),
        )

        val ray = rayFromCameraTo(2f, spawnY, spawnZ)
        simulation.onBattlefieldRayDown(ray[0], ray[1], ray[2], ray[3], ray[4], ray[5])
        simulation.drainPendingCommands()

        assertEquals("Expected 1 missile launched", 1, simulation.missiles.size)
        val missile = simulation.missiles.first()
        assertEquals(spawnZ, missile.targetZ, 0.05f)
        assertTrue("Missile must not clamp to PLAYABLE_MIN_Z (-42f)", missile.targetZ < TerrainHeightfield.PLAYABLE_MIN_Z)
        assertEquals(spawnY, missile.targetY, 0.05f)

        assertEquals("Expected 1 target reticle", 1, simulation.reticles.size)
        val reticle = simulation.reticles.first()
        assertEquals("TargetReticle must render at aerial intercept altitude", spawnY, reticle.y, 0.05f)
    }

    @Test
    fun `tapping falling meteor launches lead-intercept missile that intercepts within proximity radius`() {
        val met =
            MeteorStrike(
                id = 301,
                targetX = 0f,
                targetY = TerrainHeightfield.getHeight(0f, -14f),
                targetZ = -14f,
                startX = -14f,
                startY = 34f,
                startZ = -30f,
                duration = 2.35f,
                elapsed = 0.25f,
            )
        val t0 = met.elapsed / met.duration
        val e0 = t0 * t0
        met.x = met.startX + (met.targetX - met.startX) * e0
        met.y = met.startY + (met.targetY - met.startY) * e0
        met.z = met.startZ + (met.targetZ - met.startZ) * e0

        // Keep a dummy ground enemy alive so wave doesn't end during stepping
        simulation.enemies.add(
            EnemyUnit(
                id = 302,
                archetype = EnemyArchetype.IRONCLAD,
                x = 12f,
                y = 0f,
                z = -30f,
                hp = 500f,
                maxHp = 500f,
                stunTimer = 10f,
            ),
        )
        simulation.meteors.add(met)

        val ray = rayFromCameraTo(met.x, met.y, met.z)
        simulation.onBattlefieldRayDown(ray[0], ray[1], ray[2], ray[3], ray[4], ray[5])
        simulation.onBattlefieldTouchUp()
        simulation.drainPendingCommands()

        assertEquals(1, simulation.missiles.size)
        assertEquals(1, simulation.reticles.size)
        assertTrue(
            "Aerial meteor lock reticle must be elevated above terrain",
            simulation.reticles.first().y > TerrainHeightfield.getHeight(
                simulation.reticles.first().x,
                simulation.reticles.first().z,
            ) + 2f,
        )

        // Step simulation frames until missile intercepts the meteor
        var intercepted = false
        for (frame in 0 until 90) {
            simulation.step(0.016f)
            if (simulation.meteors.isEmpty()) {
                intercepted = true
            }
            if (intercepted) break
        }

        assertTrue("Expected missile to intercept falling meteor mid-air", intercepted)
    }

    @Test
    fun `tapping above horizon with no aerial targets fires at clamped far boundary instead of dropping`() {
        val len = sqrt(0.1f * 0.1f + 0.3f * 0.3f + (-0.95f) * (-0.95f))
        simulation.onBattlefieldRayDown(
            0f,
            16f,
            26.6f,
            0.1f / len,
            0.3f / len,
            -0.95f / len,
        )
        simulation.drainPendingCommands()

        assertEquals("Above-horizon tap must still launch a missile", 1, simulation.missiles.size)
        val m = simulation.missiles.first()
        assertEquals(TerrainHeightfield.PLAYABLE_MIN_Z, m.targetZ, 0.01f)
        assertTrue(m.targetX in TerrainHeightfield.PLAYABLE_MIN_X..TerrainHeightfield.PLAYABLE_MAX_X)
    }

    @Test
    fun `maximum cameraShake does not shift unprojected ray from AtomStrikeRenderer`() {
        val renderer = AtomStrikeRenderer(context, simulation)
        renderer.onSurfaceChanged(null, 1080, 1920)

        simulation.cameraShake = 0f
        renderer.updateCamera(0.016f)
        val rayNoShake = FloatArray(6)
        assertTrue(renderer.screenToRay(540f, 640f, rayNoShake))

        // Trigger maximum camera shake without moving camera target/eye
        simulation.cameraShake = 1.9f
        renderer.updateCamera(0f)
        val rayMaxShake = FloatArray(6)
        assertTrue(renderer.screenToRay(540f, 640f, rayMaxShake))

        for (i in 0 until 6) {
            assertEquals(
                "Ray component $i shifted under cameraShake",
                rayNoShake[i],
                rayMaxShake[i],
                0.0001f,
            )
        }
    }

    @Test
    fun `orbital laser drag targeting remains grounded on terrain even when ray passes through aerial Viper`() {
        simulation.enemies.add(
            EnemyUnit(
                id = 401,
                archetype = EnemyArchetype.VIPER,
                x = 0f,
                y = 10f,
                z = -15f,
                hp = 52f,
                maxHp = 52f,
                stunTimer = 5f,
            ),
        )
        // Charge and activate orbital laser
        val chargeField = GameSimulation::class.java.getDeclaredField("laserCharge")
        chargeField.isAccessible = true
        chargeField.setFloat(simulation, 200f)
        simulation.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
        simulation.drainPendingCommands()
        assertTrue(simulation.orbitalLaserActive)

        val ray = rayFromCameraTo(0f, 10f, -15f)
        simulation.onBattlefieldRayMove(ray[0], ray[1], ray[2], ray[3], ray[4], ray[5])
        simulation.drainPendingCommands()

        val groundY = TerrainHeightfield.getHeight(simulation.orbitalLaserX, simulation.orbitalLaserZ)
        assertEquals(groundY, simulation.pointerTargetY, 0.01f)
    }

    @Test
    fun `AtomStrikeGlView tracks active pointer across multi-touch secondary tap and primary handoff`() {
        val glView = AtomStrikeGlView(context, simulation)
        glView.renderer.onSurfaceChanged(null, 1080, 1920)
        glView.renderer.updateCamera(1f)

        // Finger 0 DOWN at center-left
        val down0 = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 360f, 960f, 0)
        assertTrue(glView.onTouchEvent(down0))
        down0.recycle()
        simulation.drainPendingCommands()

        assertTrue(simulation.pointerActive)
        val primaryX = simulation.pointerTargetX
        val primaryZ = simulation.pointerTargetZ

        // Allow cooldown to elapse so secondary tap can fire
        val cdField = GameSimulation::class.java.getDeclaredField("fireCooldown")
        cdField.isAccessible = true
        cdField.setFloat(simulation, 0f)

        // Finger 1 POINTER_DOWN at right side while Finger 0 stays down
        val props2 =
            arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                },
                MotionEvent.PointerProperties().apply {
                    id = 1
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                },
            )
        val coords2 =
            arrayOf(
                MotionEvent.PointerCoords().apply {
                    x = 360f
                    y = 960f
                },
                MotionEvent.PointerCoords().apply {
                    x = 820f
                    y = 700f
                },
            )
        val pointerDown1 =
            MotionEvent.obtain(
                0L,
                20L,
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2,
                props2,
                coords2,
                0,
                0,
                1f,
                1f,
                0,
                0,
                0,
                0,
            )
        assertTrue(glView.onTouchEvent(pointerDown1))
        pointerDown1.recycle()
        simulation.drainPendingCommands()

        // Primary drag aim must NOT have jumped to finger 1, and secondary tap must have fired a 2nd missile
        assertTrue(simulation.pointerActive)
        assertEquals(primaryX, simulation.pointerTargetX, 0.01f)
        assertEquals(primaryZ, simulation.pointerTargetZ, 0.01f)
        assertEquals(2, simulation.missiles.size)

        // Lift Finger 0 (ACTION_POINTER_UP index 0): aim hands off cleanly to Finger 1 without cancelling drag
        val pointerUp0 =
            MotionEvent.obtain(
                0L,
                30L,
                MotionEvent.ACTION_POINTER_UP or (0 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2,
                props2,
                coords2,
                0,
                0,
                1f,
                1f,
                0,
                0,
                0,
                0,
            )
        assertTrue(glView.onTouchEvent(pointerUp0))
        pointerUp0.recycle()
        simulation.drainPendingCommands()

        assertTrue("Pointer must remain active after handoff to finger 1", simulation.pointerActive)
        assertTrue(
            "Aim should hand off to finger 1 on the right side",
            simulation.pointerTargetX > primaryX,
        )

        // Lift Finger 1 (ACTION_UP): ends drag cleanly
        val up1 = MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_UP, 820f, 700f, 0)
        assertTrue(glView.onTouchEvent(up1))
        up1.recycle()
        simulation.drainPendingCommands()

        assertFalse(simulation.pointerActive)
    }
}

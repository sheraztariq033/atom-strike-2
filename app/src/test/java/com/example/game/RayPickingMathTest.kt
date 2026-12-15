package com.example.game

import com.example.data.EnemyArchetype
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class RayPickingMathTest {
    @Test
    fun `rayPointMetrics computes exact along-ray and perpendicular distances`() {
        val metrics = FloatArray(3)
        // Ray from (0, 0, 0) along -Z
        val hit =
            RayPickingMath.rayPointMetrics(
                ox = 0f,
                oy = 0f,
                oz = 0f,
                dx = 0f,
                dy = 0f,
                dz = -1f,
                px = 3f,
                py = 4f,
                pz = -10f,
                outMetrics = metrics,
            )
        assertTrue(hit)
        assertEquals(10f, metrics[0], 0.001f)
        assertEquals(5f, metrics[1], 0.001f)
        val expectedDist = sqrt(3f * 3f + 4f * 4f + 10f * 10f)
        assertEquals(5f / expectedDist, metrics[2], 0.0001f)
    }

    @Test
    fun `rayPointMetrics rejects points behind ray origin`() {
        val metrics = FloatArray(3)
        val hit =
            RayPickingMath.rayPointMetrics(
                ox = 0f,
                oy = 0f,
                oz = 0f,
                dx = 0f,
                dy = 0f,
                dz = -1f,
                px = 0f,
                py = 0f,
                pz = 5f,
                outMetrics = metrics,
            )
        assertFalse(hit)
    }

    @Test
    fun `predictMeteorIntercept matches meteor position at missile arrival time`() {
        val launchX = TerrainHeightfield.SILO_X
        val launchZ = TerrainHeightfield.SILO_Z - 0.4f
        val met =
            MeteorStrike(
                id = 1,
                targetX = 2f,
                targetY = 0f,
                targetZ = -18f,
                startX = -12f,
                startY = 34f,
                startZ = -34f,
                duration = 2.35f,
                elapsed = 0.4f,
            )
        // Initialize current meteor position for elapsed = 0.4f
        val t0 = met.elapsed / met.duration
        val e0 = t0 * t0
        met.x = met.startX + (met.targetX - met.startX) * e0
        met.y = met.startY + (met.targetY - met.startY) * e0
        met.z = met.startZ + (met.targetZ - met.startZ) * e0

        val outPos = FloatArray(3)
        for (kind in listOf(WarheadKind.STANDARD, WarheadKind.RAIL)) {
            RayPickingMath.predictMeteorIntercept(met, launchX, launchZ, kind, outPos)
            val flightDuration =
                RayPickingMath.computeMissileDuration(
                    launchX,
                    launchZ,
                    outPos[0],
                    outPos[2],
                    kind,
                )
            val arrivalT = ((met.elapsed + flightDuration) / met.duration).coerceIn(0f, 1f)
            val arrivalEased = arrivalT * arrivalT
            val actualX = met.startX + (met.targetX - met.startX) * arrivalEased
            val actualY = met.startY + (met.targetY - met.startY) * arrivalEased
            val actualZ = met.startZ + (met.targetZ - met.startZ) * arrivalEased

            val dx = outPos[0] - actualX
            val dy = outPos[1] - actualY
            val dz = outPos[2] - actualZ
            val err = sqrt(dx * dx + dy * dy + dz * dz)
            assertTrue("Expected lead-intercept error < 0.2f for $kind, got $err", err < 0.2f)
        }
    }

    @Test
    fun `predictAerialEnemyIntercept preserves z beyond PLAYABLE_MIN_Z for stunned Viper at spawn`() {
        val spawnZ = -44f
        val groundY = TerrainHeightfield.getHeight(0f, spawnZ)
        val viper =
            EnemyUnit(
                id = 7,
                archetype = EnemyArchetype.VIPER,
                x = 0f,
                y = groundY + 7.5f,
                z = spawnZ,
                hp = 52f,
                maxHp = 52f,
                stunTimer = 2.0f,
            )

        val outPos = FloatArray(3)
        RayPickingMath.predictAerialEnemyIntercept(
            enemy = viper,
            worldTime = 1.0f,
            difficultySpeedMultiplier = 1.0f,
            siloX = TerrainHeightfield.SILO_X,
            siloZ = TerrainHeightfield.SILO_Z - 0.4f,
            kind = WarheadKind.RAIL,
            outPos = outPos,
        )

        assertEquals(0f, outPos[0], 0.01f)
        assertEquals(groundY + 7.5f, outPos[1], 0.01f)
        assertEquals(spawnZ, outPos[2], 0.01f)
    }

    @Test
    fun `terrain raycast clamps horizon and above-horizon rays to far playable boundary`() {
        val outHit = FloatArray(3)

        // Ray pointing slightly above the horizon from camera position (0, 16, 26.6)
        val len = sqrt(0.15f * 0.15f + 0.22f * 0.22f + (-0.96f) * (-0.96f))
        val hit =
            TerrainHeightfield.raycast(
                ox = 0f,
                oy = 16f,
                oz = 26.6f,
                dx = 0.15f / len,
                dy = 0.22f / len,
                dz = -0.96f / len,
                outHit = outHit,
            )

        assertTrue("Horizon raycast must never drop a shot", hit)
        assertEquals(TerrainHeightfield.PLAYABLE_MIN_Z, outHit[2], 0.001f)
        assertTrue(outHit[0] in TerrainHeightfield.PLAYABLE_MIN_X..TerrainHeightfield.PLAYABLE_MAX_X)
        assertEquals(TerrainHeightfield.getHeight(outHit[0], outHit[2]), outHit[1], 0.001f)
    }

    @Test
    fun `terrain raycast clamps purely horizontal rays without returning false`() {
        val outHit = FloatArray(3)
        val hit =
            TerrainHeightfield.raycast(
                ox = 0f,
                oy = 16f,
                oz = 26.6f,
                dx = 0f,
                dy = 0f,
                dz = -1f,
                outHit = outHit,
            )
        assertTrue(hit)
        assertEquals(TerrainHeightfield.PLAYABLE_MIN_Z, outHit[2], 0.001f)
        assertEquals(0f, outHit[0], 0.001f)
    }

    @Test
    fun `unprojectScreenToRay produces normalized forward ray from identity inverse matrix`() {
        val identity =
            floatArrayOf(
                1f,
                0f,
                0f,
                0f,
                0f,
                1f,
                0f,
                0f,
                0f,
                0f,
                1f,
                0f,
                0f,
                0f,
                0f,
                1f,
            )
        val near = FloatArray(4)
        val far = FloatArray(4)
        val ray = FloatArray(6)

        val ok =
            RayPickingMath.unprojectScreenToRay(
                screenX = 500f,
                screenY = 500f,
                viewportW = 1000,
                viewportH = 1000,
                invViewProj = identity,
                scratchNear = near,
                scratchFar = far,
                outRay = ray,
            )

        assertTrue(ok)
        assertEquals(0f, ray[0], 0.001f)
        assertEquals(0f, ray[1], 0.001f)
        assertEquals(-1f, ray[2], 0.001f)
        assertEquals(0f, ray[3], 0.001f)
        assertEquals(0f, ray[4], 0.001f)
        assertEquals(1f, ray[5], 0.001f)
    }
}

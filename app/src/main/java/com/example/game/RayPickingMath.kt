package com.example.game

import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin, zero-allocation 3D ray unprojection, ray-to-point distance metrics,
 * and deterministic lead-intercept math for aerial and meteor targets.
 */
object RayPickingMath {
    /**
     * Multiplies a 4x4 column-major matrix [m] by a 4-element vector (x, y, z, w)
     * and writes the resulting 4-element vector into [out4].
     */
    fun multiplyMat4Vec4(
        m: FloatArray,
        x: Float,
        y: Float,
        z: Float,
        w: Float,
        out4: FloatArray,
    ) {
        out4[0] = m[0] * x + m[4] * y + m[8] * z + m[12] * w
        out4[1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w
        out4[2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w
        out4[3] = m[3] * x + m[7] * y + m[11] * z + m[15] * w
    }

    /**
     * Unprojects screen pixel coordinates into a normalized world-space 3D ray using a
     * column-major inverse view-projection matrix [invViewProj].
     *
     * Writes `[ox, oy, oz, dx, dy, dz]` into [outRay] (length >= 6) using caller-provided
     * 4-element scratch buffers [scratchNear] and [scratchFar] to avoid heap allocations.
     */
    fun unprojectScreenToRay(
        screenX: Float,
        screenY: Float,
        viewportW: Int,
        viewportH: Int,
        invViewProj: FloatArray,
        scratchNear: FloatArray,
        scratchFar: FloatArray,
        outRay: FloatArray,
    ): Boolean {
        if (viewportW <= 1 || viewportH <= 1) return false

        val ndcX = (2f * screenX / viewportW) - 1f
        val ndcY = 1f - (2f * screenY / viewportH)

        multiplyMat4Vec4(invViewProj, ndcX, ndcY, -1f, 1f, scratchNear)
        multiplyMat4Vec4(invViewProj, ndcX, ndcY, 1f, 1f, scratchFar)

        val nw = scratchNear[3]
        val fw = scratchFar[3]
        if (abs(nw) < 0.0001f || abs(fw) < 0.0001f) return false

        val ox = scratchNear[0] / nw
        val oy = scratchNear[1] / nw
        val oz = scratchNear[2] / nw

        val fx = scratchFar[0] / fw
        val fy = scratchFar[1] / fw
        val fz = scratchFar[2] / fw

        val dx = fx - ox
        val dy = fy - oy
        val dz = fz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.0001f) return false

        val invLen = 1f / len
        outRay[0] = ox
        outRay[1] = oy
        outRay[2] = oz
        outRay[3] = dx * invLen
        outRay[4] = dy * invLen
        outRay[5] = dz * invLen
        return true
    }

    /**
     * Computes ray-to-point proximity metrics for a normalized ray (origin + dir * t) and a
     * world-space point (px, py, pz).
     *
     * Returns false if the point lies behind the ray origin (t <= 0.5f).
     * Otherwise writes:
     * - [outMetrics][0] = along-ray projection distance `t`
     * - [outMetrics][1] = perpendicular distance from ray to point
     * - [outMetrics][2] = angular distance `sin(angle) = perpDist / distToOrigin`
     */
    fun rayPointMetrics(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        px: Float,
        py: Float,
        pz: Float,
        outMetrics: FloatArray,
    ): Boolean {
        val vx = px - ox
        val vy = py - oy
        val vz = pz - oz
        val t = vx * dx + vy * dy + vz * dz
        if (t <= 0.5f) return false

        val distSq = vx * vx + vy * vy + vz * vz
        val perpSq = (distSq - t * t).coerceAtLeast(0f)
        val perpDist = sqrt(perpSq)
        val distToOrigin = sqrt(distSq).coerceAtLeast(0.0001f)

        outMetrics[0] = t
        outMetrics[1] = perpDist
        outMetrics[2] = perpDist / distToOrigin
        return true
    }

    /**
     * Shared missile flight duration formula matching [GameSimulation.launchSingleMissile].
     */
    fun computeMissileDuration(
        sx: Float,
        sz: Float,
        tx: Float,
        tz: Float,
        kind: WarheadKind,
    ): Float {
        val dx = tx - sx
        val dz = tz - sz
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(4f)
        val speedFactor = if (kind == WarheadKind.RAIL) 2.35f else 1.0f
        return ((0.40f + dist * 0.016f) / speedFactor).coerceIn(0.18f, 1.05f)
    }

    /**
     * Shared missile parabolic apex formula matching [GameSimulation.launchSingleMissile].
     */
    fun computeMissileApex(
        sx: Float,
        sz: Float,
        tx: Float,
        tz: Float,
        kind: WarheadKind,
    ): Float {
        val dx = tx - sx
        val dz = tz - sz
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(4f)
        return if (kind == WarheadKind.RAIL) {
            3.2f + dist * 0.08f
        } else {
            (7.8f + dist * 0.25f).coerceIn(9f, 21f)
        }
    }

    /**
     * Evaluates a point along the ballistic parabola at normalized parameter [t] in `[0, 1]`
     * and writes `[x, y, z]` into [outPos] (length >= 3) without heap allocation.
     */
    fun sampleParabolaPoint(
        sx: Float,
        sy: Float,
        sz: Float,
        tx: Float,
        ty: Float,
        tz: Float,
        apexHeight: Float,
        t: Float,
        outPos: FloatArray,
    ) {
        outPos[0] = sx + (tx - sx) * t
        outPos[1] = sy + (ty - sy) * t + 4f * apexHeight * t * (1f - t)
        outPos[2] = sz + (tz - sz) * t
    }

    /**
     * Predicts the 3D lead-intercept point for a falling [MeteorStrike] using its quadratic
     * ease-in fall trajectory (`eased = (elapsed / duration)^2`) and the missile flight duration.
     *
     * Writes `[px, py, pz]` into [outPos] (length >= 3).
     */
    fun predictMeteorIntercept(
        met: MeteorStrike,
        siloX: Float,
        siloZ: Float,
        kind: WarheadKind,
        outPos: FloatArray,
    ) {
        var px = met.x
        var py = met.y
        var pz = met.z
        val dur = met.duration.coerceAtLeast(0.01f)

        // Fixed-point iteration converges the coupled flight duration and meteor position.
        repeat(3) {
            val flightDuration = computeMissileDuration(siloX, siloZ, px, pz, kind)
            val futureElapsed = (met.elapsed + flightDuration).coerceIn(0f, dur * 0.985f)
            val u = (futureElapsed / dur).coerceIn(0f, 1f)
            val eased = u * u
            px = met.startX + (met.targetX - met.startX) * eased
            py = met.startY + (met.targetY - met.startY) * eased
            pz = met.startZ + (met.targetZ - met.startZ) * eased
        }

        outPos[0] = px
        outPos[1] = py
        outPos[2] = pz
    }

    /**
     * Predicts the 3D lead-intercept point for an aerial [EnemyUnit] (e.g. Viper) using its
     * deterministic approach, lateral strafe, freeze/stun timers, and hover altitude.
     * Does NOT clamp `z` to `PLAYABLE_MIN_Z` so aerial units at spawn (`z = -44f`) are
     * targeted accurately.
     *
     * Writes `[px, py, pz]` into [outPos] (length >= 3).
     */
    fun predictAerialEnemyIntercept(
        enemy: EnemyUnit,
        worldTime: Float,
        difficultySpeedMultiplier: Float,
        siloX: Float,
        siloZ: Float,
        kind: WarheadKind,
        outPos: FloatArray,
    ) {
        var targetX = enemy.x
        var targetY = enemy.y
        var targetZ = enemy.z

        // 2 outer passes to converge flight duration with predicted target displacement
        repeat(2) {
            val flightDuration = computeMissileDuration(siloX, siloZ, targetX, targetZ, kind)
            var simX = enemy.x
            var simY = enemy.y
            var simZ = enemy.z
            var simTime = worldTime
            var stunRem = enemy.stunTimer
            var freezeRem = enemy.freezeTimer

            val steps = 4
            val stepDt = flightDuration / steps
            var moved = false

            for (s in 0 until steps) {
                simTime += stepDt
                if (freezeRem > 0f) {
                    freezeRem = (freezeRem - stepDt).coerceAtLeast(0f)
                }
                if (stunRem > 0f) {
                    stunRem -= stepDt
                    continue
                }
                moved = true
                val slowMult = if (freezeRem > 0f) 0.35f else 1.0f
                val dx = TerrainHeightfield.SILO_X - simX
                val dz = TerrainHeightfield.SILO_Z - simZ
                val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
                val speed = enemy.archetype.speed * difficultySpeedMultiplier * slowMult
                val strafe = sin(simTime * 1.8f + enemy.id) * 4.5f * enemy.strafeSign
                val dirX = dx / dist
                val dirZ = dz / dist
                val moveZ = if (dist > enemy.archetype.attackRange) speed else 0.8f

                simX =
                    (simX + (dirX * moveZ + strafe * 0.4f) * stepDt)
                        .coerceIn(TerrainHeightfield.PLAYABLE_MIN_X, TerrainHeightfield.PLAYABLE_MAX_X)
                simZ += dirZ * moveZ * stepDt
                val gY = TerrainHeightfield.getHeight(simX, simZ)
                simY = gY + 5.8f + sin(simTime * 3.1f + enemy.id) * 0.8f
            }

            targetX = simX
            targetY = if (moved) simY else enemy.y
            targetZ = simZ
        }

        outPos[0] = targetX
        outPos[1] = targetY
        outPos[2] = targetZ
    }
}

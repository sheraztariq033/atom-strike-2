package com.example.render

import com.example.game.TerrainHeightfield
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure math utilities for the single-cascade orthographic directional shadow map.
 * Fits the orthographic frustum tightly around [TerrainHeightfield] playable bounds
 * (plus margin for flanking skyscrapers and bridges) with zero heap allocations.
 */
object ShadowMapMath {
    const val SHADOW_MAP_SIZE = 1024

    // Playable bounds expanded slightly so flanking skyscrapers, bridges, and silo cast clean shadows
    private const val BOUNDS_MIN_X = TerrainHeightfield.PLAYABLE_MIN_X - 8f
    private const val BOUNDS_MAX_X = TerrainHeightfield.PLAYABLE_MAX_X + 8f
    private const val BOUNDS_MIN_Y = -2f
    private const val BOUNDS_MAX_Y = 26f
    private const val BOUNDS_MIN_Z = TerrainHeightfield.PLAYABLE_MIN_Z - 8f
    private const val BOUNDS_MAX_Z = TerrainHeightfield.PLAYABLE_MAX_Z + 6f

    private const val CENTER_X = (BOUNDS_MIN_X + BOUNDS_MAX_X) * 0.5f
    private const val CENTER_Y = 4f
    private const val CENTER_Z = (BOUNDS_MIN_Z + BOUNDS_MAX_Z) * 0.5f
    private const val LIGHT_DISTANCE = 65f

    /**
     * Computes a column-major 4x4 light view-projection matrix into [outLightViewProj].
     *
     * @param sunDirX Direction toward the sun (world space)
     * @param sunDirY Direction toward the sun (world space)
     * @param sunDirZ Direction toward the sun (world space)
     * @param scratchView 16-float scratch buffer for the light view matrix
     * @param scratchProj 16-float scratch buffer for the orthographic projection matrix
     * @param outLightViewProj 16-float output buffer for `proj * view`
     */
    fun computeLightViewProj(
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        scratchView: FloatArray,
        scratchProj: FloatArray,
        outLightViewProj: FloatArray,
    ) {
        val len = sqrt(sunDirX * sunDirX + sunDirY * sunDirY + sunDirZ * sunDirZ)
        val dx: Float
        val dy: Float
        val dz: Float
        if (len < 0.0001f) {
            dx = 0.42f
            dy = 0.76f
            dz = 0.49f
        } else {
            dx = sunDirX / len
            // Clamp elevation slightly above horizon so shadow frustum stays well-conditioned
            val clampedY = sunDirY / len
            if (clampedY < 0.18f) {
                val hLen = sqrt(dx * dx + (sunDirZ / len) * (sunDirZ / len)).coerceAtLeast(0.0001f)
                val horizScale = sqrt(1f - 0.18f * 0.18f) / hLen
                dy = 0.18f
                dz = (sunDirZ / len) * horizScale
            } else {
                dy = clampedY
                dz = sunDirZ / len
            }
        }
        val normLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        val lx = dx / normLen
        val ly = dy / normLen
        val lz = dz / normLen

        val eyeX = CENTER_X + lx * LIGHT_DISTANCE
        val eyeY = CENTER_Y + ly * LIGHT_DISTANCE
        val eyeZ = CENTER_Z + lz * LIGHT_DISTANCE

        val upX = 0f
        val upY = if (abs(ly) > 0.97f) 0f else 1f
        val upZ = if (abs(ly) > 0.97f) 1f else 0f

        setLookAt(scratchView, eyeX, eyeY, eyeZ, CENTER_X, CENTER_Y, CENTER_Z, upX, upY, upZ)

        // Transform the 8 AABB corners into light-view space to compute tight ortho bounds
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (ix in 0..1) {
            val wx = if (ix == 0) BOUNDS_MIN_X else BOUNDS_MAX_X
            for (iy in 0..1) {
                val wy = if (iy == 0) BOUNDS_MIN_Y else BOUNDS_MAX_Y
                for (iz in 0..1) {
                    val wz = if (iz == 0) BOUNDS_MIN_Z else BOUNDS_MAX_Z
                    val vx = scratchView[0] * wx + scratchView[4] * wy + scratchView[8] * wz + scratchView[12]
                    val vy = scratchView[1] * wx + scratchView[5] * wy + scratchView[9] * wz + scratchView[13]
                    val vz = scratchView[2] * wx + scratchView[6] * wy + scratchView[10] * wz + scratchView[14]
                    if (vx < minX) minX = vx
                    if (vx > maxX) maxX = vx
                    if (vy < minY) minY = vy
                    if (vy > maxY) maxY = vy
                    if (vz < minZ) minZ = vz
                    if (vz > maxZ) maxZ = vz
                }
            }
        }

        // OpenGL view space looks along -Z, so near = -maxZ, far = -minZ
        val near = (-maxZ - 14f).coerceAtLeast(1f)
        val far = (-minZ + 14f).coerceAtLeast(near + 10f)

        setOrtho(scratchProj, minX, maxX, minY, maxY, near, far)
        multiply4x4(outLightViewProj, scratchProj, scratchView)
    }

    private fun setLookAt(
        m: FloatArray,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        centerX: Float,
        centerY: Float,
        centerZ: Float,
        upX: Float,
        upY: Float,
        upZ: Float,
    ) {
        var fx = centerX - eyeX
        var fy = centerY - eyeY
        var fz = centerZ - eyeZ
        val rlf = 1f / sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(0.0001f)
        fx *= rlf
        fy *= rlf
        fz *= rlf

        var sx = fy * upZ - fz * upY
        var sy = fz * upX - fx * upZ
        var sz = fx * upY - fy * upX
        val rls = 1f / sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(0.0001f)
        sx *= rls
        sy *= rls
        sz *= rls

        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        m[0] = sx
        m[1] = ux
        m[2] = -fx
        m[3] = 0f
        m[4] = sy
        m[5] = uy
        m[6] = -fy
        m[7] = 0f
        m[8] = sz
        m[9] = uz
        m[10] = -fz
        m[11] = 0f
        m[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
        m[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
        m[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
        m[15] = 1f
    }

    private fun setOrtho(
        m: FloatArray,
        left: Float,
        right: Float,
        bottom: Float,
        top: Float,
        near: Float,
        far: Float,
    ) {
        val rWidth = 1f / (right - left).coerceAtLeast(0.001f)
        val rHeight = 1f / (top - bottom).coerceAtLeast(0.001f)
        val rDepth = 1f / (far - near).coerceAtLeast(0.001f)
        for (i in 0 until 16) m[i] = 0f
        m[0] = 2f * rWidth
        m[5] = 2f * rHeight
        m[10] = -2f * rDepth
        m[12] = -(right + left) * rWidth
        m[13] = -(top + bottom) * rHeight
        m[14] = -(far + near) * rDepth
        m[15] = 1f
    }

    private fun multiply4x4(
        out: FloatArray,
        lhs: FloatArray,
        rhs: FloatArray,
    ) {
        for (col in 0 until 4) {
            val cOff = col * 4
            val r0 = rhs[cOff]
            val r1 = rhs[cOff + 1]
            val r2 = rhs[cOff + 2]
            val r3 = rhs[cOff + 3]
            out[cOff] = lhs[0] * r0 + lhs[4] * r1 + lhs[8] * r2 + lhs[12] * r3
            out[cOff + 1] = lhs[1] * r0 + lhs[5] * r1 + lhs[9] * r2 + lhs[13] * r3
            out[cOff + 2] = lhs[2] * r0 + lhs[6] * r1 + lhs[10] * r2 + lhs[14] * r3
            out[cOff + 3] = lhs[3] * r0 + lhs[7] * r1 + lhs[11] * r2 + lhs[15] * r3
        }
    }
}

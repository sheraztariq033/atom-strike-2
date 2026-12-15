package com.example.render

import com.example.game.AtmosphereParams
import com.example.game.DebrisParticle
import com.example.game.MissileProjectile
import com.example.game.WarheadKind
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Zero-allocation CPU-side packing utilities for instanced VFX particles/ambient dust
 * and batched camera-facing missile parabolic ribbons.
 */
object VfxBatchBuilder {
    /**
     * Per-instance attribute layout for [GlShaders.VFX_INSTANCED_VERTEX]:
     * `[posX, posY, posZ, scaleX, scaleY, scaleZ, r, g, b, alpha, coreGlow]`
     */
    const val PARTICLE_INSTANCE_FLOATS = 11
    const val PARTICLE_INSTANCE_STRIDE_BYTES = PARTICLE_INSTANCE_FLOATS * 4
    const val INITIAL_PARTICLE_CAPACITY = 384 // >= 250 particles + 68 ambientDust (318)

    /**
     * Per-vertex attribute layout for [GlShaders.VFX_RIBBON_VERTEX]:
     * `[posX, posY, posZ, r, g, b, alpha, across]`
     */
    const val RIBBON_SEGMENTS = 9
    const val RIBBON_POINTS_PER_MISSILE = RIBBON_SEGMENTS + 1
    const val RIBBON_VERTICES_PER_MISSILE = RIBBON_POINTS_PER_MISSILE * 2
    const val RIBBON_TRIANGLES_PER_MISSILE = RIBBON_SEGMENTS * 2
    const val RIBBON_INDICES_PER_MISSILE = RIBBON_TRIANGLES_PER_MISSILE * 3
    const val RIBBON_VERTEX_FLOATS = 8
    const val RIBBON_VERTEX_STRIDE_BYTES = RIBBON_VERTEX_FLOATS * 4
    const val INITIAL_RIBBON_MISSILE_CAPACITY = 32

    /**
     * Packs all active [particles] and [ambientDust] motes into [outBuffer] starting at index 0.
     * The caller must ensure [outBuffer] has capacity for at least
     * `(particles.size + ambientDust.size) * PARTICLE_INSTANCE_FLOATS` floats.
     *
     * Allocates zero heap objects.
     * @return total number of instances written.
     */
    fun packParticleAndDustInstances(
        particles: List<DebrisParticle>,
        ambientDust: Array<FloatArray>,
        atmosphere: AtmosphereParams,
        outBuffer: FloatBuffer,
    ): Int {
        outBuffer.clear()
        var count = 0

        // 1. Fire trails, sparks & debris particles
        val particleCount = particles.size
        for (i in 0 until particleCount) {
            val p = particles[i]
            val fade =
                if (p.lifetime > 0f) {
                    (1f - p.elapsed / p.lifetime).coerceIn(0f, 1f)
                } else {
                    0f
                }
            val s = p.size * (0.45f + 0.55f * fade)
            outBuffer.put(p.x)
            outBuffer.put(p.y)
            outBuffer.put(p.z)
            outBuffer.put(s)
            outBuffer.put(s)
            outBuffer.put(s)
            outBuffer.put(p.r)
            outBuffer.put(p.g)
            outBuffer.put(p.b)
            outBuffer.put(fade * 0.85f)
            outBuffer.put(0.7f)
            count++
        }

        // 2. Atmospheric desert dust motes (anisotropic scale preserved)
        val dustAlpha = 0.14f + atmosphere.dustIntensity * 0.32f
        val dustR = atmosphere.skyHorizonR
        val dustG = atmosphere.skyHorizonG
        val dustB = atmosphere.skyHorizonB
        val dustCount = ambientDust.size
        for (i in 0 until dustCount) {
            val d = ambientDust[i]
            val scaleFactor = d[3]
            outBuffer.put(d[0])
            outBuffer.put(d[1])
            outBuffer.put(d[2])
            outBuffer.put(0.18f * scaleFactor)
            outBuffer.put(0.10f * scaleFactor)
            outBuffer.put(0.18f * scaleFactor)
            outBuffer.put(dustR)
            outBuffer.put(dustG)
            outBuffer.put(dustB)
            outBuffer.put(dustAlpha)
            outBuffer.put(0.1f)
            count++
        }

        outBuffer.flip()
        return count
    }

    /**
     * Packs camera-facing parabolic ribbon strip vertices for all active [missiles] into [outBuffer].
     * The caller must ensure [outBuffer] has capacity for at least
     * `missiles.size * RIBBON_VERTICES_PER_MISSILE * RIBBON_VERTEX_FLOATS` floats.
     *
     * Allocates zero heap objects.
     * @return number of missiles packed.
     */
    fun packMissileRibbons(
        missiles: List<MissileProjectile>,
        camX: Float,
        camY: Float,
        camZ: Float,
        outBuffer: FloatBuffer,
    ): Int {
        outBuffer.clear()
        val missileCount = missiles.size
        for (mIdx in 0 until missileCount) {
            val m = missiles[mIdx]
            val tNow =
                if (m.duration > 0f) {
                    (m.elapsed / m.duration).coerceIn(0f, 1f)
                } else {
                    1f
                }
            val tailSpan =
                when (m.kind) {
                    WarheadKind.NUKE -> 0.72f
                    WarheadKind.RAIL -> 0.85f
                    else -> 0.56f
                }
            val tStart = (tNow - tailSpan).coerceAtLeast(0f)

            val r: Float
            val g: Float
            val b: Float
            when (m.kind) {
                WarheadKind.CRYO -> {
                    r = 0.24f
                    g = 0.92f
                    b = 1.0f
                }

                WarheadKind.RAIL -> {
                    r = 0.90f
                    g = 0.36f
                    b = 1.0f
                }

                WarheadKind.NUKE -> {
                    r = 1.0f
                    g = 0.86f
                    b = 0.32f
                }

                else -> {
                    r = 1.0f
                    g = 0.72f
                    b = 0.16f
                }
            }
            val baseWidth =
                when (m.kind) {
                    WarheadKind.NUKE -> 0.52f
                    WarheadKind.RAIL -> 0.24f
                    else -> 0.30f
                }

            val dxSpan = m.targetX - m.startX
            val dySpan = m.targetY - m.startY
            val dzSpan = m.targetZ - m.startZ
            val tDelta = tNow - tStart

            for (i in 0..RIBBON_SEGMENTS) {
                val frac = i.toFloat() / RIBBON_SEGMENTS
                val ti = tStart + tDelta * frac

                val px = m.startX + dxSpan * ti
                val pz = m.startZ + dzSpan * ti
                val py = m.startY + dySpan * ti + 4f * m.apexHeight * ti * (1f - ti)

                // Analytical tangent along parabolic trajectory dP/dt
                var tx = dxSpan
                var ty = dySpan + 4f * m.apexHeight * (1f - 2f * ti)
                var tz = dzSpan
                val tLen = sqrt(tx * tx + ty * ty + tz * tz)
                if (tLen > 0.0001f) {
                    tx /= tLen
                    ty /= tLen
                    tz /= tLen
                } else {
                    tx = 0f
                    ty = 1f
                    tz = 0f
                }

                // View vector from spine point toward camera
                val vx = camX - px
                val vy = camY - py
                val vz = camZ - pz

                // Camera-facing side vector = normalize(tangent x view)
                var sx = ty * vz - tz * vy
                var sy = tz * vx - tx * vz
                var sz = tx * vy - ty * vx
                var sLen = sqrt(sx * sx + sy * sy + sz * sz)
                if (sLen < 0.0001f) {
                    // Fallback orthogonal axis when viewing directly along tangent
                    val refX = if (abs(ty) > 0.9f) 1f else 0f
                    val refY = if (abs(ty) > 0.9f) 0f else 1f
                    sx = ty * 0f - tz * refY
                    sy = tz * refX - tx * 0f
                    sz = tx * refY - ty * refX
                    sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(0.0001f)
                }
                sx /= sLen
                sy /= sLen
                sz /= sLen

                // Half-width matches original cylinder radius (0.5 * width)
                val halfWidth = 0.5f * baseWidth * (0.25f + 0.85f * frac)
                val alpha = 0.12f + 0.72f * frac * frac

                // Left ribbon edge vertex (across = -1)
                outBuffer.put(px - sx * halfWidth)
                outBuffer.put(py - sy * halfWidth)
                outBuffer.put(pz - sz * halfWidth)
                outBuffer.put(r)
                outBuffer.put(g)
                outBuffer.put(b)
                outBuffer.put(alpha)
                outBuffer.put(-1f)

                // Right ribbon edge vertex (across = +1)
                outBuffer.put(px + sx * halfWidth)
                outBuffer.put(py + sy * halfWidth)
                outBuffer.put(pz + sz * halfWidth)
                outBuffer.put(r)
                outBuffer.put(g)
                outBuffer.put(b)
                outBuffer.put(alpha)
                outBuffer.put(1f)
            }
        }
        outBuffer.flip()
        return missileCount
    }

    /**
     * Generates the static triangle index buffer for up to [missileCapacity] batched missile ribbons.
     */
    fun buildMissileRibbonIndices(missileCapacity: Int): IntArray {
        val indices = IntArray(missileCapacity * RIBBON_INDICES_PER_MISSILE)
        var out = 0
        for (m in 0 until missileCapacity) {
            val baseVertex = m * RIBBON_VERTICES_PER_MISSILE
            for (s in 0 until RIBBON_SEGMENTS) {
                val v0 = baseVertex + s * 2
                val v1 = v0 + 1
                val v2 = v0 + 2
                val v3 = v0 + 3
                indices[out++] = v0
                indices[out++] = v1
                indices[out++] = v2
                indices[out++] = v1
                indices[out++] = v3
                indices[out++] = v2
            }
        }
        return indices
    }
}

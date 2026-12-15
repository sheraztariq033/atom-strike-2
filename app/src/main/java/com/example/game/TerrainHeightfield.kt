package com.example.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared deterministic 3D desert canyon heightfield used identically by both the
 * physics/raycast simulation and the OpenGL ES 3.0 terrain mesh generator.
 */
object TerrainHeightfield {
    const val SILO_X = 0f
    const val SILO_Z = 14.5f
    const val SILO_PAD_RADIUS = 6.2f

    const val MIN_X = -46f
    const val MAX_X = 46f
    const val MIN_Z = -62f
    const val MAX_Z = 28f

    const val PLAYABLE_MIN_X = -22f
    const val PLAYABLE_MAX_X = 18.5f
    const val PLAYABLE_MIN_Z = -42f
    const val PLAYABLE_MAX_Z = 16f

    const val DEFAULT_SEED: Long = 0x84F2A9L

    @Volatile
    var activeMap: com.example.data.BattleMap = com.example.data.BattleMap.NEW_YORK

    @Volatile
    var activeSeed: Long = DEFAULT_SEED

    fun formatDistrictSeed(
        map: com.example.data.BattleMap,
        seed: Long,
    ): String {
        val hex = (seed and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')
        return "${map.cityCode}-$hex"
    }

    /** Zero-allocation deterministic hash returning a float in [0f, 1f) for a given seed and slot. */
    private fun seedUnit(
        seed: Long,
        slot: Int,
    ): Float {
        var h = seed xor (slot.toLong() * 0x9E3779B97F4A7C15UL.toLong())
        h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        h = h xor (h ushr 31)
        return ((h ushr 40) and 0xFFFFFFL).toFloat() / 16777216f
    }

    fun getHeight(
        x: Float,
        z: Float,
    ): Float = getHeight(x, z, activeMap, activeSeed)

    fun getHeight(
        x: Float,
        z: Float,
        map: com.example.data.BattleMap,
        seed: Long,
    ): Float {
        // Dedicated seeded urban heightfields for each of the 4 real-world cities
        if (map.isCity) {
            val absX = abs(x)
            val s0 = seedUnit(seed, 0)
            val s1 = seedUnit(seed, 1)
            val s2 = seedUnit(seed, 2)
            val s3 = seedUnit(seed, 3)

            val rawCityH =
                when (map) {
                    com.example.data.BattleMap.NEW_YORK -> {
                        // Manhattan Midtown avenue grid: crisp curb step, seeded cross-street undulation, stepped Art Deco flank plinths
                        val avenueHalf = 13.7f + s0 * 0.9f
                        val curbStep = smoothStep(avenueHalf, avenueHalf + 1.4f, absX) * (0.55f + s1 * 0.25f)
                        val crossStreetPhase = s2 * 6.2831855f
                        val crossRipple =
                            0.14f * sin(z * (0.22f + s3 * 0.08f) + crossStreetPhase) *
                                (1f - smoothStep(13.5f, 17.0f, absX))
                        val blockTier1 = smoothStep(23.5f + s1 * 1.5f, 26.8f + s1 * 1.5f, absX) * (2.1f + s2 * 0.8f)
                        val blockTier2 = smoothStep(32.5f, 36.2f, absX) * (2.8f + s3 * 1.1f)
                        val northPlateau = smoothStep(45.5f, 53.5f, -z) * (2.6f + s0 * 1.0f)
                        val roadCrown = 0.09f * cos((x / avenueHalf).coerceIn(-1.5f, 1.5f))
                        roadCrown + crossRipple + curbStep + blockTier1 + blockTier2 + northPlateau
                    }

                    com.example.data.BattleMap.TOKYO -> {
                        // Minato neon ward: subtly winding elevated expressway crown + dense multi-tiered flank wards
                        val curveShift = (1.1f + s0 * 0.9f) * sin(z * (0.075f + s1 * 0.03f) + s2 * 6.2831855f)
                        val laneDist = abs(x - curveShift)
                        val curbStep = smoothStep(13.4f, 15.0f, laneDist) * (0.68f + s2 * 0.28f)
                        val wardTerrace1 = smoothStep(21.5f, 24.8f, laneDist) * (2.4f + s0 * 1.0f)
                        val wardTerrace2 = smoothStep(30.5f, 34.5f, laneDist) * (3.4f + s3 * 1.2f)
                        val baySlope = smoothStep(43.0f, 52.5f, -z) * (3.1f + s1 * 1.1f)
                        val expresswayCrown =
                            0.12f * cos((laneDist / 13.5f).coerceIn(0f, 1.5f)) +
                                0.11f * sin(z * 0.19f + s3 * 6.2831855f) * smoothStep(13.0f, 22.0f, laneDist)
                        expresswayCrown + curbStep + wardTerrace1 + wardTerrace2 + baySlope
                    }

                    com.example.data.BattleMap.LONDON -> {
                        // Thames Embankment: fortified riverfront basin, dual stepped stone quay walls, and bridge-approach swells
                        val quayWidth = 14.2f + s0 * 0.8f
                        val lowerQuay = smoothStep(quayWidth, quayWidth + 1.5f, absX) * (0.78f + s1 * 0.26f)
                        val upperEmbankment = smoothStep(24.0f, 27.5f, absX) * (2.3f + s2 * 0.9f)
                        val cityRise = smoothStep(33.5f, 37.5f, absX) * (2.6f + s0 * 0.9f)
                        val bridgeApproachZ = -18.0f - s3 * 14.0f
                        val bridgeSwell =
                            (0.32f + s1 * 0.18f) *
                                exp(-(((z - bridgeApproachZ) * (z - bridgeApproachZ)) / 85.0f)) *
                                smoothStep(11.0f, 16.5f, absX)
                        val northBank = smoothStep(46.5f, 54.5f, -z) * (2.9f + s2 * 0.8f)
                        val riverCrown = -0.08f * cos((x / quayWidth).coerceIn(-1.5f, 1.5f))
                        riverCrown + lowerQuay + upperEmbankment + cityRise + bridgeSwell + northBank
                    }

                    com.example.data.BattleMap.PARIS -> {
                        // Seine & Haussmannian grand boulevard: symmetrical promenade crown, stone balustrades, and Champs-de-Mars terrace
                        val boulevardHalf = 14.0f + s0 * 0.7f
                        val balustrade = smoothStep(boulevardHalf, boulevardHalf + 1.6f, absX) * (0.52f + s2 * 0.22f)
                        val plazaZ = -12.0f - s1 * 18.0f
                        val radialPlaza =
                            (0.45f + s3 * 0.28f) *
                                exp(-(((z - plazaZ) * (z - plazaZ)) / 110.0f)) *
                                smoothStep(14.5f, 22.0f, absX)
                        val haussmannBlock = smoothStep(25.0f, 28.5f, absX) * (1.85f + s0 * 0.75f)
                        val outerTerrace = smoothStep(34.0f, 38.0f, absX) * (2.4f + s1 * 0.9f)
                        val champDeMars = smoothStep(44.5f, 53.0f, -z) * (3.2f + s3 * 0.9f)
                        val promenadeCrown = 0.11f * cos((x / boulevardHalf).coerceIn(-1.5f, 1.5f))
                        promenadeCrown + balustrade + radialPlaza + haussmannBlock + outerTerrace + champDeMars
                    }

                    else -> {
                        val sidewalkStep = smoothStep(14.0f, 15.6f, absX) * 0.58f
                        val outerBlock = smoothStep(24.5f, 27.5f, absX) * 2.2f + smoothStep(33.0f, 36.5f, absX) * 3.0f
                        val northShelf = smoothStep(46.0f, 54.0f, -z) * 2.8f
                        val roadCrown = 0.08f * cos((x / 14f).coerceIn(-1.5f, 1.5f))
                        roadCrown + sidewalkStep + outerBlock + northShelf
                    }
                }

            // Preserve the flat concrete silo pad around SILO_X and SILO_Z within SILO_PAD_RADIUS
            val dx = x - SILO_X
            val dz = z - SILO_Z
            val dist = sqrt(dx * dx + dz * dz)
            val padBlend = smoothStep(SILO_PAD_RADIUS * 0.72f, SILO_PAD_RADIUS * 1.45f, dist)
            return rawCityH * padBlend
        }

        // Gentle terrain undulations tailored per frontier wilderness theater
        val dunes =
            when (map) {
                com.example.data.BattleMap.GLACIER_OUTPOST -> {
                    0.52f * sin(x * 0.16f + 0.8f) * cos(z * 0.14f) + 0.28f * abs(sin(x * 0.25f - z * 0.20f))
                }

                com.example.data.BattleMap.OBSIDIAN_CALDERA -> {
                    -0.25f * exp(-((x * x) / 38f)) + 0.45f * sin(x * 0.20f) * cos(z * 0.15f) + 0.22f * cos(x * 0.42f + z * 0.38f)
                }

                com.example.data.BattleMap.EMERALD_WASTELAND -> {
                    0.56f * sin(x * 0.13f - 0.4f) * cos(z * 0.12f + 0.2f) + 0.25f * sin(x * 0.29f + z * 0.26f)
                }

                else -> {
                    0.42f * sin(x * 0.14f + 0.5f) * cos(z * 0.11f - 0.3f) +
                        0.22f * sin(x * 0.31f - z * 0.24f) +
                        0.12f * cos(x * 0.55f + z * 0.48f)
                }
            }

        // Right-side framing cliff
        val rightEdge = x - (16.0f + 2.2f * sin(z * 0.12f) + 1.1f * cos(z * 0.27f))
        var rightMesa = 0f
        if (rightEdge > 0f) {
            val t1 = smoothStep(0f, 3.8f, rightEdge)
            val t2 = smoothStep(6.5f, 11.5f, rightEdge)
            val rockNoise = 0.55f * sin(z * 0.36f + x * 0.22f) + 0.3f * cos(z * 0.72f)
            val heightScale =
                when (map) {
                    com.example.data.BattleMap.OBSIDIAN_CALDERA -> 1.18f
                    com.example.data.BattleMap.GLACIER_OUTPOST -> 1.12f
                    else -> 1.0f
                }
            rightMesa = (t1 * 5.2f + t2 * 5.4f + t1 * rockNoise) * heightScale
        }

        // Left-side craggy ridge framing the valley
        val leftEdge = -x - (20.5f + 2.6f * cos(z * 0.10f + 0.7f))
        var leftMesa = 0f
        if (leftEdge > 0f) {
            val t1 = smoothStep(0f, 4.4f, leftEdge)
            val t2 = smoothStep(7.5f, 13.0f, leftEdge)
            val rockNoise = 0.6f * cos(z * 0.33f - x * 0.19f)
            leftMesa = t1 * 4.5f + t2 * 4.8f + t1 * rockNoise
        }

        // Far northern monumental horizon ridge / caldera rim
        val northEdge = -z - (43.0f + 3.2f * sin(x * 0.11f))
        var northMesa = 0f
        if (northEdge > 0f) {
            val t = smoothStep(0f, 9.5f, northEdge)
            val canyonPass = 1f - 0.55f * exp(-((x - 1.5f) * (x - 1.5f)) / 95f)
            val peakMult = if (map == com.example.data.BattleMap.OBSIDIAN_CALDERA) 1.28f else 1.0f
            northMesa = (t * 11.5f * canyonPass + t * 0.8f * sin(x * 0.45f)) * peakMult
        }

        // Scattered mid-field outcrops
        val outcrop1 = 1.85f * exp(-(((x - 11.5f) * (x - 11.5f) + (z + 6.0f) * (z + 6.0f)) / 9.5f))
        val outcrop2 = 1.6f * exp(-(((x + 14.5f) * (x + 14.5f) + (z + 18.0f) * (z + 18.0f)) / 11.0f))

        var h = dunes + rightMesa + leftMesa + northMesa + outcrop1 + outcrop2

        // Smoothly flatten concrete bunker pad around the nuclear silo
        val dx = x - SILO_X
        val dz = z - SILO_Z
        val dist = sqrt(dx * dx + dz * dz)
        val padBlend = smoothStep(SILO_PAD_RADIUS * 0.72f, SILO_PAD_RADIUS * 1.45f, dist)
        h *= padBlend

        return h
    }

    fun smoothStep(
        edge0: Float,
        edge1: Float,
        x: Float,
    ): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Intersects a 3D camera ray (origin + dir * t) against the heightfield using
     * raymarching + binary refinement for crisp tap-to-world targeting.
     */
    fun raycast(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        outHit: FloatArray,
    ): Boolean {
        var prevT = 1f
        var prevDiff = (oy + dy * prevT) - getHeight(ox + dx * prevT, oz + dz * prevT)
        val maxT = 115f
        val step = 1.15f
        var t = prevT + step
        while (t <= maxT) {
            val px = ox + dx * t
            val py = oy + dy * t
            val pz = oz + dz * t
            val diff = py - getHeight(px, pz)
            if (diff <= 0f && prevDiff >= 0f) {
                var lo = prevT
                var hi = t
                repeat(7) {
                    val mid = (lo + hi) * 0.5f
                    val mx = ox + dx * mid
                    val my = oy + dy * mid
                    val mz = oz + dz * mid
                    if (my - getHeight(mx, mz) > 0f) lo = mid else hi = mid
                }
                val finalT = (lo + hi) * 0.5f
                val hx = (ox + dx * finalT).coerceIn(PLAYABLE_MIN_X - 4f, PLAYABLE_MAX_X + 4f)
                val hz = (oz + dz * finalT).coerceIn(PLAYABLE_MIN_Z, PLAYABLE_MAX_Z)
                outHit[0] = hx
                outHit[1] = getHeight(hx, hz)
                outHit[2] = hz
                return true
            }
            prevT = t
            prevDiff = diff
            t += step
        }
        // Fallback plane intersection at y = 0 if looking downward near horizon
        if (dy < -0.01f) {
            val pt = -oy / dy
            if (pt > 0f && pt < 140f) {
                val hx = (ox + dx * pt).coerceIn(PLAYABLE_MIN_X, PLAYABLE_MAX_X)
                val hz = (oz + dz * pt).coerceIn(PLAYABLE_MIN_Z, PLAYABLE_MAX_Z)
                outHit[0] = hx
                outHit[1] = getHeight(hx, hz)
                outHit[2] = hz
                return true
            }
        }
        // Horizon / above-horizon fallback: intersect far (or near) playable boundary plane
        if (abs(dz) > 0.0001f) {
            val boundaryZ = if (dz < 0f) PLAYABLE_MIN_Z else PLAYABLE_MAX_Z
            val planeT = (boundaryZ - oz) / dz
            if (planeT > 0f) {
                val hx = (ox + dx * planeT).coerceIn(PLAYABLE_MIN_X, PLAYABLE_MAX_X)
                outHit[0] = hx
                outHit[1] = getHeight(hx, boundaryZ)
                outHit[2] = boundaryZ
                return true
            }
        }
        // Final clamped fallback for degenerate horizontal rays
        val hx = (ox + dx * 60f).coerceIn(PLAYABLE_MIN_X, PLAYABLE_MAX_X)
        val hz = (oz + dz * 60f).coerceIn(PLAYABLE_MIN_Z, PLAYABLE_MAX_Z)
        outHit[0] = hx
        outHit[1] = getHeight(hx, hz)
        outHit[2] = hz
        return true
    }
}

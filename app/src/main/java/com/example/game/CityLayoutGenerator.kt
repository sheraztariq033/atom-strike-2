package com.example.game

import com.example.data.BattleMap
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic seeded procedural layout generator for real-world city districts.
 * Places flank skylines, northern vistas, bridges, curb pylons, and city-specific landmarks
 * while keeping the central enemy advance corridor and silo pad clear of solid structures.
 */
object CityLayoutGenerator {
    const val CORRIDOR_HALF_WIDTH = 15.2f
    const val NORTH_VISTA_MAX_Z = -43.5f
    private const val SILO_CLEAR_RADIUS = TerrainHeightfield.SILO_PAD_RADIUS + 5.5f

    private fun seededRandom(
        map: BattleMap,
        seed: Long,
    ): Random {
        val mixed = seed xor ((map.ordinal.toLong() + 1L) * 0x9E3779B97F4A7C15UL.toLong())
        return Random(mixed)
    }

    private fun randRange(
        rng: Random,
        min: Float,
        max: Float,
    ): Float = min + rng.nextFloat() * (max - min)

    fun generate(
        map: BattleMap,
        seed: Long,
        heightAt: (Float, Float) -> Float = { x, z -> TerrainHeightfield.getHeight(x, z, map, seed) },
    ): List<CanyonProp> {
        if (!map.isCity) return emptyList()

        val rng = seededRandom(map, seed)
        val props = mutableListOf<CanyonProp>()

        fun isClearOfSilo(
            x: Float,
            z: Float,
            margin: Float = 0f,
        ): Boolean {
            val dx = x - TerrainHeightfield.SILO_X
            val dz = z - TerrainHeightfield.SILO_Z
            return sqrt(dx * dx + dz * dz) > (SILO_CLEAR_RADIUS + margin)
        }

        fun addProp(
            x: Float,
            z: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            yaw: Float,
            kind: PropKind,
            variant: Int = 0,
        ) {
            props.add(CanyonProp(x, heightAt(x, z), z, sx, sy, sz, yaw, kind, variant))
        }

        fun addSolidBuilding(
            rawX: Float,
            z: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            yaw: Float,
            kind: PropKind,
            variant: Int,
        ) {
            // Enforce corridor clearance so ground enemies and raycasts never clip solid buildings
            val x =
                if (z > NORTH_VISTA_MAX_Z) {
                    val minCenterX = CORRIDOR_HALF_WIDTH + sx * 0.5f + 0.6f
                    if (abs(rawX) < minCenterX) {
                        if (rawX >= 0f) minCenterX else -minCenterX
                    } else {
                        rawX
                    }
                } else {
                    rawX
                }
            if (!isClearOfSilo(x, z, maxOf(sx, sz) * 0.5f)) return
            addProp(x, z, sx, sy, sz, yaw, kind, variant)
        }

        // City architectural profile parameters
        val minHeight: Float
        val maxHeight: Float
        val outerMinH: Float
        val outerMaxH: Float
        val innerTowerCountPerSide: Int
        val bridgeVariant: Int
        val pylonVariantLeft: Int
        val pylonVariantRight: Int

        when (map) {
            BattleMap.NEW_YORK -> {
                minHeight = 14.5f
                maxHeight = 25.0f
                outerMinH = 22.0f
                outerMaxH = 30.0f
                innerTowerCountPerSide = 5
                bridgeVariant = 0
                pylonVariantLeft = 0
                pylonVariantRight = 1
            }

            BattleMap.TOKYO -> {
                minHeight = 15.0f
                maxHeight = 26.5f
                outerMinH = 23.0f
                outerMaxH = 31.0f
                innerTowerCountPerSide = 5
                bridgeVariant = 1
                pylonVariantLeft = 0
                pylonVariantRight = 2
            }

            BattleMap.LONDON -> {
                minHeight = 12.0f
                maxHeight = 21.5f
                outerMinH = 18.0f
                outerMaxH = 26.0f
                innerTowerCountPerSide = 4
                bridgeVariant = 3
                pylonVariantLeft = 0
                pylonVariantRight = 1
            }

            BattleMap.PARIS -> {
                minHeight = 11.5f
                maxHeight = 18.5f
                outerMinH = 16.5f
                outerMaxH = 23.5f
                innerTowerCountPerSide = 4
                bridgeVariant = 2
                pylonVariantLeft = 2
                pylonVariantRight = 2
            }

            else -> {
                minHeight = 14.0f
                maxHeight = 22.0f
                outerMinH = 20.0f
                outerMaxH = 26.0f
                innerTowerCountPerSide = 4
                bridgeVariant = 0
                pylonVariantLeft = 0
                pylonVariantRight = 1
            }
        }

        // 1. Inner flank skyscrapers on left & right sides of the avenue
        for (side in floatArrayOf(-1f, 1f)) {
            val zStart = randRange(rng, 4.5f, 7.2f)
            val zEnd = randRange(rng, -34.5f, -31.0f)
            val step = (zStart - zEnd) / (innerTowerCountPerSide - 1).coerceAtLeast(1)
            for (i in 0 until innerTowerCountPerSide) {
                val z = zStart - i * step + randRange(rng, -1.6f, 1.6f)
                val w = randRange(rng, 4.0f, 5.4f)
                val d = randRange(rng, 4.2f, 5.4f)
                val h = randRange(rng, minHeight, maxHeight)
                val x = side * randRange(rng, 19.2f, 22.4f)
                val variant = rng.nextInt(3)
                addSolidBuilding(x, z, w, h, d, 0f, PropKind.SKYSCRAPER, variant)
            }

            // 2. Outer second-row skyline monoliths for deep urban silhouette
            val outerZSlots =
                floatArrayOf(
                    randRange(rng, -4.5f, 1.0f),
                    randRange(rng, -21.0f, -13.5f),
                    randRange(rng, -36.5f, -29.0f),
                )
            for (oz in outerZSlots) {
                val w = randRange(rng, 5.0f, 6.2f)
                val d = randRange(rng, 4.8f, 6.0f)
                val h = randRange(rng, outerMinH, outerMaxH)
                val x = side * randRange(rng, 26.8f, 31.2f)
                addSolidBuilding(x, oz, w, h, d, 0f, PropKind.SKYSCRAPER, rng.nextInt(3))
            }
        }

        // 3. Far northern skyline framing the city landmark (behind PLAYABLE_MIN_Z = -42)
        val landmarkX = randRange(rng, -3.8f, 3.8f)
        val landmarkZ = randRange(rng, -48.2f, -45.4f)
        val leftNorthX = -randRange(rng, 13.5f, 17.5f)
        val rightNorthX = randRange(rng, 13.5f, 17.5f)
        addSolidBuilding(
            leftNorthX,
            randRange(rng, -48.0f, -44.8f),
            randRange(rng, 5.0f, 6.0f),
            randRange(rng, minHeight + 3f, maxHeight + 2f),
            randRange(rng, 4.8f, 5.6f),
            0f,
            PropKind.SKYSCRAPER,
            rng.nextInt(3),
        )
        addSolidBuilding(
            rightNorthX,
            randRange(rng, -48.0f, -44.8f),
            randRange(rng, 5.0f, 6.0f),
            randRange(rng, minHeight + 3f, maxHeight + 2f),
            randRange(rng, 4.8f, 5.6f),
            0f,
            PropKind.SKYSCRAPER,
            rng.nextInt(3),
        )

        // 4. Iconic real-world city landmark + city-specific urban accents
        when (map) {
            BattleMap.NEW_YORK -> {
                // Empire Spire (stepped Art Deco skyscraper with tall broadcast spire)
                val spireScale = randRange(rng, 0.96f, 1.12f)
                addSolidBuilding(
                    landmarkX,
                    landmarkZ,
                    6.8f * spireScale,
                    33.5f * spireScale,
                    6.4f * spireScale,
                    0f,
                    PropKind.EMPIRE_SPIRE,
                    0,
                )
                // Manhattan suspension bridge framing the far Midtown avenue
                addProp(0.0f, randRange(rng, -39.2f, -36.2f), 1.38f, 1.28f, 1.22f, 0f, PropKind.BRIDGE_ARCH, bridgeVariant)
            }

            BattleMap.TOKYO -> {
                // Tokyo Tower (vermilion-and-white lattice communications tower)
                val towerScale = randRange(rng, 0.96f, 1.12f)
                addSolidBuilding(
                    landmarkX,
                    landmarkZ,
                    7.6f * towerScale,
                    34.0f * towerScale,
                    7.6f * towerScale,
                    randRange(rng, -8f, 8f),
                    PropKind.TOKYO_TOWER,
                    1,
                )
                // Minato Rainbow Bridge & flank expressway overpass
                addProp(0.0f, randRange(rng, -39.0f, -36.0f), 1.38f, 1.26f, 1.20f, 0f, PropKind.BRIDGE_ARCH, bridgeVariant)
                val flankSide = if (rng.nextBoolean()) 1f else -1f
                addProp(flankSide * 17.0f, randRange(rng, -25.5f, -20.5f), 0.72f, 0.86f, 0.85f, 90f, PropKind.BRIDGE_ARCH, 0)
            }

            BattleMap.LONDON -> {
                // Big Ben / Elizabeth Tower overlooking the Thames Embankment
                val clockScale = randRange(rng, 0.95f, 1.10f)
                addSolidBuilding(
                    landmarkX,
                    landmarkZ,
                    5.8f * clockScale,
                    31.5f * clockScale,
                    5.8f * clockScale,
                    0f,
                    PropKind.BIG_BEN_TOWER,
                    2,
                )
                // Fortified Thames bridge crossings
                addProp(0.0f, randRange(rng, -38.8f, -35.8f), 1.42f, 1.30f, 1.28f, 0f, PropKind.BRIDGE_ARCH, bridgeVariant)
                addProp(0.0f, randRange(rng, -24.5f, -21.0f), 1.36f, 1.12f, 1.12f, 0f, PropKind.BRIDGE_ARCH, bridgeVariant)
            }

            BattleMap.PARIS -> {
                // Eiffel Tower rising above the Champs-de-Mars vista
                val eiffelScale = randRange(rng, 0.96f, 1.12f)
                addSolidBuilding(
                    landmarkX,
                    landmarkZ,
                    8.6f * eiffelScale,
                    35.5f * eiffelScale,
                    8.6f * eiffelScale,
                    randRange(rng, -6f, 6f),
                    PropKind.EIFFEL_TOWER,
                    2,
                )
                // Grand Seine arch bridge
                addProp(0.0f, randRange(rng, -39.0f, -36.0f), 1.40f, 1.24f, 1.22f, 0f, PropKind.BRIDGE_ARCH, bridgeVariant)
            }

            else -> {
                Unit
            }
        }

        // 5. Curb streetlamp pylons lining both sides of the central avenue (deterministic seeded Z spacing)
        val pylonZStart = randRange(rng, 5.2f, 7.6f)
        val pylonStep = randRange(rng, 12.2f, 14.4f)
        for (i in 0 until 3) {
            val z = pylonZStart - i * pylonStep
            addProp(-13.8f, z, 1.0f, 1.0f, 1.0f, 90f, PropKind.STREET_PYLON, pylonVariantLeft)
            addProp(13.8f, z, 1.0f, 1.0f, 1.0f, -90f, PropKind.STREET_PYLON, pylonVariantRight)
        }

        return props
    }
}

package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CityProceduralGenerationTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    @Test
    fun battleMap_exposesFourRealWorldCitiesAndNoFictionalCityNames() {
        val cities = BattleMap.entries.filter { it.isCity }
        assertEquals(4, cities.size)
        assertEquals(
            setOf("NEW_YORK", "TOKYO", "LONDON", "PARIS"),
            cities.map { it.name }.toSet(),
        )
        val allNames = BattleMap.entries.map { it.name }.toSet()
        for (legacy in listOf("NEO_TOKYO", "SOLAR_CITADEL", "IRON_METROPOLIS", "NEON_MEGACITY")) {
            assertFalse("Fictional city $legacy must not exist", legacy in allNames)
        }
    }

    @Test
    fun legacySavedMapNames_migrateToRealWorldCities() {
        assertEquals(BattleMap.TOKYO, BattleMap.fromSavedName("NEO_TOKYO"))
        assertEquals(BattleMap.NEW_YORK, BattleMap.fromSavedName("SOLAR_CITADEL"))
        assertEquals(BattleMap.LONDON, BattleMap.fromSavedName("IRON_METROPOLIS"))
        assertEquals(BattleMap.PARIS, BattleMap.fromSavedName("NEON_MEGACITY"))
        assertEquals(BattleMap.NEW_YORK, BattleMap.fromSavedName("UNKNOWN_CITY"))
        assertEquals(BattleMap.GLACIER_OUTPOST, BattleMap.fromSavedName("GLACIER_OUTPOST"))
    }

    @Test
    fun terrainHeightfield_preservesFlatSiloPadAcrossAllCitiesAndSeeds() {
        val cities = BattleMap.entries.filter { it.isCity }
        val seeds = longArrayOf(0x84F2A9L, 0x123456L, 0xABCDEFL, 0x55AA33L)
        for (city in cities) {
            for (seed in seeds) {
                // Sample inside SILO_PAD_RADIUS * 0.72f (~4.46f) around (SILO_X, SILO_Z)
                for (dx in floatArrayOf(-3.0f, 0f, 3.0f)) {
                    for (dz in floatArrayOf(-3.0f, 0f, 3.0f)) {
                        val x = TerrainHeightfield.SILO_X + dx
                        val z = TerrainHeightfield.SILO_Z + dz
                        val dist = sqrt(dx * dx + dz * dz)
                        if (dist <= TerrainHeightfield.SILO_PAD_RADIUS * 0.70f) {
                            val h = TerrainHeightfield.getHeight(x, z, city, seed)
                            assertEquals(
                                "Silo pad must remain flat for $city seed=$seed at ($x,$z)",
                                0f,
                                h,
                                0.0001f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun cityGeneration_isDeterministicForSameMapAndSeed() {
        val cities = BattleMap.entries.filter { it.isCity }
        val seed = 0x77C1E2L
        for (city in cities) {
            val propsA = CityLayoutGenerator.generate(city, seed)
            val propsB = CityLayoutGenerator.generate(city, seed)
            assertEquals(propsA.size, propsB.size)
            for (i in propsA.indices) {
                assertEquals(propsA[i].kind, propsB[i].kind)
                assertEquals(propsA[i].x, propsB[i].x, 0.0001f)
                assertEquals(propsA[i].y, propsB[i].y, 0.0001f)
                assertEquals(propsA[i].z, propsB[i].z, 0.0001f)
                assertEquals(propsA[i].scaleX, propsB[i].scaleX, 0.0001f)
                assertEquals(propsA[i].scaleY, propsB[i].scaleY, 0.0001f)
            }
        }
    }

    @Test
    fun eachRealWorldCity_placesItsRecognizableLandmarkAndKeepsCorridorClear() {
        val expectedLandmarks =
            mapOf(
                BattleMap.NEW_YORK to PropKind.EMPIRE_SPIRE,
                BattleMap.TOKYO to PropKind.TOKYO_TOWER,
                BattleMap.LONDON to PropKind.BIG_BEN_TOWER,
                BattleMap.PARIS to PropKind.EIFFEL_TOWER,
            )
        val solidKinds =
            setOf(
                PropKind.SKYSCRAPER,
                PropKind.INDUSTRIAL_STACK,
                PropKind.EMPIRE_SPIRE,
                PropKind.TOKYO_TOWER,
                PropKind.BIG_BEN_TOWER,
                PropKind.EIFFEL_TOWER,
            )
        val seeds = longArrayOf(0x84F2A9L, 0x001122L, 0xCAFE42L, 0x998877L)

        for ((city, landmarkKind) in expectedLandmarks) {
            for (seed in seeds) {
                val props = CityLayoutGenerator.generate(city, seed)
                assertTrue(
                    "$city must include landmark $landmarkKind for seed=$seed",
                    props.any { it.kind == landmarkKind },
                )
                for (prop in props) {
                    if (prop.kind in solidKinds && prop.z > CityLayoutGenerator.NORTH_VISTA_MAX_Z) {
                        val innerEdgeX = abs(prop.x) - prop.scaleX * 0.5f
                        assertTrue(
                            "Solid prop ${prop.kind} at x=${prop.x}, z=${prop.z} clipped corridor in $city",
                            innerEdgeX >= CityLayoutGenerator.CORRIDOR_HALF_WIDTH,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun consecutiveRuns_withAutoRandomizeEnabled_rollNewSeedAndRebuildTerrainAndProps() {
        simulation.selectMap(BattleMap.NEW_YORK)
        simulation.setAutoRandomizeDistrict(true)
        simulation.drainPendingCommands()

        simulation.startNewRun()
        simulation.drainPendingCommands()
        val seed1 = simulation.activeSeed
        val props1 = simulation.canyonProps.map { Triple(it.x, it.y, it.z) }
        val heights1 = sampleTerrainGrid(BattleMap.NEW_YORK, seed1)

        simulation.startNewRun()
        simulation.drainPendingCommands()
        val seed2 = simulation.activeSeed
        val props2 = simulation.canyonProps.map { Triple(it.x, it.y, it.z) }
        val heights2 = sampleTerrainGrid(BattleMap.NEW_YORK, seed2)

        assertNotEquals("Consecutive runs must produce distinct activeSeed values", seed1, seed2)
        assertNotEquals("Consecutive runs must produce distinct canyonProps coordinates", props1, props2)
        assertNotEquals("Consecutive runs must produce distinct terrain height samples", heights1, heights2)
    }

    @Test
    fun deployWithAutoRandomizeOff_preservesDisplayedSeed() {
        simulation.selectMap(BattleMap.LONDON)
        simulation.setDistrictSeed(0x42BEEFL)
        simulation.setAutoRandomizeDistrict(false)
        simulation.drainPendingCommands()

        val expectedSeed = simulation.activeSeed
        val expectedProps = simulation.canyonProps.map { Triple(it.x, it.y, it.z) }

        simulation.startNewRun()
        simulation.drainPendingCommands()

        assertEquals(expectedSeed, simulation.activeSeed)
        assertEquals(expectedProps, simulation.canyonProps.map { Triple(it.x, it.y, it.z) })
    }

    @Test
    fun rerollDistrict_updatesSeedAndPropsImmediately() {
        simulation.selectMap(BattleMap.PARIS)
        simulation.setDistrictSeed(0x112233L)
        simulation.drainPendingCommands()
        val beforeSeed = simulation.activeSeed
        val beforeProps = simulation.canyonProps.map { Triple(it.x, it.y, it.z) }

        simulation.rerollDistrict()
        simulation.drainPendingCommands()

        assertNotEquals(beforeSeed, simulation.activeSeed)
        assertNotEquals(beforeProps, simulation.canyonProps.map { Triple(it.x, it.y, it.z) })
    }

    private fun sampleTerrainGrid(
        map: BattleMap,
        seed: Long,
    ): List<Float> {
        val out = mutableListOf<Float>()
        for (x in floatArrayOf(-34f, -26f, -15f, 0f, 15f, 26f, 34f)) {
            for (z in floatArrayOf(-50f, -32f, -18f, -4f)) {
                out.add(TerrainHeightfield.getHeight(x, z, map, seed))
            }
        }
        return out
    }
}

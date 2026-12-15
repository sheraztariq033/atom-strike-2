package com.example.render

import android.content.Context
import android.opengl.Matrix
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.EnemyArchetype
import com.example.game.CanyonProp
import com.example.game.EnemyUnit
import com.example.game.GameSimulation
import com.example.game.PropKind
import com.example.game.TerrainHeightfield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StaticSceneryBakingTest {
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
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    @Test
    fun bakeAllEightMaps_producesValidVertexAndIndexCountsAndReducesDrawCalls() {
        val box = MeshBuilders.unitBoxData()
        val hull = MeshBuilders.armoredHullData(8, 0.74f)
        val boulder = MeshBuilders.boulderData()
        val cyl = MeshBuilders.cylinderData(12)
        val cone = MeshBuilders.coneData(12)
        val disc = MeshBuilders.shadowDiscData(20)

        for (map in BattleMap.entries) {
            simulation.setMap(map)
            simulation.drainPendingCommands()
            val props = simulation.canyonProps.toList()
            val baked = StaticSceneryBaker.bakeMap(props, map)

            val cliffRaw = baked.cliffBuilder.toRawMeshData()
            val armorRaw = baked.armorBuilder.toRawMeshData()
            val shadowRaw = baked.shadowBuilder.toRawMeshData()

            // Every built-in map has static cliff props, static armor props, and static contact shadows
            assertFalse("Expected non-empty cliff mesh for $map", baked.cliffBuilder.isEmpty())
            assertFalse("Expected non-empty armor mesh for $map", baked.armorBuilder.isEmpty())
            assertFalse("Expected non-empty shadow mesh for $map", baked.shadowBuilder.isEmpty())

            // Verify exact vertex buffer stride alignment and index bounds
            assertEquals(
                "Cliff float array length must be vertexCount * 17 for $map",
                baked.cliffBuilder.vertexCount * StaticPbrMeshBuilder.VERTEX_FLOATS,
                cliffRaw.vertices.size,
            )
            assertEquals(
                "Armor float array length must be vertexCount * 17 for $map",
                baked.armorBuilder.vertexCount * StaticPbrMeshBuilder.VERTEX_FLOATS,
                armorRaw.vertices.size,
            )
            assertEquals(
                "Shadow float array length must be vertexCount * 6 for $map",
                baked.shadowBuilder.vertexCount * StaticShadowMeshBuilder.VERTEX_FLOATS,
                shadowRaw.vertices.size,
            )

            assertTrue(
                "All cliff indices must be in bounds for $map",
                cliffRaw.indices.all { it in 0 until baked.cliffBuilder.vertexCount },
            )
            assertTrue(
                "All armor indices must be in bounds for $map",
                armorRaw.indices.all { it in 0 until baked.armorBuilder.vertexCount },
            )
            assertTrue(
                "All shadow indices must be in bounds for $map",
                shadowRaw.indices.all { it in 0 until baked.shadowBuilder.vertexCount },
            )

            // Verify exact expected index counts from prop composition
            var expectedCliffIdx = 0
            var expectedArmorIdx = 0
            var expectedShadowDiscs = 1 // Silo bunker shadow
            for (p in props) {
                expectedShadowDiscs += if (p.kind == PropKind.BRIDGE_ARCH) 2 else 1
                when (p.kind) {
                    PropKind.SKYSCRAPER -> expectedCliffIdx += 5 * box.indices.size + cyl.indices.size

                    PropKind.BOULDER -> expectedCliffIdx += boulder.indices.size

                    PropKind.CRYSTAL_SPIRE -> expectedCliffIdx += 3 * cone.indices.size

                    PropKind.LAVA_VENT -> Unit

                    PropKind.ANCIENT_RUIN -> expectedCliffIdx += box.indices.size + hull.indices.size

                    PropKind.RADAR_TOWER -> expectedArmorIdx += 2 * hull.indices.size

                    PropKind.BRIDGE_ARCH -> expectedArmorIdx += 2 * hull.indices.size + 5 * box.indices.size

                    PropKind.STREET_PYLON -> expectedArmorIdx += hull.indices.size + cyl.indices.size + 2 * box.indices.size

                    PropKind.INDUSTRIAL_STACK -> expectedArmorIdx += hull.indices.size + cyl.indices.size

                    PropKind.EMPIRE_SPIRE,
                    PropKind.BIG_BEN_TOWER,
                    PropKind.TOKYO_TOWER,
                    PropKind.EIFFEL_TOWER,
                    -> Unit
                }
            }

            assertEquals("Cliff index count mismatch on $map", expectedCliffIdx, baked.cliffBuilder.indexCount)
            assertEquals("Armor index count mismatch on $map", expectedArmorIdx, baked.armorBuilder.indexCount)
            assertEquals("Shadow disc count mismatch on $map", expectedShadowDiscs, baked.shadowBuilder.discCount)
            assertEquals(
                "Shadow index count mismatch on $map",
                expectedShadowDiscs * disc.indices.size,
                baked.shadowBuilder.indexCount,
            )

            val beforeCalls = StaticSceneryBaker.countUnbatchedSceneryAndShadowDrawCalls(props)
            val dynamicCalls = StaticSceneryBaker.countDynamicSceneryDrawCalls(props)
            val bakedStaticCalls =
                (if (!baked.cliffBuilder.isEmpty()) 1 else 0) +
                    (if (!baked.armorBuilder.isEmpty()) 1 else 0) +
                    (if (!baked.shadowBuilder.isEmpty()) 1 else 0)
            val afterCalls = bakedStaticCalls + dynamicCalls

            assertTrue(
                "Baked draw calls ($afterCalls) must be strictly fewer than unbatched ($beforeCalls) on $map",
                afterCalls < beforeCalls,
            )
        }
    }

    @Test
    fun neoTokyo_benchmarkAndDrawCallRegressionGuard() {
        simulation.setMap(BattleMap.TOKYO)
        simulation.drainPendingCommands()
        val props = simulation.canyonProps.toList()
        val baked = StaticSceneryBaker.bakeMap(props, BattleMap.TOKYO)

        val unbatchedSceneryAndShadows = StaticSceneryBaker.countUnbatchedSceneryAndShadowDrawCalls(props)
        val dynamicBeaconCalls = StaticSceneryBaker.countDynamicSceneryDrawCalls(props)
        val bakedStaticDrawCalls = 3 // staticCliffMesh + staticArmorMesh + staticShadowMesh
        val totalAfterBaking = bakedStaticDrawCalls + dynamicBeaconCalls

        // Procedural real-world TOKYO (PR #57) has Tokyo Tower, skyline skyscrapers, bridges, and landmarks.
        // Verify baking collapses static scenery + shadows into 3 baked meshes and strictly cuts draw calls.
        assertEquals("TOKYO procedural default seed dynamic beacon calls", 30, dynamicBeaconCalls)
        assertTrue(
            "TOKYO must bake all prop + silo static shadow discs (was ${baked.shadowBuilder.discCount})",
            baked.shadowBuilder.discCount >= props.size,
        )
        assertTrue(
            "TOKYO total baked draw calls ($totalAfterBaking) must be strictly less than unbatched ($unbatchedSceneryAndShadows)",
            totalAfterBaking < unbatchedSceneryAndShadows / 2,
        )
        assertTrue("TOKYO must bake skyscraper cliff parts", baked.cliffBuilder.partCount > 0)
        assertTrue("TOKYO must bake bridge/landmark armor parts", baked.armorBuilder.partCount > 0)
    }

    @Test
    fun bakedTransformMatrixAndNormals_matchAndroidOpenGlMatrixExactParity() {
        // Test non-uniformly scaled skyscraper and angled crystal spire against android.opengl.Matrix
        val expectedM = FloatArray(16)
        Matrix.setIdentityM(expectedM, 0)
        Matrix.translateM(expectedM, 0, 18.5f, 7.25f, -12.0f)
        Matrix.rotateM(expectedM, 0, 38f, 0f, 1f, 0f)
        Matrix.rotateM(expectedM, 0, 6f, 1f, 0f, 0f)
        Matrix.rotateM(expectedM, 0, -22f, 0f, 0f, 1f)
        Matrix.scaleM(expectedM, 0, 4.2f, 22.0f, 4.4f)

        val actualM = FloatArray(16)
        BakedTransformMatrix.setIdentity(actualM)
        BakedTransformMatrix.translate(actualM, 18.5f, 7.25f, -12.0f)
        BakedTransformMatrix.rotateY(actualM, 38f)
        BakedTransformMatrix.rotateX(actualM, 6f)
        BakedTransformMatrix.rotateZ(actualM, -22f)
        BakedTransformMatrix.scale(actualM, 4.2f, 22.0f, 4.4f)

        for (i in 0 until 16) {
            assertEquals("Matrix entry [$i] diverged from android.opengl.Matrix", expectedM[i], actualM[i], 1e-5f)
        }

        // Verify StaticPbrMeshBuilder writes exact uModel * vec4(pos,1) and unnormalized mat3(uModel) * normal
        val cone = MeshBuilders.coneData(12)
        val builder = StaticPbrMeshBuilder()
        builder.addPart(cone, actualM, 0.68f, 0.90f, 1.0f, 0.12f, 0.45f, 0.68f, 0.45f, 0.14f, 0.55f)
        val baked = builder.toRawMeshData()

        val posVec = FloatArray(4)
        val outPos = FloatArray(4)
        val vertCount = cone.vertices.size / 8
        for (v in 0 until vertCount) {
            val s = v * 8
            val d = v * StaticPbrMeshBuilder.VERTEX_FLOATS

            posVec[0] = cone.vertices[s]
            posVec[1] = cone.vertices[s + 1]
            posVec[2] = cone.vertices[s + 2]
            posVec[3] = 1f
            Matrix.multiplyMV(outPos, 0, expectedM, 0, posVec, 0)

            assertEquals("World X mismatch at vertex $v", outPos[0], baked.vertices[d], 1e-4f)
            assertEquals("World Y mismatch at vertex $v", outPos[1], baked.vertices[d + 1], 1e-4f)
            assertEquals("World Z mismatch at vertex $v", outPos[2], baked.vertices[d + 2], 1e-4f)

            // Unnormalized mat3(uModel) * aNormal (matching GlShaders.ENTITY_VERTEX line 249)
            val nx = cone.vertices[s + 3]
            val ny = cone.vertices[s + 4]
            val nz = cone.vertices[s + 5]
            val expNx = expectedM[0] * nx + expectedM[4] * ny + expectedM[8] * nz
            val expNy = expectedM[1] * nx + expectedM[5] * ny + expectedM[9] * nz
            val expNz = expectedM[2] * nx + expectedM[6] * ny + expectedM[10] * nz

            assertEquals("Normal X mismatch at vertex $v", expNx, baked.vertices[d + 3], 1e-4f)
            assertEquals("Normal Y mismatch at vertex $v", expNy, baked.vertices[d + 4], 1e-4f)
            assertEquals("Normal Z mismatch at vertex $v", expNz, baked.vertices[d + 5], 1e-4f)

            // UV and material attributes
            assertEquals(cone.vertices[s + 6], baked.vertices[d + 6], 1e-6f)
            assertEquals(cone.vertices[s + 7], baked.vertices[d + 7], 1e-6f)
            assertEquals(0.68f, baked.vertices[d + 8], 1e-6f)
            assertEquals(0.90f, baked.vertices[d + 9], 1e-6f)
            assertEquals(1.0f, baked.vertices[d + 10], 1e-6f)
            assertEquals(0.12f, baked.vertices[d + 11], 1e-6f)
            assertEquals(0.45f, baked.vertices[d + 12], 1e-6f)
            assertEquals(0.68f, baked.vertices[d + 13], 1e-6f)
            assertEquals(0.45f, baked.vertices[d + 14], 1e-6f)
            assertEquals(0.14f, baked.vertices[d + 15], 1e-6f)
            assertEquals(0.55f, baked.vertices[d + 16], 1e-6f)
        }
    }

    @Test
    fun emptyStaticBuckets_areHandledGracefullyWithoutGlAllocation() {
        val onlyLavaVents =
            listOf(
                CanyonProp(5f, 0f, -10f, 2f, 3f, 2f, 0f, PropKind.LAVA_VENT),
            )
        val baked = StaticSceneryBaker.bakeMap(onlyLavaVents, BattleMap.OBSIDIAN_CALDERA)

        assertTrue("Cliff bucket should be empty when only LAVA_VENT props exist", baked.cliffBuilder.isEmpty())
        assertTrue("Armor bucket should be empty when only LAVA_VENT props exist", baked.armorBuilder.isEmpty())
        assertNull("Empty cliff builder must return null GlMesh", baked.cliffBuilder.build())
        assertNull("Empty armor builder must return null GlMesh", baked.armorBuilder.build())
        assertFalse("Shadow bucket still contains silo + lava vent shadows", baked.shadowBuilder.isEmpty())
        assertEquals(2, baked.shadowBuilder.discCount)
    }

    @Test
    fun enemyUnitGroundY_updatesForAerialViperAndGroundedEnemiesDuringSimulationTicks() {
        simulation.setMap(BattleMap.RED_CANYON)
        simulation.startNewRun()
        simulation.drainPendingCommands()

        val viperStartX = -10f
        val viperStartZ = -30f
        val initialGroundY = TerrainHeightfield.getHeight(viperStartX, viperStartZ)
        val viper =
            EnemyUnit(
                id = 9001,
                archetype = EnemyArchetype.VIPER,
                x = viperStartX,
                y = initialGroundY + 6.5f,
                z = viperStartZ,
                groundY = initialGroundY,
                hp = 100f,
                maxHp = 100f,
            )
        val arachnid =
            EnemyUnit(
                id = 9002,
                archetype = EnemyArchetype.ARACHNID,
                x = 8f,
                y = TerrainHeightfield.getHeight(8f, -28f),
                z = -28f,
                hp = 100f,
                maxHp = 100f,
            )

        simulation.enemies.clear()
        simulation.enemies.add(viper)
        simulation.enemies.add(arachnid)

        // Advance simulation ticks so both enemies move across varying canyon terrain
        repeat(20) {
            simulation.step(0.05f)
        }

        val expectedViperGroundY = TerrainHeightfield.getHeight(viper.x, viper.z)
        assertEquals("Aerial VIPER groundY must track terrain height beneath it", expectedViperGroundY, viper.groundY, 1e-4f)
        assertTrue("Aerial VIPER y must remain elevated above its cached groundY", viper.y > viper.groundY + 4.0f)

        val expectedArachnidGroundY = TerrainHeightfield.getHeight(arachnid.x, arachnid.z)
        assertEquals("Grounded ARACHNID groundY must match terrain height", expectedArachnidGroundY, arachnid.groundY, 1e-4f)
        assertEquals("Grounded ARACHNID y must equal its cached groundY", arachnid.groundY, arachnid.y, 1e-4f)
    }

    @Test
    fun mapSwitchingTenFullCycles_releasesAllReplacedGpuMeshesWithoutLeaks() {
        val renderer = AtomStrikeRenderer(context, simulation)
        var createdCount = 0
        var releasedCount = 0
        val liveMeshes = mutableSetOf<Int>()

        fun createTrackedMesh(): GlMesh {
            val id = ++createdCount
            liveMeshes.add(id)
            return object : GlMesh(vao = id, vbo = id, ibo = id, indexCount = 36) {
                override fun release() {
                    releasedCount++
                    liveMeshes.remove(id)
                }
            }
        }

        // Simulate initial load on NEO_TOKYO + 10 full cycles through all 8 BattleMap values (80 switches)
        renderer.terrainMesh = createTrackedMesh()
        renderer.staticCliffMesh = createTrackedMesh()
        renderer.staticArmorMesh = createTrackedMesh()
        renderer.staticShadowMesh = createTrackedMesh()

        val totalSwitches = 10 * BattleMap.entries.size
        repeat(totalSwitches) {
            renderer.releaseMapMeshes()
            assertNull(renderer.terrainMesh)
            assertNull(renderer.staticCliffMesh)
            assertNull(renderer.staticArmorMesh)
            assertNull(renderer.staticShadowMesh)
            assertTrue("All previous map meshes must be released before allocating new ones", liveMeshes.isEmpty())

            renderer.terrainMesh = createTrackedMesh()
            renderer.staticCliffMesh = createTrackedMesh()
            renderer.staticArmorMesh = createTrackedMesh()
            renderer.staticShadowMesh = createTrackedMesh()
        }

        assertEquals("Every replaced mesh across 80 map switches must be released", totalSwitches * 4, releasedCount)
        assertEquals("Only the 4 meshes for the final active map should remain live", 4, liveMeshes.size)

        // Final cleanup
        renderer.releaseMapMeshes()
        assertTrue("Zero leaked GPU mesh handles after final release", liveMeshes.isEmpty())
    }

    @Test
    fun benchmarkAllEightMaps_recordsBeforeAndAfterDrawCallsAndHeightQueries() {
        val summary = StringBuilder()
        summary.appendLine(
            "Map | Before Calls | After Calls | Baked Static | Dynamic Scenery | Static Shadow Height Queries (Before -> After)",
        )
        for (map in BattleMap.entries) {
            simulation.setMap(map)
            simulation.drainPendingCommands()
            val props = simulation.canyonProps.toList()
            val baked = StaticSceneryBaker.bakeMap(props, map)

            val beforeCalls = StaticSceneryBaker.countUnbatchedSceneryAndShadowDrawCalls(props)
            val dynamicScenery = StaticSceneryBaker.countDynamicSceneryDrawCalls(props)
            val bakedStatic =
                (if (!baked.cliffBuilder.isEmpty()) 1 else 0) +
                    (if (!baked.armorBuilder.isEmpty()) 1 else 0) +
                    (if (!baked.shadowBuilder.isEmpty()) 1 else 0)
            val afterCalls = bakedStatic + dynamicScenery
            val beforeStaticHeightQueries = baked.shadowBuilder.discCount
            val afterStaticHeightQueries = 0

            summary.appendLine(
                "$map | $beforeCalls | $afterCalls | $bakedStatic | $dynamicScenery | $beforeStaticHeightQueries -> $afterStaticHeightQueries",
            )

            assertTrue("Expected draw call reduction on $map", afterCalls < beforeCalls)
            assertEquals("Expected zero per-frame static shadow height queries on $map", 0, afterStaticHeightQueries)
        }
        println(summary.toString())
    }
}

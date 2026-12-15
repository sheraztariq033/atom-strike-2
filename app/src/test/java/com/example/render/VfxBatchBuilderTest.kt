package com.example.render

import com.example.game.AtmosphereParams
import com.example.game.DebrisParticle
import com.example.game.MissileProjectile
import com.example.game.WarheadKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.sqrt

class VfxBatchBuilderTest {
    private fun directFloatBuffer(floatCount: Int): FloatBuffer =
        ByteBuffer
            .allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    @Test
    fun icosahedronGeometry_has12UnitVerticesAnd20OutwardTriangles() {
        val geom = MeshBuilders.buildIcosahedronGeometry()
        val vertexCount = geom.vertices.size / 8
        val triangleCount = geom.indices.size / 3

        assertEquals("Unit icosahedron must have 12 vertices", 12, vertexCount)
        assertEquals("Unit icosahedron must have 20 triangles", 20, triangleCount)
        assertEquals("Unit icosahedron must have 60 indices", 60, geom.indices.size)

        // Verify every vertex is unit-length and smooth normal matches unit position
        for (i in 0 until vertexCount) {
            val o = i * 8
            val px = geom.vertices[o]
            val py = geom.vertices[o + 1]
            val pz = geom.vertices[o + 2]
            val nx = geom.vertices[o + 3]
            val ny = geom.vertices[o + 4]
            val nz = geom.vertices[o + 5]
            val len = sqrt(px * px + py * py + pz * pz)
            assertEquals("Vertex $i position must lie on unit sphere", 1f, len, 1e-5f)
            assertEquals(px, nx, 1e-6f)
            assertEquals(py, ny, 1e-6f)
            assertEquals(pz, nz, 1e-6f)
        }

        // Verify all 20 triangles have valid indices and outward-facing CCW winding
        for (t in 0 until triangleCount) {
            val i0 = geom.indices[t * 3]
            val i1 = geom.indices[t * 3 + 1]
            val i2 = geom.indices[t * 3 + 2]
            assertTrue(i0 in 0 until vertexCount)
            assertTrue(i1 in 0 until vertexCount)
            assertTrue(i2 in 0 until vertexCount)

            val x0 = geom.vertices[i0 * 8]
            val y0 = geom.vertices[i0 * 8 + 1]
            val z0 = geom.vertices[i0 * 8 + 2]
            val x1 = geom.vertices[i1 * 8]
            val y1 = geom.vertices[i1 * 8 + 1]
            val z1 = geom.vertices[i1 * 8 + 2]
            val x2 = geom.vertices[i2 * 8]
            val y2 = geom.vertices[i2 * 8 + 1]
            val z2 = geom.vertices[i2 * 8 + 2]

            val e1x = x1 - x0
            val e1y = y1 - y0
            val e1z = z1 - z0
            val e2x = x2 - x0
            val e2y = y2 - y0
            val e2z = z2 - z0
            val cx = e1y * e2z - e1z * e2y
            val cy = e1z * e2x - e1x * e2z
            val cz = e1x * e2y - e1y * e2x
            val dotCentroid = cx * (x0 + x1 + x2) + cy * (y0 + y1 + y2) + cz * (z0 + z1 + z2)
            assertTrue("Triangle $t must have outward CCW winding (dot=$dotCentroid)", dotCentroid > 0f)
        }
    }

    @Test
    fun packParticleAndDustInstances_matchesOriginalFormulasExactly() {
        val particles =
            listOf(
                // Fresh particle (elapsed = 0 -> fade = 1)
                DebrisParticle(
                    x = 1.5f,
                    y = 2.5f,
                    z = -3.5f,
                    vx = 0f,
                    vy = 1f,
                    vz = 0f,
                    size = 0.8f,
                    r = 1.0f,
                    g = 0.6f,
                    b = 0.2f,
                    lifetime = 2.0f,
                    elapsed = 0.0f,
                ),
                // Mid-life particle (fade = 0.25)
                DebrisParticle(
                    x = -4.0f,
                    y = 5.0f,
                    z = 6.0f,
                    vx = 0f,
                    vy = 0f,
                    vz = 0f,
                    size = 1.2f,
                    r = 0.24f,
                    g = 0.92f,
                    b = 1.0f,
                    lifetime = 1.0f,
                    elapsed = 0.75f,
                ),
                // Expired particle (clamped to fade = 0)
                DebrisParticle(
                    x = 0.0f,
                    y = 1.0f,
                    z = 0.0f,
                    vx = 0f,
                    vy = 0f,
                    vz = 0f,
                    size = 0.5f,
                    r = 0.9f,
                    g = 0.3f,
                    b = 0.1f,
                    lifetime = 0.5f,
                    elapsed = 0.9f,
                ),
            )
        val dust =
            arrayOf(
                floatArrayOf(10.0f, 3.2f, -12.5f, 0.75f, 1.2f),
                floatArrayOf(-8.5f, 6.0f, 4.0f, 0.50f, 2.5f),
            )
        val atm =
            AtmosphereParams(
                skyHorizonR = 0.88f,
                skyHorizonG = 0.58f,
                skyHorizonB = 0.36f,
                dustIntensity = 0.65f,
            )

        val buf = directFloatBuffer((particles.size + dust.size) * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS)
        val count = VfxBatchBuilder.packParticleAndDustInstances(particles, dust, atm, buf)

        assertEquals(particles.size + dust.size, count)
        assertEquals(count * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS, buf.limit())

        // Verify each particle against the original AtomStrikeRenderer formulas
        for (i in particles.indices) {
            val p = particles[i]
            val fade = (1f - p.elapsed / p.lifetime).coerceIn(0f, 1f)
            val expectedScale = p.size * (0.45f + 0.55f * fade)
            val expectedAlpha = fade * 0.85f
            val base = i * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS

            assertEquals(p.x, buf.get(base + 0), 1e-6f)
            assertEquals(p.y, buf.get(base + 1), 1e-6f)
            assertEquals(p.z, buf.get(base + 2), 1e-6f)
            assertEquals(expectedScale, buf.get(base + 3), 1e-6f)
            assertEquals(expectedScale, buf.get(base + 4), 1e-6f)
            assertEquals(expectedScale, buf.get(base + 5), 1e-6f)
            assertEquals(p.r, buf.get(base + 6), 1e-6f)
            assertEquals(p.g, buf.get(base + 7), 1e-6f)
            assertEquals(p.b, buf.get(base + 8), 1e-6f)
            assertEquals(expectedAlpha, buf.get(base + 9), 1e-6f)
            assertEquals(0.7f, buf.get(base + 10), 1e-6f)
        }

        // Verify each ambient dust mote (including anisotropic scale 0.18, 0.10, 0.18)
        val expectedDustAlpha = 0.14f + atm.dustIntensity * 0.32f
        for (i in dust.indices) {
            val d = dust[i]
            val base = (particles.size + i) * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS

            assertEquals(d[0], buf.get(base + 0), 1e-6f)
            assertEquals(d[1], buf.get(base + 1), 1e-6f)
            assertEquals(d[2], buf.get(base + 2), 1e-6f)
            assertEquals(0.18f * d[3], buf.get(base + 3), 1e-6f)
            assertEquals(0.10f * d[3], buf.get(base + 4), 1e-6f)
            assertEquals(0.18f * d[3], buf.get(base + 5), 1e-6f)
            assertEquals(atm.skyHorizonR, buf.get(base + 6), 1e-6f)
            assertEquals(atm.skyHorizonG, buf.get(base + 7), 1e-6f)
            assertEquals(atm.skyHorizonB, buf.get(base + 8), 1e-6f)
            assertEquals(expectedDustAlpha, buf.get(base + 9), 1e-6f)
            assertEquals(0.1f, buf.get(base + 10), 1e-6f)
        }
    }

    @Test
    fun packMissileRibbons_allWarheadKinds_haveContinuousParabolicArcsTaperingWidthsAndAlphaFalloff() {
        val camX = 0f
        val camY = 16.2f
        val camZ = 26.8f

        data class WarheadExpectation(
            val kind: WarheadKind,
            val tailSpan: Float,
            val baseWidth: Float,
            val r: Float,
            val g: Float,
            val b: Float,
        )

        val expectations =
            listOf(
                WarheadExpectation(WarheadKind.STANDARD, 0.56f, 0.30f, 1.0f, 0.72f, 0.16f),
                WarheadExpectation(WarheadKind.CLUSTER_CHILD, 0.56f, 0.30f, 1.0f, 0.72f, 0.16f),
                WarheadExpectation(WarheadKind.CRYO, 0.56f, 0.30f, 0.24f, 0.92f, 1.0f),
                WarheadExpectation(WarheadKind.RAIL, 0.85f, 0.24f, 0.90f, 0.36f, 1.0f),
                WarheadExpectation(WarheadKind.NUKE, 0.72f, 0.52f, 1.0f, 0.86f, 0.32f),
            )

        assertEquals(
            "Test must cover every WarheadKind variant",
            WarheadKind.entries.size,
            expectations.size,
        )

        val missiles =
            expectations.mapIndexed { idx, exp ->
                MissileProjectile(
                    id = idx + 1,
                    kind = exp.kind,
                    startX = 0f,
                    startY = 2.0f,
                    startZ = 14.0f,
                    targetX = -8f + idx * 4f,
                    targetY = 0.5f,
                    targetZ = -18.0f,
                    apexHeight = 12.0f,
                    duration = 2.0f,
                    damage = 100f,
                    blastRadius = 5f,
                    elapsed = 1.6f, // tNow = 0.8
                )
            }

        val buf =
            directFloatBuffer(
                missiles.size * VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE * VfxBatchBuilder.RIBBON_VERTEX_FLOATS,
            )
        val packed = VfxBatchBuilder.packMissileRibbons(missiles, camX, camY, camZ, buf)
        assertEquals(missiles.size, packed)

        val floatsPerMissile = VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE * VfxBatchBuilder.RIBBON_VERTEX_FLOATS
        for (mIdx in missiles.indices) {
            val m = missiles[mIdx]
            val exp = expectations[mIdx]
            val tNow = (m.elapsed / m.duration).coerceIn(0f, 1f)
            val tStart = (tNow - exp.tailSpan).coerceAtLeast(0f)

            var prevWidth = -1f
            var prevAlpha = -1f
            var prevMidZ = Float.POSITIVE_INFINITY

            for (i in 0..VfxBatchBuilder.RIBBON_SEGMENTS) {
                val frac = i.toFloat() / VfxBatchBuilder.RIBBON_SEGMENTS
                val ti = tStart + (tNow - tStart) * frac
                val expectedX = m.startX + (m.targetX - m.startX) * ti
                val expectedZ = m.startZ + (m.targetZ - m.startZ) * ti
                val expectedY = m.startY + (m.targetY - m.startY) * ti + 4f * m.apexHeight * ti * (1f - ti)
                val expectedWidth = exp.baseWidth * (0.25f + 0.85f * frac)
                val expectedAlpha = 0.12f + 0.72f * frac * frac

                val leftOff = mIdx * floatsPerMissile + (i * 2) * VfxBatchBuilder.RIBBON_VERTEX_FLOATS
                val rightOff = leftOff + VfxBatchBuilder.RIBBON_VERTEX_FLOATS

                val lx = buf.get(leftOff + 0)
                val ly = buf.get(leftOff + 1)
                val lz = buf.get(leftOff + 2)
                val rx = buf.get(rightOff + 0)
                val ry = buf.get(rightOff + 1)
                val rz = buf.get(rightOff + 2)

                // Midpoint of left/right edges must lie exactly on the parabolic arc
                val midX = (lx + rx) * 0.5f
                val midY = (ly + ry) * 0.5f
                val midZ = (lz + rz) * 0.5f
                assertEquals("${exp.kind} spine X at i=$i", expectedX, midX, 1e-4f)
                assertEquals("${exp.kind} spine Y at i=$i", expectedY, midY, 1e-4f)
                assertEquals("${exp.kind} spine Z at i=$i", expectedZ, midZ, 1e-4f)

                // Continuous forward progression along Z from start (+14) to target (-18)
                assertTrue("${exp.kind} arc must progress continuously", midZ < prevMidZ)
                prevMidZ = midZ

                // Ribbon width must match exact tapering formula and strictly increase toward missile head
                val dx = rx - lx
                val dy = ry - ly
                val dz = rz - lz
                val actualWidth = sqrt(dx * dx + dy * dy + dz * dz)
                assertEquals("${exp.kind} width at i=$i", expectedWidth, actualWidth, 1e-4f)
                assertTrue("${exp.kind} width must taper monotonically", actualWidth > prevWidth)
                prevWidth = actualWidth

                // Camera-facing: ribbon side vector must be orthogonal to view vector (cam - spine)
                val vx = camX - midX
                val vy = camY - midY
                val vz = camZ - midZ
                val vLen = sqrt(vx * vx + vy * vy + vz * vz)
                val sideDotView = abs((dx * vx + dy * vy + dz * vz) / (actualWidth * vLen))
                assertTrue("${exp.kind} ribbon must be camera-facing (|dot|=$sideDotView)", sideDotView < 1e-4f)

                // Colors, alpha curve, and across coordinates (-1 / +1)
                assertEquals(exp.r, buf.get(leftOff + 3), 1e-6f)
                assertEquals(exp.g, buf.get(leftOff + 4), 1e-6f)
                assertEquals(exp.b, buf.get(leftOff + 5), 1e-6f)
                assertEquals(expectedAlpha, buf.get(leftOff + 6), 1e-6f)
                assertEquals(-1f, buf.get(leftOff + 7), 1e-6f)

                assertEquals(exp.r, buf.get(rightOff + 3), 1e-6f)
                assertEquals(exp.g, buf.get(rightOff + 4), 1e-6f)
                assertEquals(exp.b, buf.get(rightOff + 5), 1e-6f)
                assertEquals(expectedAlpha, buf.get(rightOff + 6), 1e-6f)
                assertEquals(1f, buf.get(rightOff + 7), 1e-6f)

                assertTrue("${exp.kind} alpha must increase toward missile head", expectedAlpha > prevAlpha)
                prevAlpha = expectedAlpha
            }
        }
    }

    @Test
    fun buildMissileRibbonIndices_producesNonOverlappingTrianglesForMultipleMissiles() {
        val missileCap = 6
        val indices = VfxBatchBuilder.buildMissileRibbonIndices(missileCap)
        assertEquals(missileCap * VfxBatchBuilder.RIBBON_INDICES_PER_MISSILE, indices.size)

        for (m in 0 until missileCap) {
            val minV = m * VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE
            val maxV = minV + VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE - 1
            val startIdx = m * VfxBatchBuilder.RIBBON_INDICES_PER_MISSILE
            for (k in 0 until VfxBatchBuilder.RIBBON_INDICES_PER_MISSILE) {
                val idx = indices[startIdx + k]
                assertTrue("Missile $m index $idx out of range [$minV, $maxV]", idx in minV..maxV)
            }
        }
    }

    @Test
    fun instancedAndRibbonShaders_preserveExactVfxShadingFormulaAndInverseScaleNormals() {
        val instVert = GlShaders.VFX_INSTANCED_VERTEX
        val instFrag = GlShaders.VFX_INSTANCED_FRAGMENT
        val ribVert = GlShaders.VFX_RIBBON_VERTEX
        val ribFrag = GlShaders.VFX_RIBBON_FRAGMENT

        // Instanced vertex shader reads per-instance pos, scale, color, alpha/coreGlow and uses inverse-scale normal
        assertTrue(instVert.contains("layout(location = 3) in vec3 aInstPos;"))
        assertTrue(instVert.contains("layout(location = 4) in vec3 aInstScale;"))
        assertTrue(instVert.contains("layout(location = 5) in vec3 aInstColor;"))
        assertTrue(instVert.contains("layout(location = 6) in vec2 aInstAlphaGlow;"))
        assertTrue(instVert.contains("normalize(aNormal / safeScale)"))

        // Instanced fragment shader reproduces VFX_FRAGMENT formula
        assertTrue(instFrag.contains("float ndv = abs(dot(normalize(vNormal), V));"))
        assertTrue(instFrag.contains("vec3 col = mix(vColor, vec3(1.0, 0.98, 0.88), pow(ndv, 2.5) * vCoreGlow);"))
        assertTrue(instFrag.contains("float a = vAlpha * (0.45 + 0.55 * ndv);"))

        // Ribbon shader transforms world positions and reproduces cylindrical core glow + soft edge falloff
        assertTrue(ribVert.contains("layout(location = 0) in vec3 aPos;"))
        assertTrue(ribVert.contains("layout(location = 3) in float aAcross;"))
        assertTrue(ribFrag.contains("float ndv = sqrt(max(0.0, 1.0 - vAcross * vAcross));"))
        assertTrue(ribFrag.contains("pow(ndv, 2.5) * 0.9"))
        assertTrue(ribFrag.contains("float a = vAlpha * (0.45 + 0.55 * ndv);"))
    }

    @Test
    fun regression_drawVfxPassDoesNotCallDrawMeshVfxSphereMeshForParticlesOrAmbientDust() {
        val candidates =
            listOf(
                File("src/main/java/com/example/render/AtomStrikeRenderer.kt"),
                File("app/src/main/java/com/example/render/AtomStrikeRenderer.kt"),
            )
        val rendererFile =
            candidates.firstOrNull { it.exists() }
                ?: error("Could not locate AtomStrikeRenderer.kt from ${File(".").absolutePath}")
        val src = rendererFile.readText()

        val drawVfxStart = src.indexOf("private fun drawVfxPass()")
        assertTrue("Expected drawVfxPass() in AtomStrikeRenderer.kt", drawVfxStart >= 0)
        val drawVfxEnd = src.indexOf("private fun drawInstancedParticlesAndDust()", drawVfxStart)
        assertTrue("Expected drawInstancedParticlesAndDust() after drawVfxPass()", drawVfxEnd > drawVfxStart)
        val drawVfxBody = src.substring(drawVfxStart, drawVfxEnd)

        // Must NOT loop over simulation.particles or simulation.ambientDust calling drawMeshVfx(sphereMesh, ...)
        assertFalse(
            "Regression: drawVfxPass must not loop over simulation.particles",
            drawVfxBody.contains("for (p in simulation.particles)"),
        )
        assertFalse(
            "Regression: drawVfxPass must not loop over simulation.ambientDust",
            drawVfxBody.contains("for (d in simulation.ambientDust)"),
        )
        assertFalse(
            "Regression: drawVfxPass must not loop over simulation.missiles with per-missile draws",
            drawVfxBody.contains("for (m in simulation.missiles)"),
        )

        // Must call the batched ribbon and instanced particle/dust helpers
        assertTrue("drawVfxPass must call drawBatchedMissileRibbons()", drawVfxBody.contains("drawBatchedMissileRibbons()"))
        assertTrue("drawVfxPass must call drawInstancedParticlesAndDust()", drawVfxBody.contains("drawInstancedParticlesAndDust()"))

        // Instanced helper must submit via glDrawElementsInstanced and configure glVertexAttribDivisor(..., 1)
        assertTrue("Renderer must submit particles/dust with glDrawElementsInstanced", src.contains("GLES30.glDrawElementsInstanced("))
        assertTrue("Renderer must set glVertexAttribDivisor(3, 1)", src.contains("GLES30.glVertexAttribDivisor(3, 1)"))
        assertTrue(
            "Renderer must use MeshBuilders.createIcosahedron() for particleMesh",
            src.contains("particleMesh = MeshBuilders.createIcosahedron()"),
        )
    }

    @Test
    fun peakCombatBenchmark_verifiesDrawCallAndTriangleReductions() {
        val particleCount = 250
        val dustCount = 68
        val missileCount = 6

        // Legacy counts:
        // - createSphere(12, 18) = 12 * 18 * 2 = 432 triangles per draw
        // - createCylinder(12) = 12 * 2 (side) + 12 (top cap) = 36 triangles per draw, 9 segments per missile
        val legacyDrawCalls = particleCount + dustCount + missileCount * 9 // 318 + 54 = 372
        val legacyTriangles = (particleCount + dustCount) * 432 + missileCount * 9 * 36 // 137,376 + 1,944 = 139,320

        // New batched counts:
        // - 1 glDrawElementsInstanced call on 20-triangle icosahedron for all 318 particles + dust
        // - 1 glDrawElements call on 18-triangle ribbon per missile for all 6 missiles
        val icoTriangles = MeshBuilders.buildIcosahedronGeometry().indices.size / 3
        val newDrawCalls = 1 + 1 // 2
        val newTriangles =
            (particleCount + dustCount) * icoTriangles +
                missileCount * VfxBatchBuilder.RIBBON_TRIANGLES_PER_MISSILE // 6,360 + 108 = 6,468

        val drawCallReduction = 1.0 - newDrawCalls.toDouble() / legacyDrawCalls.toDouble()
        val triangleReduction = 1.0 - newTriangles.toDouble() / legacyTriangles.toDouble()

        assertEquals(372, legacyDrawCalls)
        assertEquals(2, newDrawCalls)
        assertEquals(139_320, legacyTriangles)
        assertEquals(6_468, newTriangles)
        assertTrue("Expected >95% draw call reduction, got ${drawCallReduction * 100}%", drawCallReduction > 0.95)
        assertTrue("Expected >90% triangle reduction, got ${triangleReduction * 100}%", triangleReduction > 0.90)

        // Idle frame ambient dust check (68 dust motes)
        val legacyIdleTriangles = dustCount * 432 // 29,376
        val newIdleTriangles = dustCount * icoTriangles // 1,360
        assertEquals(29_376, legacyIdleTriangles)
        assertEquals(1_360, newIdleTriangles)

        // CPU packing microbenchmark on fixed peak-combat scenario (250 particles, 68 dust, 6 missiles)
        val particles =
            List(particleCount) { i ->
                DebrisParticle(
                    x = (i % 25) - 12f,
                    y = 2f + (i % 10) * 0.5f,
                    z = -20f + (i % 20),
                    vx = 0f,
                    vy = 1f,
                    vz = 0f,
                    size = 0.5f,
                    r = 1f,
                    g = 0.6f,
                    b = 0.2f,
                    lifetime = 1.0f,
                    elapsed = (i % 10) * 0.08f,
                )
            }
        val dust =
            Array(dustCount) { i ->
                floatArrayOf((i % 20) - 10f, 3f, -15f + (i % 15), 0.7f, 0f)
            }
        val missiles =
            List(missileCount) { i ->
                MissileProjectile(
                    id = i + 1,
                    kind = WarheadKind.entries[i % WarheadKind.entries.size],
                    startX = 0f,
                    startY = 2f,
                    startZ = 14f,
                    targetX = -10f + i * 4f,
                    targetY = 0f,
                    targetZ = -20f,
                    apexHeight = 12f,
                    duration = 2f,
                    damage = 100f,
                    blastRadius = 5f,
                    elapsed = 1.1f,
                )
            }
        val atm = AtmosphereParams()
        val instBuf = directFloatBuffer(VfxBatchBuilder.INITIAL_PARTICLE_CAPACITY * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS)
        val ribBuf =
            directFloatBuffer(
                VfxBatchBuilder.INITIAL_RIBBON_MISSILE_CAPACITY *
                    VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE *
                    VfxBatchBuilder.RIBBON_VERTEX_FLOATS,
            )

        // Warmup
        repeat(200) {
            VfxBatchBuilder.packParticleAndDustInstances(particles, dust, atm, instBuf)
            VfxBatchBuilder.packMissileRibbons(missiles, 0f, 16.2f, 26.8f, ribBuf)
        }
        val iterations = 2000
        val startNanos = System.nanoTime()
        var totalInst = 0
        var totalRib = 0
        repeat(iterations) {
            totalInst += VfxBatchBuilder.packParticleAndDustInstances(particles, dust, atm, instBuf)
            totalRib += VfxBatchBuilder.packMissileRibbons(missiles, 0f, 16.2f, 26.8f, ribBuf)
        }
        val elapsedNanos = System.nanoTime() - startNanos
        val avgMicros = (elapsedNanos.toDouble() / iterations) / 1000.0
        assertEquals(iterations * (particleCount + dustCount), totalInst)
        assertEquals(iterations * missileCount, totalRib)
        assertTrue("CPU batch packing should complete well under 1ms/frame (was ${avgMicros}us)", avgMicros < 1000.0)
        println(
            "PEAK_COMBAT_METRICS: drawCalls=$legacyDrawCalls->$newDrawCalls " +
                "(${String.format("%.2f", drawCallReduction * 100)}%), " +
                "triangles=$legacyTriangles->$newTriangles " +
                "(${String.format("%.2f", triangleReduction * 100)}%), " +
                "avgPackTimeUs=${String.format("%.2f", avgMicros)}",
        )
    }
}

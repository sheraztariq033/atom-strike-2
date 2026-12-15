package com.example.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class GlShadersTest {
    @Test
    fun terrainFragment_guardsCliffFetchAndUsesExplicitGradients() {
        val src = GlShaders.TERRAIN_FRAGMENT

        val ddxIdx = src.indexOf("dFdx(cliffUv)")
        val ddyIdx = src.indexOf("dFdy(cliffUv)")
        val branchIdx = src.indexOf("if (cliffFactor > 0.001)")
        val cliffSampleIdx = src.indexOf("textureGrad(uCliffTex, cliffUv, cliffDdx, cliffDdy)")
        val strataIdx = src.indexOf("strataTint")

        assertTrue("Expected dFdx(cliffUv) in TERRAIN_FRAGMENT", ddxIdx >= 0)
        assertTrue("Expected dFdy(cliffUv) in TERRAIN_FRAGMENT", ddyIdx >= 0)
        assertTrue("Expected cliffFactor branch guard in TERRAIN_FRAGMENT", branchIdx >= 0)
        assertTrue("Expected textureGrad(uCliffTex, ...) in TERRAIN_FRAGMENT", cliffSampleIdx > branchIdx)
        assertTrue("Expected strataTint inside cliffFactor branch", strataIdx > branchIdx)
        assertTrue("dFdx(cliffUv) must be computed before non-uniform cliffFactor branch", ddxIdx < branchIdx)
        assertTrue("dFdy(cliffUv) must be computed before non-uniform cliffFactor branch", ddyIdx < branchIdx)
        assertFalse("uCliffTex should not be sampled with implicit texture()", src.contains("texture(uCliffTex"))
    }

    @Test
    fun entityFragment_guardsArmorTextureFetchOnUniformTexMix() {
        val src = GlShaders.ENTITY_FRAGMENT

        val initIdx = src.indexOf("vec3 baseColor = uAlbedo;")
        val branchIdx = src.indexOf("if (uTexMix > 0.001)")
        val sampleIdx = src.indexOf("texture(uArmorTex, vUv * 1.4)")

        assertTrue("Expected baseColor initialized to uAlbedo", initIdx >= 0)
        assertTrue("Expected uTexMix uniform branch guard", branchIdx > initIdx)
        assertTrue("Expected uArmorTex fetch inside uTexMix guard", sampleIdx > branchIdx)
    }

    @Test
    fun terrainAndEntityFragments_useSquaredDistanceChecksInLoops() {
        val terrain = GlShaders.TERRAIN_FRAGMENT
        val entity = GlShaders.ENTITY_FRAGMENT

        // Crater loop in TERRAIN_FRAGMENT
        val craterLoop =
            terrain.substring(
                terrain.indexOf("for (int i = 0; i < 14; i++)"),
                terrain.indexOf("albedo *= (1.0 - scorch * 0.78);"),
            )
        assertTrue("Crater loop should compute squared distance via dot()", craterLoop.contains("dot(diff, diff)"))
        assertTrue("Crater loop should use strict dSq < rSq check", craterLoop.contains("if (dSq < rSq)"))
        assertTrue(
            "Crater loop should compute sqrt(dSq) inside bounds check",
            craterLoop.indexOf("sqrt(dSq)") > craterLoop.indexOf("if (dSq < rSq)"),
        )
        assertFalse("Crater loop should not call length()", craterLoop.contains("length("))

        // Point-light loop in TERRAIN_FRAGMENT
        val terrainLightLoop =
            terrain.substring(
                terrain.indexOf("for (int i = 0; i < 8; i++)"),
                terrain.indexOf("color += craterEmissive;"),
            )
        assertTrue("Terrain light loop should compute squared distance via dot()", terrainLightLoop.contains("dot(toL, toL)"))
        assertTrue("Terrain light loop should use strict dSq < rSq check", terrainLightLoop.contains("if (dSq < rSq)"))
        assertTrue(
            "Terrain light loop should compute sqrt(dSq) inside bounds check",
            terrainLightLoop.indexOf("sqrt(dSq)") > terrainLightLoop.indexOf("if (dSq < rSq)"),
        )
        assertTrue("Terrain light loop should preserve max(dist, 0.001)", terrainLightLoop.contains("max(dist, 0.001)"))
        assertTrue("Terrain light loop should preserve wrap lighting", terrainLightLoop.contains("max(dot(N, lDir), 0.08)"))
        assertFalse("Terrain light loop should not call length()", terrainLightLoop.contains("length("))

        // Point-light loop in ENTITY_FRAGMENT
        val entityLightLoop =
            entity.substring(
                entity.indexOf("for (int i = 0; i < 8; i++)"),
                entity.indexOf("color += uEmissive;"),
            )
        assertTrue("Entity light loop should compute squared distance via dot()", entityLightLoop.contains("dot(toL, toL)"))
        assertTrue("Entity light loop should use strict dSq < rSq check", entityLightLoop.contains("if (dSq < rSq)"))
        assertTrue(
            "Entity light loop should compute sqrt(dSq) inside bounds check",
            entityLightLoop.indexOf("sqrt(dSq)") > entityLightLoop.indexOf("if (dSq < rSq)"),
        )
        assertTrue("Entity light loop should preserve max(dist, 0.001)", entityLightLoop.contains("max(dist, 0.001)"))
        assertFalse("Entity light loop should not call length()", entityLightLoop.contains("length("))

        val ndlGuardIdx = entityLightLoop.indexOf("if (ndl > 0.0)")
        assertTrue("Entity light loop should guard specular math with if (ndl > 0.0)", ndlGuardIdx >= 0)
        assertTrue("distributionGGX should be inside if (ndl > 0.0)", entityLightLoop.indexOf("distributionGGX(") > ndlGuardIdx)
        assertTrue("fresnelSchlick should be inside if (ndl > 0.0)", entityLightLoop.indexOf("fresnelSchlick(") > ndlGuardIdx)
    }

    @Test
    fun terrainAndEntityFragments_replacePowCallsWithAlgebraicMath() {
        val terrain = GlShaders.TERRAIN_FRAGMENT
        val entity = GlShaders.ENTITY_FRAGMENT

        assertFalse("TERRAIN_FRAGMENT should not use pow(..., vec3(2.2))", terrain.contains("vec3(2.2)"))
        assertFalse("ENTITY_FRAGMENT should not use pow(..., vec3(2.2))", entity.contains("vec3(2.2)"))
        assertFalse("ENTITY_FRAGMENT should not use pow(..., 5.0)", entity.contains(", 5.0)"))

        assertTrue("TERRAIN_FRAGMENT should define srgbToLinear helper", terrain.contains("vec3 srgbToLinear(vec3 c)"))
        assertTrue("ENTITY_FRAGMENT should define srgbToLinear helper", entity.contains("vec3 srgbToLinear(vec3 c)"))
        assertTrue("fresnelSchlick should compute fifth power via x2 * x2 * x", entity.contains("x2 * x2 * x"))

        // Inline ACES and gamma encoding moved to COMPOSITE_FRAGMENT for linear HDR pipeline
        assertFalse("SKY_FRAGMENT should output linear HDR without inline acesFilm", GlShaders.SKY_FRAGMENT.contains("acesFilm("))
        assertFalse("SKY_FRAGMENT should output linear HDR without inline gamma", GlShaders.SKY_FRAGMENT.contains("vec3(1.0 / 2.2)"))
        assertFalse("TERRAIN_FRAGMENT should output linear HDR without inline acesFilm", terrain.contains("acesFilm("))
        assertFalse("TERRAIN_FRAGMENT should output linear HDR without inline gamma", terrain.contains("vec3(1.0 / 2.2)"))
        assertFalse("ENTITY_FRAGMENT should output linear HDR without inline acesFilm", entity.contains("acesFilm("))
        assertFalse("ENTITY_FRAGMENT should output linear HDR without inline gamma", entity.contains("vec3(1.0 / 2.2)"))

        val composite = GlShaders.COMPOSITE_FRAGMENT
        assertTrue("COMPOSITE_FRAGMENT should apply acesFilm tone mapping", composite.contains("acesFilm(color)"))
        assertTrue("COMPOSITE_FRAGMENT should apply output gamma encoding", composite.contains("pow(color, vec3(1.0 / 2.2))"))
    }

    @Test
    fun terrainAndEntityShaders_sampleShadowMapWith4TapPcfAndSlopeBias() {
        for ((name, src) in listOf(
            "TERRAIN_FRAGMENT" to GlShaders.TERRAIN_FRAGMENT,
            "ENTITY_FRAGMENT" to GlShaders.ENTITY_FRAGMENT,
        )) {
            assertTrue("$name should declare uShadowMap sampler", src.contains("uniform sampler2D uShadowMap;"))
            assertTrue("$name should define sampleShadowPCF", src.contains("float sampleShadowPCF("))
            assertTrue("$name should compute slope-scaled depth bias", src.contains("1.0 - cosTheta"))
            val tapCount = Regex("texture\\(uShadowMap,").findAll(src).count()
            assertEquals("$name should perform exactly 4-tap PCF shadow lookup", 4, tapCount)
        }
        assertTrue("TERRAIN_VERTEX should compute vLightSpacePos", GlShaders.TERRAIN_VERTEX.contains("uLightViewProj * vec4(aPos, 1.0)"))
        assertTrue("ENTITY_VERTEX should compute vLightSpacePos", GlShaders.ENTITY_VERTEX.contains("uLightViewProj * wp"))
        assertTrue(
            "SHADOW_DEPTH_VERTEX should project via uLightViewProj",
            GlShaders.SHADOW_DEPTH_VERTEX.contains("uLightViewProj * (uModel * vec4(aPos, 1.0))"),
        )
    }

    @Test
    fun terrainAndEntityShaders_bindProceduralPbrSurfaceMapsAndSkyscraperFacade() {
        val terrain = GlShaders.TERRAIN_FRAGMENT
        assertTrue("TERRAIN_FRAGMENT should bind uGroundSurfaceTex", terrain.contains("uniform sampler2D uGroundSurfaceTex;"))
        assertTrue("TERRAIN_FRAGMENT should bind uCliffSurfaceTex", terrain.contains("uniform sampler2D uCliffSurfaceTex;"))
        assertTrue(
            "TERRAIN_FRAGMENT should sample uCliffSurfaceTex with explicit gradients",
            terrain.contains("textureGrad(uCliffSurfaceTex, cliffUv, cliffDdx, cliffDdy)"),
        )

        val entity = GlShaders.ENTITY_FRAGMENT
        assertTrue("ENTITY_FRAGMENT should bind uArmorSurfaceTex", entity.contains("uniform sampler2D uArmorSurfaceTex;"))
        assertTrue("ENTITY_FRAGMENT should define procedural skyscraper facade mode", entity.contains("uniform float uFacadeMode;"))
        assertTrue("ENTITY_FRAGMENT should generate mullions and window grid", entity.contains("mullionX") && entity.contains("isGlass"))
        assertTrue("ENTITY_FRAGMENT should add facadeEmissive for lit rooms", entity.contains("color += facadeEmissive;"))
    }

    @Test
    fun postProcessingAndWeatherShaders_haveValidEs300Contracts() {
        assertTrue(GlShaders.BLOOM_BRIGHT_FRAGMENT.contains("#version 300 es"))
        assertTrue(GlShaders.BLOOM_BRIGHT_FRAGMENT.contains("uThreshold"))
        assertTrue(GlShaders.BLOOM_BLUR_FRAGMENT.contains("#version 300 es"))
        assertTrue(GlShaders.BLOOM_BLUR_FRAGMENT.contains("uTexelStep"))
        assertTrue(GlShaders.COMPOSITE_FRAGMENT.contains("uBloomTex"))
        assertTrue(GlShaders.WEATHER_PARTICLE_VERTEX.contains("aInstancePosScale"))
        assertTrue(GlShaders.WEATHER_PARTICLE_VERTEX.contains("uParticleVel"))
        assertTrue(GlShaders.WEATHER_PARTICLE_FRAGMENT.contains("uAlpha"))
    }

    @Test
    fun algebraicMathHelpers_matchReferenceFunctions() {
        fun srgbToLinear(c: Double): Double = c * (c * (c * 0.305306011 + 0.682171111) + 0.012522278)

        fun pow5Algebraic(x: Double): Double {
            val x2 = x * x
            return x2 * x2 * x
        }

        assertEquals(0.0, srgbToLinear(0.0), 1e-9)
        assertEquals(1.0, srgbToLinear(1.0), 1e-5)

        for (i in 0..100) {
            val c = i / 100.0
            val approx = srgbToLinear(c)
            val exactSrgb = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
            val gamma22 = c.pow(2.2)
            assertTrue(
                "Cubic sRGB approximation diverged from IEC sRGB at c=$c: approx=$approx exactSrgb=$exactSrgb",
                abs(approx - exactSrgb) < 0.003,
            )
            assertTrue(
                "Cubic sRGB approximation diverged from gamma 2.2 at c=$c: approx=$approx gamma22=$gamma22",
                abs(approx - gamma22) < 0.025,
            )
            assertEquals(c.pow(5.0), pow5Algebraic(c), 1e-12)
        }
    }

    @Test
    fun strictSquaredDistanceGuard_rejectsZeroRadius() {
        val dSqAtOrigin = 0.0f
        val rSqZero = 0.0f * 0.0f
        assertFalse("Strict dSq < rSq must reject zero-radius lights/craters", dSqAtOrigin < rSqZero)
    }

    @Test
    fun vertexShaders_preserveExplicitLayoutLocationsMatchingSharedVao() {
        assertTrue(
            "SKY_VERTEX must bind aPos at location 0",
            GlShaders.SKY_VERTEX.contains("layout(location = 0) in vec2 aPos;"),
        )

        assertTrue(
            "TERRAIN_VERTEX must bind aPos at location 0",
            GlShaders.TERRAIN_VERTEX.contains("layout(location = 0) in vec3 aPos;"),
        )
        assertTrue(
            "TERRAIN_VERTEX must bind aNormal at location 1",
            GlShaders.TERRAIN_VERTEX.contains("layout(location = 1) in vec3 aNormal;"),
        )

        assertTrue(
            "ENTITY_VERTEX must bind aPos at location 0",
            GlShaders.ENTITY_VERTEX.contains("layout(location = 0) in vec3 aPos;"),
        )
        assertTrue(
            "ENTITY_VERTEX must bind aNormal at location 1",
            GlShaders.ENTITY_VERTEX.contains("layout(location = 1) in vec3 aNormal;"),
        )
        assertTrue(
            "ENTITY_VERTEX must bind aUv at location 2",
            GlShaders.ENTITY_VERTEX.contains("layout(location = 2) in vec2 aUv;"),
        )

        assertTrue(
            "SHIELD_VERTEX must bind aPos at location 0",
            GlShaders.SHIELD_VERTEX.contains("layout(location = 0) in vec3 aPos;"),
        )
        assertTrue(
            "SHIELD_VERTEX must bind aNormal at location 1",
            GlShaders.SHIELD_VERTEX.contains("layout(location = 1) in vec3 aNormal;"),
        )

        assertTrue(
            "VFX_VERTEX must bind aPos at location 0",
            GlShaders.VFX_VERTEX.contains("layout(location = 0) in vec3 aPos;"),
        )
        assertTrue(
            "VFX_VERTEX must bind aNormal at location 1",
            GlShaders.VFX_VERTEX.contains("layout(location = 1) in vec3 aNormal;"),
        )

        assertTrue(
            "SHADOW_VERTEX must bind aPos at location 0",
            GlShaders.SHADOW_VERTEX.contains("layout(location = 0) in vec3 aPos;"),
        )
        assertTrue(
            "SHADOW_VERTEX must keep aUv at location 2 to match MeshBuilders.uploadMesh()",
            GlShaders.SHADOW_VERTEX.contains("layout(location = 2) in vec2 aUv;"),
        )
    }

    @Test
    fun shaders_doNotDeclareUnusedInputsOrVaryings() {
        assertFalse("TERRAIN_VERTEX should not declare unused aUv", GlShaders.TERRAIN_VERTEX.contains("aUv"))
        assertFalse("TERRAIN_VERTEX should not declare unused vUv", GlShaders.TERRAIN_VERTEX.contains("vUv"))
        assertFalse("TERRAIN_FRAGMENT should not declare unused vUv", GlShaders.TERRAIN_FRAGMENT.contains("vUv"))

        assertFalse("SHIELD_VERTEX should not declare unused aUv", GlShaders.SHIELD_VERTEX.contains("aUv"))

        assertFalse("VFX_VERTEX should not declare unused aUv", GlShaders.VFX_VERTEX.contains("aUv"))
        assertFalse("VFX_VERTEX should not declare unused vUv", GlShaders.VFX_VERTEX.contains("vUv"))
        assertFalse("VFX_FRAGMENT should not declare unused vUv", GlShaders.VFX_FRAGMENT.contains("vUv"))

        assertFalse("SHADOW_VERTEX should not declare unused aNormal", GlShaders.SHADOW_VERTEX.contains("aNormal"))
    }

    @Test
    fun staticEntityShaders_readPerVertexAttributesAndUseExplicitGradients() {
        val vs = GlShaders.STATIC_ENTITY_VERTEX
        val fs = GlShaders.STATIC_ENTITY_FRAGMENT

        assertTrue("STATIC_ENTITY_VERTEX must read aPos at location 0", vs.contains("layout(location = 0) in vec3 aPos;"))
        assertTrue("STATIC_ENTITY_VERTEX must read aNormal at location 1", vs.contains("layout(location = 1) in vec3 aNormal;"))
        assertTrue("STATIC_ENTITY_VERTEX must read aUv at location 2", vs.contains("layout(location = 2) in vec2 aUv;"))
        assertTrue("STATIC_ENTITY_VERTEX must read aAlbedo at location 3", vs.contains("layout(location = 3) in vec3 aAlbedo;"))
        assertTrue("STATIC_ENTITY_VERTEX must read aEmissive at location 4", vs.contains("layout(location = 4) in vec3 aEmissive;"))
        assertTrue("STATIC_ENTITY_VERTEX must read aMaterial at location 5", vs.contains("layout(location = 5) in vec3 aMaterial;"))
        assertFalse("STATIC_ENTITY_VERTEX must not declare uModel uniform", vs.contains("uModel"))

        val ddxIdx = fs.indexOf("dFdx(uvScaled)")
        val ddyIdx = fs.indexOf("dFdy(uvScaled)")
        val branchIdx = fs.indexOf("if (texMix > 0.001)")
        val sampleIdx = fs.indexOf("textureGrad(uArmorTex, uvScaled, uvDdx, uvDdy)")
        assertTrue("STATIC_ENTITY_FRAGMENT must compute dFdx before branch", ddxIdx in 0 until branchIdx)
        assertTrue("STATIC_ENTITY_FRAGMENT must compute dFdy before branch", ddyIdx in 0 until branchIdx)
        assertTrue("STATIC_ENTITY_FRAGMENT must sample uArmorTex via textureGrad inside texMix guard", sampleIdx > branchIdx)
        assertTrue("STATIC_ENTITY_FRAGMENT must normalize interpolated world normal", fs.contains("vec3 N = normalize(vNormal);"))
        assertTrue("STATIC_ENTITY_FRAGMENT must add vEmissive", fs.contains("color += vEmissive;"))
        assertTrue(
            "STATIC_ENTITY_FRAGMENT must sample uArmorSurfaceTex via textureGrad inside texMix guard",
            fs.contains("textureGrad(uArmorSurfaceTex, uvScaled, uvDdx, uvDdy)"),
        )
        assertTrue(
            "STATIC_ENTITY_FRAGMENT must sample directional shadow map via sampleShadowPCF",
            fs.contains("sampleShadowPCF(vLightSpacePos, Ngeom, L)"),
        )
        assertFalse("STATIC_ENTITY_FRAGMENT should output linear HDR without inline acesFilm", fs.contains("acesFilm("))
        assertFalse("STATIC_ENTITY_FRAGMENT should output linear HDR without inline gamma", fs.contains("vec3(1.0 / 2.2)"))
    }

    @Test
    fun staticShadowShaders_readWorldPosUvAndOpacityAttributes() {
        val vs = GlShaders.STATIC_SHADOW_VERTEX
        val fs = GlShaders.STATIC_SHADOW_FRAGMENT

        assertTrue("STATIC_SHADOW_VERTEX must read aPos at location 0", vs.contains("layout(location = 0) in vec3 aPos;"))
        assertTrue("STATIC_SHADOW_VERTEX must read aUv at location 1", vs.contains("layout(location = 1) in vec2 aUv;"))
        assertTrue("STATIC_SHADOW_VERTEX must read aOpacity at location 2", vs.contains("layout(location = 2) in float aOpacity;"))
        assertFalse("STATIC_SHADOW_VERTEX must not declare uModel uniform", vs.contains("uModel"))

        assertTrue("STATIC_SHADOW_FRAGMENT must read interpolated vOpacity", fs.contains("in float vOpacity;"))
        assertTrue("STATIC_SHADOW_FRAGMENT must scale alpha by vOpacity", fs.contains("(1.0 - smoothstep(0.15, 1.0, d)) * vOpacity"))
        assertFalse("STATIC_SHADOW_FRAGMENT must not declare uOpacity uniform", fs.contains("uOpacity"))
    }

    private val allShaders: Map<String, String> =
        linkedMapOf(
            "SKY_VERTEX" to GlShaders.SKY_VERTEX,
            "SKY_FRAGMENT" to GlShaders.SKY_FRAGMENT,
            "TERRAIN_VERTEX" to GlShaders.TERRAIN_VERTEX,
            "TERRAIN_FRAGMENT" to GlShaders.TERRAIN_FRAGMENT,
            "ENTITY_VERTEX" to GlShaders.ENTITY_VERTEX,
            "ENTITY_FRAGMENT" to GlShaders.ENTITY_FRAGMENT,
            "STATIC_ENTITY_VERTEX" to GlShaders.STATIC_ENTITY_VERTEX,
            "STATIC_ENTITY_FRAGMENT" to GlShaders.STATIC_ENTITY_FRAGMENT,
            "SHADOW_DEPTH_VERTEX" to GlShaders.SHADOW_DEPTH_VERTEX,
            "SHADOW_DEPTH_FRAGMENT" to GlShaders.SHADOW_DEPTH_FRAGMENT,
            "POST_VERTEX" to GlShaders.POST_VERTEX,
            "BLOOM_BRIGHT_FRAGMENT" to GlShaders.BLOOM_BRIGHT_FRAGMENT,
            "BLOOM_BLUR_FRAGMENT" to GlShaders.BLOOM_BLUR_FRAGMENT,
            "COMPOSITE_FRAGMENT" to GlShaders.COMPOSITE_FRAGMENT,
            "WEATHER_PARTICLE_VERTEX" to GlShaders.WEATHER_PARTICLE_VERTEX,
            "WEATHER_PARTICLE_FRAGMENT" to GlShaders.WEATHER_PARTICLE_FRAGMENT,
            "SHIELD_VERTEX" to GlShaders.SHIELD_VERTEX,
            "SHIELD_FRAGMENT" to GlShaders.SHIELD_FRAGMENT,
            "VFX_VERTEX" to GlShaders.VFX_VERTEX,
            "VFX_FRAGMENT" to GlShaders.VFX_FRAGMENT,
            "SHADOW_VERTEX" to GlShaders.SHADOW_VERTEX,
            "SHADOW_FRAGMENT" to GlShaders.SHADOW_FRAGMENT,
            "STATIC_SHADOW_VERTEX" to GlShaders.STATIC_SHADOW_VERTEX,
            "STATIC_SHADOW_FRAGMENT" to GlShaders.STATIC_SHADOW_FRAGMENT,
        )

    @Test
    fun allShaders_startWithGlslEs300HeaderOnLineOne() {
        assertEquals("Expected 24 shader strings", 24, allShaders.size)
        for ((name, src) in allShaders) {
            assertTrue(
                "$name must start with '#version 300 es' on line 1 with no leading whitespace",
                src.startsWith("#version 300 es\n") || src.startsWith("#version 300 es\r\n"),
            )
            val firstLine = src.lineSequence().first()
            assertEquals("$name line 1 must be exactly '#version 300 es'", "#version 300 es", firstLine)
        }
    }

    @Test
    fun allShaders_haveNoDuplicateFunctionDefinitionsAndBalancedBraces() {
        val funcDefRegex = Regex("""(?m)^\s*(?:void|float|int|bool|vec[234]|mat[234])\s+([A-Za-z_]\w*)\s*\([^;]*\)\s*\{""")
        for ((name, src) in allShaders) {
            val definedFunctions = funcDefRegex.findAll(src).map { it.groupValues[1] }.toList()
            val duplicates = definedFunctions.groupingBy { it }.eachCount().filter { it.value > 1 }
            assertTrue(
                "$name has duplicate function definitions: $duplicates",
                duplicates.isEmpty(),
            )
            assertEquals(
                "$name must define main() exactly once",
                1,
                definedFunctions.count { it == "main" },
            )

            val openBraces = src.count { it == '{' }
            val closeBraces = src.count { it == '}' }
            assertTrue("$name must contain at least one brace pair", openBraces > 0)
            assertEquals("$name must have balanced curly braces", openBraces, closeBraces)
        }
    }

    @Test
    fun allShaders_declareExpectedUniforms() {
        val sharedLightingUniforms =
            listOf(
                "uniform vec3 uCameraPos;",
                "uniform vec3 uSunDir;",
                "uniform vec3 uSunColor;",
                "uniform float uSunIntensity;",
                "uniform vec3 uAmbientSky;",
                "uniform vec3 uAmbientGround;",
                "uniform vec3 uFogColor;",
                "uniform float uFogDensity;",
                "uniform int uNumLights;",
                "uniform vec4 uLightPosRad[8];",
                "uniform vec3 uLightCol[8];",
            )
        val sharedShadowUniforms =
            listOf(
                "uniform sampler2D uShadowMap;",
                "uniform float uShadowEnabled;",
                "uniform vec2 uShadowTexelSize;",
            )

        val expectedUniformsByShader =
            mapOf(
                "SKY_FRAGMENT" to
                    listOf(
                        "uniform vec3 uSkyZenith;",
                        "uniform vec3 uSkyHorizon;",
                        "uniform vec3 uSunColor;",
                        "uniform vec2 uSunScreenPos;",
                        "uniform float uDustIntensity;",
                        "uniform float uTime;",
                    ),
                "TERRAIN_VERTEX" to
                    listOf(
                        "uniform mat4 uViewProj;",
                        "uniform mat4 uLightViewProj;",
                    ),
                "TERRAIN_FRAGMENT" to listOf(
                    "uniform sampler2D uGroundTex;",
                    "uniform sampler2D uCliffTex;",
                    "uniform sampler2D uGroundSurfaceTex;",
                    "uniform sampler2D uCliffSurfaceTex;",
                    "uniform int uNumCraters;",
                    "uniform vec4 uCraters[14];",
                ) + sharedShadowUniforms + sharedLightingUniforms,
                "ENTITY_VERTEX" to
                    listOf(
                        "uniform mat4 uModel;",
                        "uniform mat4 uViewProj;",
                        "uniform mat4 uLightViewProj;",
                    ),
                "ENTITY_FRAGMENT" to listOf(
                    "uniform sampler2D uArmorTex;",
                    "uniform sampler2D uArmorSurfaceTex;",
                    "uniform vec3 uAlbedo;",
                    "uniform vec3 uEmissive;",
                    "uniform float uMetallic;",
                    "uniform float uRoughness;",
                    "uniform float uTexMix;",
                    "uniform float uFacadeMode;",
                    "uniform vec3 uFacadeParams;",
                    "uniform vec3 uFacadeGlowColor;",
                ) + sharedShadowUniforms + sharedLightingUniforms,
                "STATIC_ENTITY_VERTEX" to
                    listOf(
                        "uniform mat4 uViewProj;",
                        "uniform mat4 uLightViewProj;",
                    ),
                "STATIC_ENTITY_FRAGMENT" to listOf(
                    "uniform sampler2D uArmorTex;",
                    "uniform sampler2D uArmorSurfaceTex;",
                ) + sharedShadowUniforms + sharedLightingUniforms,
                "SHADOW_DEPTH_VERTEX" to
                    listOf(
                        "uniform mat4 uModel;",
                        "uniform mat4 uLightViewProj;",
                    ),
                "BLOOM_BRIGHT_FRAGMENT" to
                    listOf(
                        "uniform sampler2D uSceneTex;",
                        "uniform float uThreshold;",
                        "uniform float uKnee;",
                    ),
                "BLOOM_BLUR_FRAGMENT" to
                    listOf(
                        "uniform sampler2D uSourceTex;",
                        "uniform vec2 uTexelStep;",
                    ),
                "COMPOSITE_FRAGMENT" to
                    listOf(
                        "uniform sampler2D uSceneTex;",
                        "uniform sampler2D uBloomTex;",
                        "uniform float uBloomStrength;",
                    ),
                "WEATHER_PARTICLE_VERTEX" to
                    listOf(
                        "uniform mat4 uViewProj;",
                        "uniform vec3 uCamRight;",
                        "uniform vec3 uCamUp;",
                        "uniform vec3 uParticleVel;",
                        "uniform vec2 uParticleSize;",
                    ),
                "WEATHER_PARTICLE_FRAGMENT" to
                    listOf(
                        "uniform vec3 uColor;",
                        "uniform float uAlpha;",
                    ),
                "SHIELD_VERTEX" to
                    listOf(
                        "uniform mat4 uModel;",
                        "uniform mat4 uViewProj;",
                    ),
                "SHIELD_FRAGMENT" to
                    listOf(
                        "uniform vec3 uCameraPos;",
                        "uniform vec3 uShieldColor;",
                        "uniform float uShieldStrength;",
                        "uniform float uTime;",
                        "uniform int uNumRipples;",
                        "uniform vec4 uRipples[4];",
                    ),
                "VFX_VERTEX" to
                    listOf(
                        "uniform mat4 uModel;",
                        "uniform mat4 uViewProj;",
                    ),
                "VFX_FRAGMENT" to
                    listOf(
                        "uniform vec3 uCameraPos;",
                        "uniform vec3 uColor;",
                        "uniform float uAlpha;",
                        "uniform float uCoreGlow;",
                    ),
                "SHADOW_VERTEX" to
                    listOf(
                        "uniform mat4 uModel;",
                        "uniform mat4 uViewProj;",
                    ),
                "SHADOW_FRAGMENT" to
                    listOf(
                        "uniform float uOpacity;",
                    ),
                "STATIC_SHADOW_VERTEX" to
                    listOf(
                        "uniform mat4 uViewProj;",
                    ),
            )

        for ((name, expectedUniforms) in expectedUniformsByShader) {
            val src = allShaders.getValue(name)
            for (uniformDecl in expectedUniforms) {
                assertTrue(
                    "$name must declare '$uniformDecl'",
                    src.contains(uniformDecl),
                )
            }
        }
    }

    @Test
    fun vertexShaders_declareExpectedAttributesAndVaryings() {
        assertTrue(GlShaders.SKY_VERTEX.contains("layout(location = 0) in vec2 aPos;"))
        assertTrue(GlShaders.SKY_VERTEX.contains("out vec2 vUv;"))

        val meshVertexShaders =
            mapOf(
                "TERRAIN_VERTEX" to GlShaders.TERRAIN_VERTEX,
                "ENTITY_VERTEX" to GlShaders.ENTITY_VERTEX,
                "SHIELD_VERTEX" to GlShaders.SHIELD_VERTEX,
                "VFX_VERTEX" to GlShaders.VFX_VERTEX,
                "SHADOW_VERTEX" to GlShaders.SHADOW_VERTEX,
            )
        for ((name, src) in meshVertexShaders) {
            assertTrue("$name must declare aPos at location 0", src.contains("layout(location = 0) in vec3 aPos;"))
        }
        for ((name, src) in listOf(
            "TERRAIN_VERTEX" to GlShaders.TERRAIN_VERTEX,
            "ENTITY_VERTEX" to GlShaders.ENTITY_VERTEX,
            "SHIELD_VERTEX" to GlShaders.SHIELD_VERTEX,
            "VFX_VERTEX" to GlShaders.VFX_VERTEX,
        )) {
            assertTrue("$name must declare aNormal at location 1", src.contains("layout(location = 1) in vec3 aNormal;"))
        }
        for ((name, src) in listOf(
            "ENTITY_VERTEX" to GlShaders.ENTITY_VERTEX,
            "SHADOW_VERTEX" to GlShaders.SHADOW_VERTEX,
        )) {
            assertTrue("$name must declare aUv at location 2", src.contains("layout(location = 2) in vec2 aUv;"))
        }

        // ENTITY_VERTEX: vWorldPos, unnormalized vNormal, vUv, vLightSpacePos; no vLocalDir
        assertTrue(GlShaders.ENTITY_VERTEX.contains("out vec3 vWorldPos;"))
        assertTrue(GlShaders.ENTITY_VERTEX.contains("out vec3 vNormal;"))
        assertTrue(GlShaders.ENTITY_VERTEX.contains("out vec2 vUv;"))
        assertTrue(GlShaders.ENTITY_VERTEX.contains("out vec4 vLightSpacePos;"))
        assertFalse(GlShaders.ENTITY_VERTEX.contains("vLocalDir"))
        assertTrue(GlShaders.ENTITY_VERTEX.contains("vNormal = mat3(uModel) * aNormal;"))
        assertFalse(GlShaders.ENTITY_VERTEX.contains("vNormal = normalize(mat3(uModel) * aNormal);"))
        assertTrue(GlShaders.ENTITY_VERTEX.contains("vLightSpacePos = uLightViewProj * wp;"))

        // SHIELD_VERTEX: vLocalDir, vWorldPos, normalized vNormal; no vUv or vLightSpacePos
        assertTrue(GlShaders.SHIELD_VERTEX.contains("out vec3 vLocalDir;"))
        assertTrue(GlShaders.SHIELD_VERTEX.contains("out vec3 vWorldPos;"))
        assertTrue(GlShaders.SHIELD_VERTEX.contains("out vec3 vNormal;"))
        assertFalse(GlShaders.SHIELD_VERTEX.contains("vUv"))
        assertFalse(GlShaders.SHIELD_VERTEX.contains("vLightSpacePos"))
        assertTrue(GlShaders.SHIELD_VERTEX.contains("vLocalDir = normalize(aPos);"))
        assertTrue(GlShaders.SHIELD_VERTEX.contains("vNormal = normalize(mat3(uModel) * aNormal);"))

        // VFX_VERTEX: vWorldPos, normalized vNormal; no vUv, vLocalDir, or vLightSpacePos
        assertTrue(GlShaders.VFX_VERTEX.contains("out vec3 vWorldPos;"))
        assertTrue(GlShaders.VFX_VERTEX.contains("out vec3 vNormal;"))
        assertFalse(GlShaders.VFX_VERTEX.contains("vUv"))
        assertFalse(GlShaders.VFX_VERTEX.contains("vLocalDir"))
        assertFalse(GlShaders.VFX_VERTEX.contains("vLightSpacePos"))
        assertTrue(GlShaders.VFX_VERTEX.contains("vNormal = normalize(mat3(uModel) * aNormal);"))
    }

    @Test
    fun fragmentShaders_reuseSharedToneMapAndPbrMathSnippets() {
        assertTrue("COMPOSITE_FRAGMENT must define acesFilm", GlShaders.COMPOSITE_FRAGMENT.contains("vec3 acesFilm(vec3 x)"))
        assertTrue(
            "COMPOSITE_FRAGMENT must define toneMapAndGamma",
            GlShaders.COMPOSITE_FRAGMENT.contains("vec3 toneMapAndGamma(vec3 color)"),
        )
        assertTrue("COMPOSITE_FRAGMENT must call toneMapAndGamma", GlShaders.COMPOSITE_FRAGMENT.contains("= toneMapAndGamma("))

        for ((name, src) in listOf(
            "TERRAIN_FRAGMENT" to GlShaders.TERRAIN_FRAGMENT,
            "ENTITY_FRAGMENT" to GlShaders.ENTITY_FRAGMENT,
        )) {
            assertTrue("$name must define PI", src.contains("const float PI = 3.14159265;"))
            assertTrue("$name must define distributionGGX", src.contains("float distributionGGX(vec3 N, vec3 H, float roughness)"))
            assertTrue("$name must define pointLightAttenuation", src.contains("float pointLightAttenuation(float dist, float radius)"))
            assertTrue("$name must call pointLightAttenuation(dist, lRad)", src.contains("pointLightAttenuation(dist, lRad)"))
            assertTrue("$name must define sampleShadowPCF", src.contains("float sampleShadowPCF(vec4 lightSpacePos, vec3 N, vec3 L)"))
            assertTrue("$name must call sampleShadowPCF", src.contains("sampleShadowPCF(vLightSpacePos, Ngeom, L)"))
        }

        // Distinct point-light BRDF formulas must remain intact
        assertTrue(
            "TERRAIN_FRAGMENT must preserve its point-light BRDF formula",
            GlShaders.TERRAIN_FRAGMENT.contains("(albedo / PI + vec3(pSpec)) * uLightCol[i] * ndl * atten * 2.4"),
        )
        assertTrue(
            "ENTITY_FRAGMENT must preserve its point-light BRDF formula",
            GlShaders.ENTITY_FRAGMENT.contains("((1.0 - metallic) * baseColor / PI + pD * pF * 0.35) * uLightCol[i] * ndl * atten * 2.8"),
        )
    }
}

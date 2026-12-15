package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.example.R
import com.example.data.BattleMap
import com.example.data.DefenseShip
import com.example.data.EnemyArchetype
import com.example.data.SiloSkin
import com.example.data.WarheadMode
import com.example.game.CanyonProp
import com.example.game.EnemyUnit
import com.example.game.GamePhase
import com.example.game.GameSimulation
import com.example.game.MissileProjectile
import com.example.game.PropKind
import com.example.game.RayPickingMath
import com.example.game.TerrainHeightfield
import com.example.game.WarheadKind
import com.example.game.WeatherParticleSystem
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class AtomStrikeRenderer(
    context: Context,
    private val simulation: GameSimulation,
    private val onCoreShaderFailure: (() -> Unit)? = null,
) : GLSurfaceView.Renderer {
    private val appContext: Context = context.applicationContext

    private class LightUniforms(
        prog: Int,
    ) {
        val uCameraPos = GLES30.glGetUniformLocation(prog, "uCameraPos")
        val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
        val uSunColor = GLES30.glGetUniformLocation(prog, "uSunColor")
        val uSunIntensity = GLES30.glGetUniformLocation(prog, "uSunIntensity")
        val uAmbientSky = GLES30.glGetUniformLocation(prog, "uAmbientSky")
        val uAmbientGround = GLES30.glGetUniformLocation(prog, "uAmbientGround")
        val uFogColor = GLES30.glGetUniformLocation(prog, "uFogColor")
        val uFogDensity = GLES30.glGetUniformLocation(prog, "uFogDensity")
        val uNumLights = GLES30.glGetUniformLocation(prog, "uNumLights")
        val uLightPosRad = GLES30.glGetUniformLocation(prog, "uLightPosRad")
        val uLightCol = GLES30.glGetUniformLocation(prog, "uLightCol")
    }

    private class PendingTextureUpload(
        val texId: Int,
        val bitmap: Bitmap,
        val contextGeneration: Int,
        val mapGeneration: Int,
    )

    private var skyProg = 0
    private var terrainProg = 0
    private var entityProg = 0
    private var staticEntityProg = 0
    private var shieldProg = 0
    private var vfxProg = 0
    private var vfxInstancedProg = 0
    private var vfxRibbonProg = 0
    private var shadowProg = 0
    private var staticShadowProg = 0
    private var shadowDepthProg = 0
    private var bloomBrightProg = 0
    private var bloomBlurProg = 0
    private var compositeProg = 0
    private var weatherProg = 0

    // Cached uniform locations
    private var uSkyZenith = -1
    private var uSkyHorizon = -1
    private var uSkySunColor = -1
    private var uSkySunScreenPos = -1
    private var uSkyDustIntensity = -1
    private var uSkyTime = -1

    private var terrainLights: LightUniforms? = null
    private var uTerrainViewProj = -1
    private var uTerrainLightViewProj = -1
    private var uTerrainGroundTex = -1
    private var uTerrainCliffTex = -1
    private var uTerrainGroundSurfaceTex = -1
    private var uTerrainCliffSurfaceTex = -1
    private var uTerrainShadowMap = -1
    private var uTerrainShadowEnabled = -1
    private var uTerrainShadowTexelSize = -1
    private var uTerrainNumCraters = -1
    private var uTerrainCraters = -1

    private var entityLights: LightUniforms? = null
    private var uEntityModel = -1
    private var uEntityViewProj = -1
    private var uEntityLightViewProj = -1
    private var uEntityArmorTex = -1
    private var uEntityArmorSurfaceTex = -1
    private var uEntityShadowMap = -1
    private var uEntityShadowEnabled = -1
    private var uEntityShadowTexelSize = -1
    private var uEntityAlbedo = -1
    private var uEntityEmissive = -1
    private var uEntityMetallic = -1
    private var uEntityRoughness = -1
    private var uEntityTexMix = -1
    private var uEntityFacadeMode = -1
    private var uEntityFacadeParams = -1
    private var uEntityFacadeGlowColor = -1

    private var uShadowDepthModel = -1
    private var uShadowDepthLightViewProj = -1

    private var uBrightSceneTex = -1
    private var uBrightThreshold = -1
    private var uBrightKnee = -1
    private var uBlurSourceTex = -1
    private var uBlurTexelStep = -1
    private var uCompSceneTex = -1
    private var uCompBloomTex = -1
    private var uCompBloomStrength = -1

    private var uWeatherViewProj = -1
    private var uWeatherCamRight = -1
    private var uWeatherCamUp = -1
    private var uWeatherVel = -1
    private var uWeatherSize = -1
    private var uWeatherColor = -1
    private var uWeatherAlpha = -1

    private var staticEntityLights: LightUniforms? = null
    private var uStaticEntityViewProj = -1
    private var uStaticEntityLightViewProj = -1
    private var uStaticEntityArmorTex = -1
    private var uStaticEntityArmorSurfaceTex = -1
    private var uStaticEntityShadowMap = -1
    private var uStaticEntityShadowEnabled = -1
    private var uStaticEntityShadowTexelSize = -1

    private var uShieldModel = -1
    private var uShieldViewProj = -1
    private var uShieldCameraPos = -1
    private var uShieldColor = -1
    private var uShieldStrength = -1
    private var uShieldTime = -1
    private var uShieldNumRipples = -1
    private var uShieldRipples = -1

    private var uVfxModel = -1
    private var uVfxViewProj = -1
    private var uVfxCameraPos = -1
    private var uVfxColor = -1
    private var uVfxAlpha = -1
    private var uVfxCoreGlow = -1
    private var uVfxInstViewProj = -1
    private var uVfxInstCameraPos = -1
    private var uVfxRibbonViewProj = -1

    private var uShadowModel = -1
    private var uShadowViewProj = -1
    private var uShadowOpacity = -1
    private var uStaticShadowViewProj = -1

    private var texGround = 0
    private var texCliff = 0
    private var texArmor = 0
    private var texMech = 0
    private var texGroundSurface = 0
    private var texCliffSurface = 0
    private var texArmorSurface = 0
    private var texMechSurface = 0

    // Single-cascade shadow map FBO (1024x1024)
    private var shadowFbo = 0
    private var shadowDepthTex = 0
    private var shadowMapReady = false
    private var shadowDepthPass = false

    // Linear HDR offscreen FBO + half-resolution ping-pong bloom FBOs
    private var hdrFbo = 0
    private var hdrColorTex = 0
    private var hdrDepthRbo = 0
    private var bloomFboA = 0
    private var bloomTexA = 0
    private var bloomFboB = 0
    private var bloomTexB = 0
    private var bloomW = 1
    private var bloomH = 1
    private var hdrReady = false

    // GPU-instanced weather particle quad VAO/VBOs
    private var weatherVao = 0
    private var weatherQuadVbo = 0
    private var weatherQuadIbo = 0
    private var weatherInstanceVbo = 0
    private val weatherInstanceBuf: FloatBuffer =
        ByteBuffer
            .allocateDirect(WeatherParticleSystem.MAX_PARTICLES * WeatherParticleSystem.FLOATS_PER_INSTANCE * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    // Pre-allocated GL handle / draw-buffer scratch arrays (zero per-frame heap allocations)
    private val singleNoneDrawBuffer = intArrayOf(GLES30.GL_NONE)
    private val emptyAmbientDust = emptyArray<FloatArray>()
    private val lightViewMatrix = FloatArray(16)
    private val lightProjMatrix = FloatArray(16)
    private val lightViewProjMatrix = FloatArray(16)

    private val texDecodeExecutor =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PbrTexDecoder").apply { isDaemon = true }
        }
    private val pendingTextureUploads = ConcurrentLinkedQueue<PendingTextureUpload>()
    private val contextGeneration = AtomicInteger(0)
    private val mapGeneration = AtomicInteger(0)
    private val isDisposed = AtomicBoolean(false)
    private var coreShaderFailureNotified = false
    private var armorTexUploaded = false
    private var mechTexUploaded = false

    private var skyVao = 0
    internal var terrainMesh: GlMesh? = null
    internal var staticCliffMesh: GlMesh? = null
    internal var staticArmorMesh: GlMesh? = null
    internal var staticShadowMesh: GlMesh? = null
    private lateinit var boxMesh: GlMesh
    private lateinit var armoredHullMesh: GlMesh
    private lateinit var boulderMesh: GlMesh
    private lateinit var cylMesh: GlMesh
    private lateinit var coneMesh: GlMesh
    private lateinit var sphereMesh: GlMesh
    private lateinit var particleMesh: GlMesh
    private lateinit var ringMesh: GlMesh
    private lateinit var shadowDiscMesh: GlMesh

    // Instanced VFX particles + ambient dust GPU buffer and reusable direct native buffer
    private var particleInstanceVbo = 0
    private var particleVboCapacity = 0
    private var particleBufferCapacity = VfxBatchBuilder.INITIAL_PARTICLE_CAPACITY
    private var particleInstanceBuffer: FloatBuffer =
        allocateDirectFloatBuffer(
            VfxBatchBuilder.INITIAL_PARTICLE_CAPACITY * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS,
        )

    // Batched camera-facing missile parabolic ribbon GPU buffers and reusable direct native buffer
    private var ribbonVao = 0
    private var ribbonVbo = 0
    private var ribbonIbo = 0
    private var ribbonVboMissileCapacity = 0
    private var ribbonBufferMissileCapacity = VfxBatchBuilder.INITIAL_RIBBON_MISSILE_CAPACITY
    private var ribbonVertexBuffer: FloatBuffer =
        allocateDirectFloatBuffer(
            VfxBatchBuilder.INITIAL_RIBBON_MISSILE_CAPACITY *
                VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE *
                VfxBatchBuilder.RIBBON_VERTEX_FLOATS,
        )

    private var viewportW = 1
    private var viewportH = 1
    private var lastFrameNanos = 0L
    private var initStage = 0
    private var loadedMap: BattleMap? = null
    private var loadedSeed: Long = Long.MIN_VALUE

    // Camera state & matrices (owned exclusively by the GL thread)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val unshakenViewMatrix = FloatArray(16)
    private val unshakenViewProjMatrix = FloatArray(16)
    private val invViewProjMatrix = FloatArray(16)
    private var hasValidUnshakenInv = false
    private val modelMatrix = FloatArray(16)
    private val scratchClip = FloatArray(4)
    private val scratchInputVec = FloatArray(4)
    private val unprojectNear = FloatArray(4)
    private val unprojectFar = FloatArray(4)
    private val scratchRay = FloatArray(6)
    private val scratchArcPos = FloatArray(3)

    private var camEyeX = 0f
    private var camEyeY = 16.2f
    private var camEyeZ = 26.8f
    private var camTargetX = 0f
    private var camTargetY = 0.7f
    private var camTargetZ = -6.8f
    private var currentCamX = 11f
    private var currentCamY = 9.5f
    private var currentCamZ = 24f
    private var currentLookX = -2.2f
    private var currentLookY = 2.0f
    private var currentLookZ = 11f

    // Reusable uniform buffers
    private val lightPosRad = FloatArray(8 * 4)
    private val lightCol = FloatArray(8 * 3)
    private var activeLightCount = 0
    private val craterUniforms = FloatArray(14 * 4)
    private val rippleUniforms = FloatArray(4 * 4)

    @Volatile
    var armoryShowcaseActive: Boolean = false

    private val projectorCallback: (Float, Float, Float, FloatArray) -> Boolean = ::projectWorldToScreen
    private val raycasterCallback: (Float, Float, FloatArray) -> Boolean = ::screenToTerrain
    private val rayUnprojectorCallback: (Float, Float, FloatArray) -> Boolean = ::screenToRay

    init {
        simulation.screenProjector = projectorCallback
        simulation.screenRaycaster = raycasterCallback
        simulation.screenRayUnprojector = rayUnprojectorCallback
    }

    fun dispose() {
        isDisposed.set(true)
        if (simulation.screenProjector == projectorCallback) {
            simulation.screenProjector = null
        }
        if (simulation.screenRaycaster == raycasterCallback) {
            simulation.screenRaycaster = null
        }
        if (simulation.screenRayUnprojector == rayUnprojectorCallback) {
            simulation.screenRayUnprojector = null
        }
        texDecodeExecutor.shutdownNow()
        drainPendingTextureUploads()
    }

    private fun drainPendingTextureUploads() {
        while (true) {
            val stale = pendingTextureUploads.poll() ?: break
            stale.bitmap.recycle()
        }
    }

    private fun notifyCoreShaderFailure(shaderName: String) {
        if (coreShaderFailureNotified) return
        coreShaderFailureNotified = true
        Log.e(TAG, "Core shader program failed to initialize ($shaderName); skipping affected render pass")
        onCoreShaderFailure?.invoke()
    }

    override fun onSurfaceCreated(
        gl: GL10?,
        config: EGLConfig?,
    ) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        contextGeneration.incrementAndGet()
        skyProg = 0
        terrainProg = 0
        entityProg = 0
        staticEntityProg = 0
        shieldProg = 0
        vfxProg = 0
        shadowProg = 0
        staticShadowProg = 0
        shadowDepthProg = 0
        bloomBrightProg = 0
        bloomBlurProg = 0
        compositeProg = 0
        weatherProg = 0
        terrainLights = null
        entityLights = null
        staticEntityLights = null
        coreShaderFailureNotified = false
        armorTexUploaded = false
        mechTexUploaded = false

        // Drain any stale pending texture uploads if EGL context was recreated
        drainPendingTextureUploads()

        // Null out map-dependent GPU mesh references on EGL context reset (old handles are invalid)
        terrainMesh = null
        staticCliffMesh = null
        staticArmorMesh = null
        staticShadowMesh = null
        loadedMap = null

        // Reset batched VFX GPU handles so Stage 2 cleanly recreates them after EGL context loss
        vfxInstancedProg = 0
        vfxRibbonProg = 0
        particleInstanceVbo = 0
        particleVboCapacity = 0
        ribbonVao = 0
        ribbonVbo = 0
        ribbonIbo = 0
        ribbonVboMissileCapacity = 0

        // Reset FBO/VAO handles after EGL context creation/loss
        shadowFbo = 0
        shadowDepthTex = 0
        shadowMapReady = false
        hdrFbo = 0
        hdrColorTex = 0
        hdrDepthRbo = 0
        bloomFboA = 0
        bloomTexA = 0
        bloomFboB = 0
        bloomTexB = 0
        hdrReady = false
        weatherVao = 0
        weatherQuadVbo = 0
        weatherQuadIbo = 0
        weatherInstanceVbo = 0

        // Defer shader compilation & mesh generation across frames 1..5 so Frame 0 swaps
        // in <10ms and immediately satisfies Android's SurfaceSyncGroup 1000ms deadline.
        initStage = 0
        lastFrameNanos = System.nanoTime()
    }

    private fun advanceInitStage() {
        when (initStage) {
            0 -> {
                // Stage 0: First frame swaps immediately after glClear (<2ms)
                initStage = 1
            }

            1 -> {
                // Stage 1: Sky shader only + fullscreen quad
                skyProg = GlShaders.createProgram(GlShaders.SKY_VERTEX, GlShaders.SKY_FRAGMENT)
                if (skyProg != 0) {
                    uSkyZenith = GLES30.glGetUniformLocation(skyProg, "uSkyZenith")
                    uSkyHorizon = GLES30.glGetUniformLocation(skyProg, "uSkyHorizon")
                    uSkySunColor = GLES30.glGetUniformLocation(skyProg, "uSunColor")
                    uSkySunScreenPos = GLES30.glGetUniformLocation(skyProg, "uSunScreenPos")
                    uSkyDustIntensity = GLES30.glGetUniformLocation(skyProg, "uDustIntensity")
                    uSkyTime = GLES30.glGetUniformLocation(skyProg, "uTime")
                } else {
                    notifyCoreShaderFailure("sky")
                }
                initSkyQuad()
                initStage = 2
            }

            2 -> {
                // Stage 2: Shadow + ShadowDepth + VFX shaders & lightweight geometric primitives
                shadowProg = GlShaders.createProgram(GlShaders.SHADOW_VERTEX, GlShaders.SHADOW_FRAGMENT)
                shadowDepthProg = GlShaders.createProgram(GlShaders.SHADOW_DEPTH_VERTEX, GlShaders.SHADOW_DEPTH_FRAGMENT)
                vfxProg = GlShaders.createProgram(GlShaders.VFX_VERTEX, GlShaders.VFX_FRAGMENT)
                vfxInstancedProg =
                    GlShaders.createProgram(
                        GlShaders.VFX_INSTANCED_VERTEX,
                        GlShaders.VFX_INSTANCED_FRAGMENT,
                    )
                vfxRibbonProg =
                    GlShaders.createProgram(
                        GlShaders.VFX_RIBBON_VERTEX,
                        GlShaders.VFX_RIBBON_FRAGMENT,
                    )
                cacheStage1Uniforms()
                boxMesh = MeshBuilders.createUnitBox()
                cylMesh = MeshBuilders.createCylinder(12)
                coneMesh = MeshBuilders.createCone(12)
                particleMesh = MeshBuilders.createIcosahedron()
                ringMesh = MeshBuilders.createFlatRing(0.76f, 32)
                shadowDiscMesh = MeshBuilders.createShadowDisc(20)
                initInstancedParticleBuffer()
                initMissileRibbonBuffers()
                initStage = 3
            }

            3 -> {
                // Stage 3: PBR Terrain shader + active map heightfield mesh + neutral fallback surface maps
                terrainProg = GlShaders.createProgram(GlShaders.TERRAIN_VERTEX, GlShaders.TERRAIN_FRAGMENT)
                if (terrainProg != 0) {
                    cacheStage2Uniforms()
                } else {
                    notifyCoreShaderFailure("terrain")
                }
                val map = simulation.selectedMap
                val seed = simulation.activeSeed
                loadedMap = map
                loadedSeed = seed
                TerrainHeightfield.activeMap = map
                TerrainHeightfield.activeSeed = seed
                texGround = createSolidFallbackTexture(map.fallbackGroundR, map.fallbackGroundG, map.fallbackGroundB)
                texCliff = createSolidFallbackTexture(map.fallbackCliffR, map.fallbackCliffG, map.fallbackCliffB)
                texGroundSurface = createSolidFallbackTexture(128, 128, 198)
                texCliffSurface = createSolidFallbackTexture(128, 128, 214)
                terrainMesh = MeshBuilders.createTerrainMesh(52, 56)
                initStage = 4
            }

            4 -> {
                // Stage 4: Entity + Static Scenery/Shadow PBR shaders + sculpted hull/boulder meshes + fallback surface maps
                entityProg = GlShaders.createProgram(GlShaders.ENTITY_VERTEX, GlShaders.ENTITY_FRAGMENT)
                if (entityProg != 0) {
                    entityLights = LightUniforms(entityProg)
                    uEntityModel = GLES30.glGetUniformLocation(entityProg, "uModel")
                    uEntityViewProj = GLES30.glGetUniformLocation(entityProg, "uViewProj")
                    uEntityLightViewProj = GLES30.glGetUniformLocation(entityProg, "uLightViewProj")
                    uEntityArmorTex = GLES30.glGetUniformLocation(entityProg, "uArmorTex")
                    uEntityArmorSurfaceTex = GLES30.glGetUniformLocation(entityProg, "uArmorSurfaceTex")
                    uEntityShadowMap = GLES30.glGetUniformLocation(entityProg, "uShadowMap")
                    uEntityShadowEnabled = GLES30.glGetUniformLocation(entityProg, "uShadowEnabled")
                    uEntityShadowTexelSize = GLES30.glGetUniformLocation(entityProg, "uShadowTexelSize")
                    uEntityAlbedo = GLES30.glGetUniformLocation(entityProg, "uAlbedo")
                    uEntityEmissive = GLES30.glGetUniformLocation(entityProg, "uEmissive")
                    uEntityMetallic = GLES30.glGetUniformLocation(entityProg, "uMetallic")
                    uEntityRoughness = GLES30.glGetUniformLocation(entityProg, "uRoughness")
                    uEntityTexMix = GLES30.glGetUniformLocation(entityProg, "uTexMix")
                    uEntityFacadeMode = GLES30.glGetUniformLocation(entityProg, "uFacadeMode")
                    uEntityFacadeParams = GLES30.glGetUniformLocation(entityProg, "uFacadeParams")
                    uEntityFacadeGlowColor = GLES30.glGetUniformLocation(entityProg, "uFacadeGlowColor")
                } else {
                    notifyCoreShaderFailure("entity")
                }

                staticEntityProg = GlShaders.createProgram(GlShaders.STATIC_ENTITY_VERTEX, GlShaders.STATIC_ENTITY_FRAGMENT)
                if (staticEntityProg != 0) {
                    staticEntityLights = LightUniforms(staticEntityProg)
                    uStaticEntityViewProj = GLES30.glGetUniformLocation(staticEntityProg, "uViewProj")
                    uStaticEntityLightViewProj = GLES30.glGetUniformLocation(staticEntityProg, "uLightViewProj")
                    uStaticEntityArmorTex = GLES30.glGetUniformLocation(staticEntityProg, "uArmorTex")
                    uStaticEntityArmorSurfaceTex = GLES30.glGetUniformLocation(staticEntityProg, "uArmorSurfaceTex")
                    uStaticEntityShadowMap = GLES30.glGetUniformLocation(staticEntityProg, "uShadowMap")
                    uStaticEntityShadowEnabled = GLES30.glGetUniformLocation(staticEntityProg, "uShadowEnabled")
                    uStaticEntityShadowTexelSize = GLES30.glGetUniformLocation(staticEntityProg, "uShadowTexelSize")
                } else {
                    notifyCoreShaderFailure("staticEntity")
                }

                staticShadowProg = GlShaders.createProgram(GlShaders.STATIC_SHADOW_VERTEX, GlShaders.STATIC_SHADOW_FRAGMENT)
                if (staticShadowProg != 0) {
                    uStaticShadowViewProj = GLES30.glGetUniformLocation(staticShadowProg, "uViewProj")
                }
                texArmor = createSolidFallbackTexture(88, 94, 102)
                texMech = createSolidFallbackTexture(62, 66, 74)
                texArmorSurface = createSolidFallbackTexture(128, 128, 104)
                texMechSurface = createSolidFallbackTexture(128, 128, 92)
                armoredHullMesh = MeshBuilders.createArmoredHull(8, 0.74f)
                boulderMesh = MeshBuilders.createBoulderMesh()
                initStage = 5
            }

            5 -> {
                // Stage 5: Shield + HDR/Bloom + Weather shaders, FBOs, instanced weather quad, baked static map meshes, async PBR decode
                shieldProg = GlShaders.createProgram(GlShaders.SHIELD_VERTEX, GlShaders.SHIELD_FRAGMENT)
                if (shieldProg != 0) {
                    uShieldModel = GLES30.glGetUniformLocation(shieldProg, "uModel")
                    uShieldViewProj = GLES30.glGetUniformLocation(shieldProg, "uViewProj")
                    uShieldCameraPos = GLES30.glGetUniformLocation(shieldProg, "uCameraPos")
                    uShieldColor = GLES30.glGetUniformLocation(shieldProg, "uShieldColor")
                    uShieldStrength = GLES30.glGetUniformLocation(shieldProg, "uShieldStrength")
                    uShieldTime = GLES30.glGetUniformLocation(shieldProg, "uTime")
                    uShieldNumRipples = GLES30.glGetUniformLocation(shieldProg, "uNumRipples")
                    uShieldRipples = GLES30.glGetUniformLocation(shieldProg, "uRipples")
                }

                bloomBrightProg = GlShaders.createProgram(GlShaders.POST_VERTEX, GlShaders.BLOOM_BRIGHT_FRAGMENT)
                if (bloomBrightProg != 0) {
                    uBrightSceneTex = GLES30.glGetUniformLocation(bloomBrightProg, "uSceneTex")
                    uBrightThreshold = GLES30.glGetUniformLocation(bloomBrightProg, "uThreshold")
                    uBrightKnee = GLES30.glGetUniformLocation(bloomBrightProg, "uKnee")
                }

                bloomBlurProg = GlShaders.createProgram(GlShaders.POST_VERTEX, GlShaders.BLOOM_BLUR_FRAGMENT)
                if (bloomBlurProg != 0) {
                    uBlurSourceTex = GLES30.glGetUniformLocation(bloomBlurProg, "uSourceTex")
                    uBlurTexelStep = GLES30.glGetUniformLocation(bloomBlurProg, "uTexelStep")
                }

                compositeProg = GlShaders.createProgram(GlShaders.POST_VERTEX, GlShaders.COMPOSITE_FRAGMENT)
                if (compositeProg != 0) {
                    uCompSceneTex = GLES30.glGetUniformLocation(compositeProg, "uSceneTex")
                    uCompBloomTex = GLES30.glGetUniformLocation(compositeProg, "uBloomTex")
                    uCompBloomStrength = GLES30.glGetUniformLocation(compositeProg, "uBloomStrength")
                }

                weatherProg = GlShaders.createProgram(GlShaders.WEATHER_PARTICLE_VERTEX, GlShaders.WEATHER_PARTICLE_FRAGMENT)
                if (weatherProg != 0) {
                    uWeatherViewProj = GLES30.glGetUniformLocation(weatherProg, "uViewProj")
                    uWeatherCamRight = GLES30.glGetUniformLocation(weatherProg, "uCamRight")
                    uWeatherCamUp = GLES30.glGetUniformLocation(weatherProg, "uCamUp")
                    uWeatherVel = GLES30.glGetUniformLocation(weatherProg, "uParticleVel")
                    uWeatherSize = GLES30.glGetUniformLocation(weatherProg, "uParticleSize")
                    uWeatherColor = GLES30.glGetUniformLocation(weatherProg, "uColor")
                    uWeatherAlpha = GLES30.glGetUniformLocation(weatherProg, "uAlpha")
                }
                sphereMesh = MeshBuilders.createSphere(12, 18)
                initShadowMapFbo()
                initHdrAndBloomFbos(viewportW, viewportH)
                initWeatherParticleMesh()

                val map = simulation.selectedMap
                if (loadedMap != map) {
                    terrainMesh?.release()
                    loadedMap = map
                    terrainMesh = MeshBuilders.createTerrainMesh(52, 56)
                }
                rebuildStaticMapMeshes(map)
                enqueueAsyncTextureDecode(texGround, texGroundSurface, map.groundTexRes)
                enqueueAsyncTextureDecode(texCliff, texCliffSurface, map.cliffTexRes)
                enqueueAsyncTextureDecode(texArmor, texArmorSurface, R.drawable.img_tex_armor_metal_1796816560847)
                enqueueAsyncTextureDecode(texMech, texMechSurface, R.drawable.img_tex_mech_chassis_1796818291758)
                lastFrameNanos = System.nanoTime()
                initStage = 6
            }
        }
    }

    private fun cacheStage1Uniforms() {
        if (vfxProg != 0) {
            uVfxModel = GLES30.glGetUniformLocation(vfxProg, "uModel")
            uVfxViewProj = GLES30.glGetUniformLocation(vfxProg, "uViewProj")
            uVfxCameraPos = GLES30.glGetUniformLocation(vfxProg, "uCameraPos")
            uVfxColor = GLES30.glGetUniformLocation(vfxProg, "uColor")
            uVfxAlpha = GLES30.glGetUniformLocation(vfxProg, "uAlpha")
            uVfxCoreGlow = GLES30.glGetUniformLocation(vfxProg, "uCoreGlow")
        }

        if (vfxInstancedProg != 0) {
            uVfxInstViewProj = GLES30.glGetUniformLocation(vfxInstancedProg, "uViewProj")
            uVfxInstCameraPos = GLES30.glGetUniformLocation(vfxInstancedProg, "uCameraPos")
        }
        if (vfxRibbonProg != 0) {
            uVfxRibbonViewProj = GLES30.glGetUniformLocation(vfxRibbonProg, "uViewProj")
        }

        if (shadowProg != 0) {
            uShadowModel = GLES30.glGetUniformLocation(shadowProg, "uModel")
            uShadowViewProj = GLES30.glGetUniformLocation(shadowProg, "uViewProj")
            uShadowOpacity = GLES30.glGetUniformLocation(shadowProg, "uOpacity")
        }

        if (shadowDepthProg != 0) {
            uShadowDepthModel = GLES30.glGetUniformLocation(shadowDepthProg, "uModel")
            uShadowDepthLightViewProj = GLES30.glGetUniformLocation(shadowDepthProg, "uLightViewProj")
        }
    }

    private fun cacheStage2Uniforms() {
        if (terrainProg == 0) return
        terrainLights = LightUniforms(terrainProg)
        uTerrainViewProj = GLES30.glGetUniformLocation(terrainProg, "uViewProj")
        uTerrainLightViewProj = GLES30.glGetUniformLocation(terrainProg, "uLightViewProj")
        uTerrainGroundTex = GLES30.glGetUniformLocation(terrainProg, "uGroundTex")
        uTerrainCliffTex = GLES30.glGetUniformLocation(terrainProg, "uCliffTex")
        uTerrainGroundSurfaceTex = GLES30.glGetUniformLocation(terrainProg, "uGroundSurfaceTex")
        uTerrainCliffSurfaceTex = GLES30.glGetUniformLocation(terrainProg, "uCliffSurfaceTex")
        uTerrainShadowMap = GLES30.glGetUniformLocation(terrainProg, "uShadowMap")
        uTerrainShadowEnabled = GLES30.glGetUniformLocation(terrainProg, "uShadowEnabled")
        uTerrainShadowTexelSize = GLES30.glGetUniformLocation(terrainProg, "uShadowTexelSize")
        uTerrainNumCraters = GLES30.glGetUniformLocation(terrainProg, "uNumCraters")
        uTerrainCraters = GLES30.glGetUniformLocation(terrainProg, "uCraters")
    }

    override fun onSurfaceChanged(
        gl: GL10?,
        width: Int,
        height: Int,
    ) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 46f, aspect, 0.5f, 180f)
        if (hasValidUnshakenInv) {
            Matrix.multiplyMM(unshakenViewProjMatrix, 0, projMatrix, 0, unshakenViewMatrix, 0)
            hasValidUnshakenInv = Matrix.invertM(invViewProjMatrix, 0, unshakenViewProjMatrix, 0)
        }
        if (initStage >= 6) {
            initHdrAndBloomFbos(viewportW, viewportH)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        simulation.drainPendingCommands()

        if (initStage < 6) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
            GLES30.glClearColor(0.05f, 0.06f, 0.09f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            advanceInitStage()
            if (initStage >= 2) {
                updateCamera(0.016f)
                drawSky()
                if (initStage >= 4) {
                    collectDynamicLights()
                    drawTerrain()
                }
            }
            return
        }

        // Live 3D Map / Theater & District Seed switching: release old GPU meshes, rebuild terrain + baked static meshes, and swap PBR textures
        val activeMap = simulation.selectedMap
        val activeSeed = simulation.activeSeed
        val mapChanged = loadedMap != activeMap
        val seedChanged = loadedSeed != activeSeed
        if (mapChanged || seedChanged) {
            releaseMapMeshes()
            loadedMap = activeMap
            loadedSeed = activeSeed
            TerrainHeightfield.activeMap = activeMap
            TerrainHeightfield.activeSeed = activeSeed
            terrainMesh = MeshBuilders.createTerrainMesh(52, 56)
            rebuildStaticMapMeshes(activeMap)
            if (mapChanged) {
                mapGeneration.incrementAndGet()
                enqueueAsyncTextureDecode(texGround, texGroundSurface, activeMap.groundTexRes)
                enqueueAsyncTextureDecode(texCliff, texCliffSurface, activeMap.cliffTexRes)
                if (!armorTexUploaded) {
                    enqueueAsyncTextureDecode(texArmor, texArmorSurface, R.drawable.img_tex_armor_metal_1796816560847)
                }
                if (!mechTexUploaded) {
                    enqueueAsyncTextureDecode(texMech, texMechSurface, R.drawable.img_tex_mech_chassis_1796818291758)
                }
            }
        }

        val currentContextGen = contextGeneration.get()
        val currentMapGen = mapGeneration.get()
        var uploadedCount = 0
        while (uploadedCount < 2) {
            val nextUpload = pendingTextureUploads.poll() ?: break
            if (nextUpload.contextGeneration != currentContextGen || nextUpload.mapGeneration != currentMapGen) {
                nextUpload.bitmap.recycle()
                continue
            }
            uploadBitmapToTexture(nextUpload.texId, nextUpload.bitmap)
            if (nextUpload.texId == texArmorSurface) armorTexUploaded = true
            if (nextUpload.texId == texMechSurface) mechTexUploaded = true
            nextUpload.bitmap.recycle()
            uploadedCount++
        }

        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now

        simulation.step(dt)

        updateCamera(dt)
        collectDynamicLights()

        // 1. Single-cascade 1024x1024 directional depth shadow map aligned with atmosphere.sunDir
        val atm = simulation.atmosphere
        ShadowMapMath.computeLightViewProj(
            atm.sunDirX,
            atm.sunDirY,
            atm.sunDirZ,
            lightViewMatrix,
            lightProjMatrix,
            lightViewProjMatrix,
        )
        if (shadowMapReady) {
            drawShadowMapPass()
        }

        // 2. Main linear HDR scene pass (with automatic fallback to default framebuffer if float FBO or post shaders unavailable)
        val useHdrPipeline = hdrReady && bloomBrightProg != 0 && bloomBlurProg != 0 && compositeProg != 0
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (useHdrPipeline) hdrFbo else 0)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        GLES30.glClearColor(0.05f, 0.06f, 0.09f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        drawSky()
        drawTerrain()
        drawContactShadows()
        drawEntitiesPass()
        drawShieldDome()
        drawVfxPass()
        drawWeatherParticlesPass()

        // 3. Half-resolution bright pass + 2-pass separable Gaussian blur + ACES filmic composite
        if (useHdrPipeline) {
            drawHdrBloomCompositePass()
        }
    }

    fun projectWorldToScreen(
        wx: Float,
        wy: Float,
        wz: Float,
        outNormXY: FloatArray,
    ): Boolean {
        scratchInputVec[0] = wx
        scratchInputVec[1] = wy
        scratchInputVec[2] = wz
        scratchInputVec[3] = 1f
        Matrix.multiplyMV(scratchClip, 0, viewProjMatrix, 0, scratchInputVec, 0)
        val w = scratchClip[3]
        if (w <= 0.1f) return false
        val nx = (scratchClip[0] / w) * 0.5f + 0.5f
        val ny = 0.5f - (scratchClip[1] / w) * 0.5f
        if (nx < -0.05f || nx > 1.05f || ny < -0.05f || ny > 1.05f) return false
        outNormXY[0] = nx
        outNormXY[1] = ny
        return true
    }

    /**
     * Converts screen pixel coordinates into a normalized world-space 3D ray using the
     * unshaken inverse view-projection matrix. Writes `[ox, oy, oz, dx, dy, dz]` into
     * [outRay] (length >= 6) with zero heap allocations.
     */
    fun screenToRay(
        screenX: Float,
        screenY: Float,
        outRay: FloatArray,
    ): Boolean {
        val w = viewportW
        val h = viewportH
        if (w <= 1 || h <= 1) return false

        if (!hasValidUnshakenInv) return false
        return RayPickingMath.unprojectScreenToRay(
            screenX = screenX,
            screenY = screenY,
            viewportW = w,
            viewportH = h,
            invViewProj = invViewProjMatrix,
            scratchNear = unprojectNear,
            scratchFar = unprojectFar,
            outRay = outRay,
        )
    }

    fun screenToTerrain(
        screenX: Float,
        screenY: Float,
        outHit: FloatArray,
    ): Boolean {
        if (!screenToRay(screenX, screenY, scratchRay)) return false
        return TerrainHeightfield.raycast(
            scratchRay[0],
            scratchRay[1],
            scratchRay[2],
            scratchRay[3],
            scratchRay[4],
            scratchRay[5],
            outHit,
        )
    }

    internal data class CameraPose(
        val eyeX: Float,
        val eyeY: Float,
        val eyeZ: Float,
        val targetX: Float,
        val targetY: Float,
        val targetZ: Float,
    )

    companion object {
        private const val TAG = "AtomStrikeRenderer"

        internal fun computeShowcaseCamera(
            worldTime: Float,
            armoryShowcaseActive: Boolean,
            reducedMotion: Boolean,
        ): CameraPose =
            if (armoryShowcaseActive) {
                val orbit = if (reducedMotion) 0f else worldTime * 0.35f
                CameraPose(
                    eyeX = 3.2f + sin(orbit) * 6.5f,
                    eyeY = 5.4f,
                    eyeZ = TerrainHeightfield.SILO_Z + 8.5f + cos(orbit) * 3.5f,
                    targetX = -1.8f,
                    targetY = 2.0f,
                    targetZ = TerrainHeightfield.SILO_Z - 0.5f,
                )
            } else {
                // Centered widescreen showcase framing the entire 3D city skyline, bridge, and nuclear silo
                val sway = if (reducedMotion) 0f else sin(worldTime * 0.20f)
                val cosY = if (reducedMotion) 1f else cos(worldTime * 0.16f)
                val cosZ = if (reducedMotion) 1f else cos(worldTime * 0.20f)
                CameraPose(
                    eyeX = sway * 5.6f,
                    eyeY = 10.6f + cosY * 0.9f,
                    eyeZ = 25.8f + cosZ * 1.4f,
                    targetX = 0f,
                    targetY = 2.8f,
                    targetZ = -4.5f,
                )
            }

        internal fun computeCameraShakeOffset(
            worldTime: Float,
            shake: Float,
            reducedMotion: Boolean,
        ): Pair<Float, Float> {
            if (reducedMotion || shake <= 0.01f) return 0f to 0f
            val shakeX = sin(worldTime * 63f) * shake * 0.65f
            val shakeY = cos(worldTime * 77f) * shake * 0.55f
            return shakeX to shakeY
        }
    }

    internal fun updateCamera(dt: Float) {
        val t = simulation.worldTime
        val reducedMotion = simulation.reducedMotionEnabled
        val isShowcase = simulation.phase == GamePhase.TITLE
        if (isShowcase) {
            val pose = computeShowcaseCamera(t, armoryShowcaseActive, reducedMotion)
            camEyeX = pose.eyeX
            camEyeY = pose.eyeY
            camEyeZ = pose.eyeZ
            camTargetX = pose.targetX
            camTargetY = pose.targetY
            camTargetZ = pose.targetZ
        } else {
            camEyeX = 0f
            camEyeY = 16.0f
            camEyeZ = 26.6f
            camTargetX = 0f
            camTargetY = 0.7f
            camTargetZ = -6.8f
        }

        val lerpK = (dt * 4.5f).coerceIn(0f, 1f)
        currentCamX += (camEyeX - currentCamX) * lerpK
        currentCamY += (camEyeY - currentCamY) * lerpK
        currentCamZ += (camEyeZ - currentCamZ) * lerpK
        currentLookX += (camTargetX - currentLookX) * lerpK
        currentLookY += (camTargetY - currentLookY) * lerpK
        currentLookZ += (camTargetZ - currentLookZ) * lerpK

        val (shakeX, shakeY) =
            computeCameraShakeOffset(
                t,
                simulation.cameraShake,
                reducedMotion || simulation.reducedFlashAndShake,
            )

        Matrix.setLookAtM(
            viewMatrix,
            0,
            currentCamX + shakeX,
            currentCamY + shakeY,
            currentCamZ,
            currentLookX + shakeX * 0.4f,
            currentLookY + shakeY * 0.4f,
            currentLookZ,
            0f,
            1f,
            0f,
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Maintain an unshaken view-projection inverse for stable touch unprojection
        Matrix.setLookAtM(
            unshakenViewMatrix,
            0,
            currentCamX,
            currentCamY,
            currentCamZ,
            currentLookX,
            currentLookY,
            currentLookZ,
            0f,
            1f,
            0f,
        )
        Matrix.multiplyMM(unshakenViewProjMatrix, 0, projMatrix, 0, unshakenViewMatrix, 0)
        hasValidUnshakenInv = Matrix.invertM(invViewProjMatrix, 0, unshakenViewProjMatrix, 0)
    }

    private fun collectDynamicLights() {
        var idx = 0

        fun pushLight(
            x: Float,
            y: Float,
            z: Float,
            rad: Float,
            r: Float,
            g: Float,
            b: Float,
        ) {
            if (idx >= 8) return
            lightPosRad[idx * 4] = x
            lightPosRad[idx * 4 + 1] = y
            lightPosRad[idx * 4 + 2] = z
            lightPosRad[idx * 4 + 3] = rad
            lightCol[idx * 3] = r
            lightCol[idx * 3 + 1] = g
            lightCol[idx * 3 + 2] = b
            idx++
        }

        val skin = simulation.selectedSkin
        pushLight(
            TerrainHeightfield.SILO_X,
            3.6f,
            TerrainHeightfield.SILO_Z,
            14.5f,
            skin.shieldR * 0.95f,
            skin.shieldG * 0.95f,
            skin.shieldB * 0.95f,
        )

        if (simulation.orbitalLaserActive) {
            val gy = TerrainHeightfield.getHeight(simulation.orbitalLaserX, simulation.orbitalLaserZ)
            pushLight(simulation.orbitalLaserX, gy + 2.4f, simulation.orbitalLaserZ, 24f, 1.4f, 2.2f, 2.8f)
        }

        for (ex in simulation.explosions) {
            if (idx >= 8) break
            val fade = (1f - ex.elapsed / ex.duration).coerceIn(0f, 1f)
            val power = if (ex.isNuke) 4.4f else 2.4f
            pushLight(
                ex.x,
                ex.y + 2.0f,
                ex.z,
                ex.maxRadius * 3.4f,
                ex.r * fade * power,
                ex.g * fade * power,
                ex.b * fade * power,
            )
        }

        for (m in simulation.missiles) {
            if (idx >= 8) break
            when (m.kind) {
                WarheadKind.CRYO -> pushLight(m.x, m.y, m.z, 14f, 0.35f, 1.55f, 2.0f)
                WarheadKind.RAIL -> pushLight(m.x, m.y, m.z, 14f, 1.7f, 0.55f, 2.0f)
                else -> pushLight(m.x, m.y, m.z, 15f, 1.9f, 1.2f, 0.32f)
            }
        }

        for (met in simulation.meteors) {
            if (idx >= 8) break
            pushLight(met.x, met.y, met.z, 16f, 2.0f, 0.62f, 0.18f)
        }

        // Subtle urban neon reflection lights along city avenues when light slots are free
        val activeMap = simulation.selectedMap
        if (activeMap.isCity && idx <= 6) {
            val pulse = 0.85f + 0.15f * sin(simulation.worldTime * 2.4f)
            pushLight(
                -13.0f,
                6.5f,
                -10.0f,
                22f,
                activeMap.neonR * 0.62f * pulse,
                activeMap.neonG * 0.62f * pulse,
                activeMap.neonB * 0.62f * pulse,
            )
            pushLight(13.0f, 6.5f, -16.0f, 22f, activeMap.neonR * 0.58f, activeMap.neonG * 0.58f, activeMap.neonB * 0.58f)
        }

        activeLightCount = idx
    }

    private fun drawSky() {
        if (skyProg == 0) return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProg)
        val atm = simulation.atmosphere
        GLES30.glUniform3f(uSkyZenith, atm.skyZenithR, atm.skyZenithG, atm.skyZenithB)
        GLES30.glUniform3f(uSkyHorizon, atm.skyHorizonR, atm.skyHorizonG, atm.skyHorizonB)
        GLES30.glUniform3f(uSkySunColor, atm.sunR, atm.sunG, atm.sunB)
        GLES30.glUniform2f(uSkySunScreenPos, 0.72f, 0.80f)
        GLES30.glUniform1f(uSkyDustIntensity, atm.dustIntensity)
        GLES30.glUniform1f(uSkyTime, simulation.worldTime)

        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun drawTerrain() {
        if (terrainProg == 0) return
        val lights = terrainLights ?: return
        GLES30.glUseProgram(terrainProg)
        GLES30.glUniformMatrix4fv(uTerrainViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(uTerrainLightViewProj, 1, false, lightViewProjMatrix, 0)
        bindLightingUniforms(lights)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texGround)
        GLES30.glUniform1i(uTerrainGroundTex, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCliff)
        GLES30.glUniform1i(uTerrainCliffTex, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texGroundSurface)
        GLES30.glUniform1i(uTerrainGroundSurfaceTex, 2)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCliffSurface)
        GLES30.glUniform1i(uTerrainCliffSurfaceTex, 3)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glUniform1i(uTerrainShadowMap, 4)
        GLES30.glUniform1f(uTerrainShadowEnabled, if (shadowMapReady) 1f else 0f)
        val invShadow = 1f / ShadowMapMath.SHADOW_MAP_SIZE.toFloat()
        GLES30.glUniform2f(uTerrainShadowTexelSize, invShadow, invShadow)

        val numCraters = simulation.craters.size.coerceAtMost(14)
        for (i in 0 until numCraters) {
            val c = simulation.craters[i]
            craterUniforms[i * 4] = c.x
            craterUniforms[i * 4 + 1] = c.z
            craterUniforms[i * 4 + 2] = c.radius
            craterUniforms[i * 4 + 3] = c.heat
        }
        GLES30.glUniform1i(uTerrainNumCraters, numCraters)
        if (numCraters > 0) {
            GLES30.glUniform4fv(uTerrainCraters, numCraters, craterUniforms, 0)
        }

        terrainMesh?.draw()
    }

    internal fun releaseMapMeshes() {
        terrainMesh?.release()
        terrainMesh = null
        staticCliffMesh?.release()
        staticCliffMesh = null
        staticArmorMesh?.release()
        staticArmorMesh = null
        staticShadowMesh?.release()
        staticShadowMesh = null
    }

    private fun rebuildStaticMapMeshes(map: BattleMap) {
        val props = simulation.canyonProps.toList()
        val baked = StaticSceneryBaker.bakeMap(props, map)
        staticCliffMesh = baked.cliffBuilder.build()
        staticArmorMesh = baked.armorBuilder.build()
        staticShadowMesh = baked.shadowBuilder.build()
    }

    private fun drawShadowMapPass() {
        if (shadowDepthProg == 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, ShadowMapMath.SHADOW_MAP_SIZE, ShadowMapMath.SHADOW_MAP_SIZE)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2.0f, 4.0f)

        GLES30.glUseProgram(shadowDepthProg)
        GLES30.glUniformMatrix4fv(uShadowDepthLightViewProj, 1, false, lightViewProjMatrix, 0)

        shadowDepthPass = true
        try {
            // Static baked scenery meshes already hold world-space positions at attribute location 0
            if (staticCliffMesh != null || staticArmorMesh != null) {
                Matrix.setIdentityM(modelMatrix, 0)
                GLES30.glUniformMatrix4fv(uShadowDepthModel, 1, false, modelMatrix, 0)
                staticCliffMesh?.draw()
                staticArmorMesh?.draw()
            }
            drawAllEntityGeometry()
        } finally {
            shadowDepthPass = false
            GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
            GLES30.glColorMask(true, true, true, true)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
        }
    }

    /**
     * Soft dark radial contact discs: when directional shadow mapping is active, kept only as faint
     * ground cues under high-altitude aerial units; falls back to full contact shadows if shadow FBO failed.
     */
    private fun drawContactShadows() {
        if (shadowProg == 0 && (shadowMapReady || staticShadowProg == 0)) return
        withBlendPass(GLES30.GL_ONE_MINUS_SRC_ALPHA) {
            fun drawShadowAt(
                x: Float,
                y: Float,
                z: Float,
                radius: Float,
                opacity: Float,
            ) {
                setTransform(x, y + 0.06f, z, 0f, radius, 1f, radius)
                GLES30.glUniformMatrix4fv(uShadowModel, 1, false, modelMatrix, 0)
                GLES30.glUniform1f(uShadowOpacity, opacity)
                shadowDiscMesh.draw()
            }

            if (shadowMapReady) {
                if (shadowProg == 0) return@withBlendPass
                // Keep faint contact discs only under high-altitude aerial units (0 TerrainHeightfield.getHeight calls)
                var boundShadowProg = false
                for (e in simulation.enemies) {
                    if (e.archetype.isAerial) {
                        if (!boundShadowProg) {
                            GLES30.glUseProgram(shadowProg)
                            GLES30.glUniformMatrix4fv(uShadowViewProj, 1, false, viewProjMatrix, 0)
                            boundShadowProg = true
                        }
                        drawShadowAt(e.x, e.groundY, e.z, 1.9f, 0.24f)
                    }
                }
                return@withBlendPass
            }

            // Fallback path when GPU driver rejects depth shadow FBO:
            // 1. Single batched draw call for all static map scenery props + silo bunker shadow
            if (staticShadowProg != 0) {
                staticShadowMesh?.let { mesh ->
                    GLES30.glUseProgram(staticShadowProg)
                    GLES30.glUniformMatrix4fv(uStaticShadowViewProj, 1, false, viewProjMatrix, 0)
                    mesh.draw()
                }
            }

            // 2. Dynamic entities reuse cached terrain heights (0 TerrainHeightfield.getHeight calls per frame)
            if (shadowProg != 0 &&
                (simulation.enemies.isNotEmpty() || simulation.fuelDepots.isNotEmpty() || simulation.supplyPods.isNotEmpty())
            ) {
                GLES30.glUseProgram(shadowProg)
                GLES30.glUniformMatrix4fv(uShadowViewProj, 1, false, viewProjMatrix, 0)

                // Enemies (aerial drones cast softer shadow on the ground far below them)
                for (e in simulation.enemies) {
                    val r =
                        when (e.archetype) {
                            EnemyArchetype.ARACHNID -> 1.5f
                            EnemyArchetype.IRONCLAD -> 2.1f
                            EnemyArchetype.VIPER -> 1.9f
                            EnemyArchetype.MORTAR -> 2.3f
                            EnemyArchetype.COLOSSUS -> 4.6f
                        }
                    val op = if (e.archetype.isAerial) 0.34f else 0.58f
                    val groundY = if (e.archetype.isAerial) e.groundY else e.y
                    drawShadowAt(e.x, groundY, e.z, r, op)
                }
                // Fuel depots & supply pods (static prop shadows are baked into staticShadowMesh)
                for (depot in simulation.fuelDepots) drawShadowAt(depot.x, depot.y, depot.z, 1.85f, 0.52f)
                for (pod in simulation.supplyPods) drawShadowAt(pod.x, pod.groundY, pod.z, 1.75f, if (pod.landed) 0.55f else 0.32f)
            }
        }
    }

    private fun drawEntitiesPass() {
        val invShadow = 1f / ShadowMapMath.SHADOW_MAP_SIZE.toFloat()

        // 0. Baked Static Scenery Pass (at most 2 draw calls: 1 texCliff + 1 texArmor)
        val staticLights = staticEntityLights
        if (staticEntityProg != 0 && staticLights != null && (staticCliffMesh != null || staticArmorMesh != null)) {
            GLES30.glUseProgram(staticEntityProg)
            GLES30.glUniformMatrix4fv(uStaticEntityViewProj, 1, false, viewProjMatrix, 0)
            GLES30.glUniformMatrix4fv(uStaticEntityLightViewProj, 1, false, lightViewProjMatrix, 0)
            bindLightingUniforms(staticLights)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
            GLES30.glUniform1i(uStaticEntityShadowMap, 2)
            GLES30.glUniform1f(uStaticEntityShadowEnabled, if (shadowMapReady) 1f else 0f)
            GLES30.glUniform2f(uStaticEntityShadowTexelSize, invShadow, invShadow)

            GLES30.glUniform1i(uStaticEntityArmorTex, 0)
            GLES30.glUniform1i(uStaticEntityArmorSurfaceTex, 1)

            staticCliffMesh?.let { mesh ->
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCliff)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCliffSurface)
                mesh.draw()
            }
            staticArmorMesh?.let { mesh ->
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texArmor)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texArmorSurface)
                mesh.draw()
            }
        }

        if (entityProg == 0) return
        val lights = entityLights ?: return
        GLES30.glUseProgram(entityProg)
        GLES30.glUniformMatrix4fv(uEntityViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(uEntityLightViewProj, 1, false, lightViewProjMatrix, 0)
        bindLightingUniforms(lights)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glUniform1i(uEntityShadowMap, 2)
        GLES30.glUniform1f(uEntityShadowEnabled, if (shadowMapReady) 1f else 0f)
        GLES30.glUniform2f(uEntityShadowTexelSize, invShadow, invShadow)
        GLES30.glUniform1f(uEntityFacadeMode, 0f)

        drawAllEntityGeometry()
    }

    private fun bindEntityMaterialTextures(
        diffuseTex: Int,
        surfaceTex: Int,
    ) {
        if (shadowDepthPass) return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, diffuseTex)
        GLES30.glUniform1i(uEntityArmorTex, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, surfaceTex)
        GLES30.glUniform1i(uEntityArmorSurfaceTex, 1)
    }

    private fun drawAllEntityGeometry() {
        // 1. Theater Environmental Dressing (Skyscrapers with procedural window facade, Crystals, Lava Vents, Ruins, Boulders)
        bindEntityMaterialTextures(texCliff, texCliffSurface)
        val bMap = simulation.selectedMap
        for (prop in simulation.canyonProps) {
            when (prop.kind) {
                PropKind.SKYSCRAPER -> drawSkyscraperDynamicBeacon(prop)
                PropKind.LAVA_VENT -> drawLavaVent(prop)
                PropKind.ANCIENT_RUIN -> drawAncientRuinDynamicRune(prop)
                PropKind.EMPIRE_SPIRE -> drawEmpireSpire(prop, bMap)
                PropKind.BIG_BEN_TOWER -> drawBigBenTower(prop, bMap)
                else -> Unit
            }
        }

        // 2. Dynamic time-dependent scenery sub-parts & lattice landmarks using texArmor + Nuclear Silo
        bindEntityMaterialTextures(texArmor, texArmorSurface)
        for (prop in simulation.canyonProps) {
            when (prop.kind) {
                PropKind.RADAR_TOWER -> drawRadarTowerDynamic(prop)
                PropKind.BRIDGE_ARCH -> drawBridgeArchDynamicBeacons(prop, bMap)
                PropKind.INDUSTRIAL_STACK -> drawIndustrialStackDynamic(prop)
                PropKind.TOKYO_TOWER -> drawTokyoTower(prop, bMap)
                PropKind.EIFFEL_TOWER -> drawEiffelTower(prop, bMap)
                else -> Unit
            }
        }
        drawNuclearSilo()

        // 3. Robotic Invaders, Bosses, Fuel Depots, Supply Pods & Missiles (High-tech carbon-weave mech chassis texture)
        bindEntityMaterialTextures(texMech, texMechSurface)
        for (e in simulation.enemies) drawEnemy(e)
        for (depot in simulation.fuelDepots) drawFuelDepot(depot.x, depot.y, depot.z, depot.pulsePhase)
        for (pod in simulation.supplyPods) drawSupplyPod(pod.x, pod.y, pod.z, pod.landed, pod.pulsePhase)
        for (m in simulation.missiles) drawMissile(m)

        for (met in simulation.meteors) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, met.x, met.y, met.z)
            Matrix.rotateM(modelMatrix, 0, simulation.worldTime * 180f, 1f, 0.7f, 0.4f)
            Matrix.scaleM(modelMatrix, 0, 1.05f, 0.88f, 1.15f)
            drawMeshPbr(boulderMesh, 0.25f, 0.12f, 0.08f, 2.4f, 0.72f, 0.14f, 0.2f, 0.75f, 0.4f)
        }
    }

    private fun cityNeonColor(
        map: BattleMap,
        variant: Int,
    ): Triple<Float, Float, Float> = StaticSceneryBaker.cityNeonColor(map, variant)

    private fun drawSkyscraperDynamicBeacon(prop: CanyonProp) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val h = prop.scaleY
        val podiumH = h * 0.16f
        val shaftH = h * 0.68f
        val crownH = h * 0.18f
        val spireBaseY = y + podiumH + shaftH + crownH
        val spireH = 3.2f + (prop.accentVariant % 3) * 1.4f
        val blink = if (sin(simulation.worldTime * 3.8f + x * 0.3f + z * 0.2f) > 0.1f) 3.0f else 0.35f
        setTransform(x, spireBaseY + spireH + 0.15f, z, 0f, 0.38f, 0.38f, 0.38f)
        drawMeshPbr(sphereMesh, 1.0f, 0.18f, 0.22f, blink, blink * 0.15f, blink * 0.18f, 0.1f, 0.2f, 0f)
    }

    private fun drawBridgeArchDynamicBeacons(
        prop: CanyonProp,
        map: BattleMap,
    ) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val halfSpan = 13.5f * prop.scaleX
        val towerH = 18.5f * prop.scaleY
        val rad = Math.toRadians(prop.yawDeg.toDouble()).toFloat()
        val cosA = cos(rad)
        val sinA = sin(rad)
        val (nr, ng, nb) = StaticSceneryBaker.cityNeonColor(map, prop.accentVariant)

        for (side in floatArrayOf(-1f, 1f)) {
            val px = x + cosA * side * halfSpan
            val pz = z - sinA * side * halfSpan
            val blink = if (sin(simulation.worldTime * 4.2f + side) > 0f) 2.8f else 0.4f
            setTransform(px, y + towerH + 0.45f, pz, 0f, 0.48f, 0.48f, 0.48f)
            drawMeshPbr(sphereMesh, nr, ng, nb, nr * blink, ng * blink, nb * blink, 0.1f, 0.2f, 0f)
        }
    }

    private fun drawIndustrialStackDynamic(prop: CanyonProp) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val h = 11.5f * prop.scaleY
        val pulse = 0.72f + 0.28f * sin(simulation.worldTime * 3.2f + x)
        // Glowing furnace hazard ring + molten exhaust crown
        setTransform(x, y + 2.4f + h * 0.78f, z, 0f, 1.75f * prop.scaleX, 0.42f, 1.75f * prop.scaleZ)
        drawMeshPbr(cylMesh, 1.0f, 0.42f, 0.10f, 2.4f * pulse, 0.85f * pulse, 0.16f, 0.2f, 0.25f, 0f)
        setTransform(x, y + 2.4f + h + 0.25f, z, 0f, 1.25f * prop.scaleX, 0.65f, 1.25f * prop.scaleZ)
        drawMeshPbr(sphereMesh, 1.0f, 0.48f, 0.12f, 2.8f * pulse, 1.0f * pulse, 0.20f, 0.1f, 0.2f, 0f)
    }

    private fun drawLavaVent(prop: CanyonProp) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val pulse = 0.70f + 0.30f * sin(simulation.worldTime * 3.8f + x * 0.5f)
        // Dark volcanic basalt cone
        setTransform(x, y + prop.scaleY * 0.42f, z, prop.yawDeg, prop.scaleX, prop.scaleY, prop.scaleZ)
        drawMeshPbr(armoredHullMesh, 0.18f, 0.15f, 0.14f, 0.22f * pulse, 0.05f, 0.01f, 0.15f, 0.85f, 0.92f)
        // Glowing molten magma crater core
        setTransform(x, y + prop.scaleY * 0.84f, z, 0f, prop.scaleX * 0.56f, prop.scaleY * 0.32f, prop.scaleZ * 0.56f)
        drawMeshPbr(sphereMesh, 1.0f, 0.38f, 0.08f, 3.2f * pulse, 0.95f * pulse, 0.16f, 0.1f, 0.2f, 0f)
    }

    private fun drawAncientRuinDynamicRune(prop: CanyonProp) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val w = prop.scaleX
        val h = prop.scaleY
        val d = prop.scaleZ
        val pulse = 0.72f + 0.28f * sin(simulation.worldTime * 2.5f + z * 0.3f)
        // Glowing emerald bio-rune energy band
        setTransform(x, y + 1.0f + h * 0.56f, z, prop.yawDeg, w * 0.84f, 0.32f, d * 0.84f)
        drawMeshPbr(boxMesh, 0.20f, 1.0f, 0.62f, 0.35f * pulse, 2.4f * pulse, 1.35f * pulse, 0.2f, 0.2f, 0f)
    }

    private fun drawRadarTowerDynamic(prop: CanyonProp) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        // Rotating radar dish bar
        val spin = simulation.worldTime * 48f + prop.yawDeg
        setTransform(x, y + 6.3f, z, spin, 2.8f, 0.65f, 0.35f)
        drawMeshPbr(boxMesh, 0.56f, 0.58f, 0.62f, 0f, 0f, 0f, 0.85f, 0.28f, 0.8f)
        // Blinking crimson aviation warning beacon at tip
        val blink = if (sin(simulation.worldTime * 4.5f + x) > 0.2f) 2.8f else 0.2f
        setTransform(x, y + 6.95f, z, 0f, 0.32f, 0.32f, 0.32f)
        drawMeshPbr(sphereMesh, 1.0f, 0.15f, 0.18f, blink, blink * 0.12f, blink * 0.12f, 0.1f, 0.2f, 0f)
    }

    /** New York — Empire Spire: stepped Art Deco limestone-and-steel skyscraper with illuminated crown & needle. */
    private fun drawEmpireSpire(
        prop: CanyonProp,
        map: BattleMap,
    ) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val w = prop.scaleX
        val h = prop.scaleY
        val d = prop.scaleZ
        val (nr, ng, nb) = cityNeonColor(map, 0)

        // Wide Art Deco base podium
        val baseH = h * 0.18f
        setTransform(x, y + baseH * 0.5f, z, prop.yawDeg, w * 1.16f, baseH, d * 1.12f)
        drawMeshPbr(boxMesh, 0.42f, 0.46f, 0.54f, 0.04f, 0.08f, 0.12f, 0.62f, 0.42f, 0.84f)

        // Lower main shaft
        val tier1H = h * 0.38f
        setTransform(x, y + baseH + tier1H * 0.5f, z, prop.yawDeg, w * 0.88f, tier1H, d * 0.86f)
        drawMeshPbr(boxMesh, 0.54f, 0.58f, 0.66f, nr * 0.14f, ng * 0.14f, nb * 0.18f, 0.72f, 0.30f, 0.92f)

        // Mid Art Deco setback
        val tier2H = h * 0.20f
        val tier2Base = y + baseH + tier1H
        setTransform(x, tier2Base + tier2H * 0.5f, z, prop.yawDeg, w * 0.62f, tier2H, d * 0.62f)
        drawMeshPbr(boxMesh, 0.62f, 0.66f, 0.74f, nr * 0.20f, ng * 0.20f, nb * 0.24f, 0.78f, 0.26f, 0.88f)

        // Illuminated crown lantern & observation deck band
        val crownH = h * 0.10f
        val crownBase = tier2Base + tier2H
        setTransform(x, crownBase + crownH * 0.5f, z, prop.yawDeg, w * 0.38f, crownH, d * 0.38f)
        drawMeshPbr(boxMesh, 0.78f, 0.84f, 0.92f, nr * 1.5f, ng * 1.5f, nb * 1.6f, 0.85f, 0.22f, 0.40f)

        // Twin glowing Art Deco setback trim rings
        setTransform(x, tier2Base + 0.2f, z, prop.yawDeg, w * 0.92f, 0.42f, d * 0.90f)
        drawMeshPbr(boxMesh, nr, ng, nb, nr * 2.4f, ng * 2.4f, nb * 2.4f, 0.2f, 0.2f, 0f)
        setTransform(x, crownBase + crownH, z, prop.yawDeg, w * 0.42f, 0.38f, d * 0.42f)
        drawMeshPbr(boxMesh, nr, ng, nb, nr * 2.8f, ng * 2.8f, nb * 2.8f, 0.2f, 0.2f, 0f)

        // Tapered Art Deco mooring mast + broadcast needle + beacon
        val needleBase = crownBase + crownH
        val needleH = h * 0.24f
        setTransform(x, needleBase + needleH * 0.5f, z, 0f, 0.42f, needleH, 0.42f)
        drawMeshPbr(coneMesh, 0.82f, 0.86f, 0.92f, nr * 0.6f, ng * 0.6f, nb * 0.8f, 0.90f, 0.20f, 0.25f)

        val pulse = 1.6f + 1.4f * sin(simulation.worldTime * 3.6f)
        setTransform(x, needleBase + needleH + 0.35f, z, 0f, 0.52f, 0.52f, 0.52f)
        drawMeshPbr(sphereMesh, nr, ng, nb, nr * pulse, ng * pulse, nb * pulse, 0.1f, 0.2f, 0f)
    }

    /** Tokyo — Tokyo Tower: vermilion-and-white splayed lattice tower with dual glowing observation decks. */
    private fun drawTokyoTower(
        prop: CanyonProp,
        map: BattleMap,
    ) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val w = prop.scaleX
        val h = prop.scaleY
        val halfFoot = w * 0.42f
        val deck1Y = y + h * 0.42f
        val deck2Y = y + h * 0.72f
        val pulse = 0.82f + 0.18f * sin(simulation.worldTime * 3.2f)

        // Four angled vermilion steel legs converging toward the main observation deck
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(-1f, 1f)) {
                setTransform(
                    x + sx * halfFoot * 0.62f,
                    y + h * 0.22f,
                    z + sz * halfFoot * 0.62f,
                    prop.yawDeg,
                    w * 0.16f,
                    h * 0.48f,
                    w * 0.16f,
                    pitchDeg = -sz * 13f,
                    rollDeg = sx * 13f,
                )
                drawMeshPbr(boxMesh, 0.94f, 0.26f, 0.14f, 0.42f * pulse, 0.10f * pulse, 0.04f, 0.76f, 0.34f, 0.45f)
            }
        }

        // Main observation deck (white & warm amber illuminated collar)
        setTransform(x, deck1Y, z, prop.yawDeg, w * 0.58f, h * 0.08f, w * 0.58f)
        drawMeshPbr(boxMesh, 0.96f, 0.94f, 0.90f, 1.35f * pulse, 0.78f * pulse, 0.28f * pulse, 0.55f, 0.28f, 0.35f)

        // Upper tapered vermilion/white lattice shaft
        val upperH = h * 0.30f
        setTransform(x, deck1Y + upperH * 0.5f, z, prop.yawDeg, w * 0.28f, upperH, w * 0.28f)
        drawMeshPbr(coneMesh, 0.96f, 0.30f, 0.16f, 0.48f * pulse, 0.14f * pulse, 0.06f, 0.80f, 0.32f, 0.40f)

        // Top observation deck
        setTransform(x, deck2Y, z, prop.yawDeg, w * 0.30f, h * 0.06f, w * 0.30f)
        drawMeshPbr(boxMesh, 0.98f, 0.96f, 0.92f, 1.5f * pulse, 0.92f * pulse, 0.34f * pulse, 0.55f, 0.25f, 0.30f)

        // Tall white-and-vermilion broadcast antenna spire + beacon
        val spireH = h * 0.28f
        setTransform(x, deck2Y + spireH * 0.5f, z, 0f, 0.38f, spireH, 0.38f)
        drawMeshPbr(cylMesh, 0.96f, 0.94f, 0.92f, 0.35f, 0.20f, 0.12f, 0.88f, 0.24f, 0.25f)

        val blink = if (sin(simulation.worldTime * 4.2f) > 0f) 3.2f else 0.6f
        setTransform(x, deck2Y + spireH + 0.35f, z, 0f, 0.55f, 0.55f, 0.55f)
        drawMeshPbr(sphereMesh, 1.0f, 0.26f, 0.18f, blink, blink * 0.24f, blink * 0.12f, 0.1f, 0.2f, 0f)
    }

    /** London — Elizabeth Tower (Big Ben): Gothic sandstone clock tower with illuminated 4-sided clock face & spire. */
    private fun drawBigBenTower(
        prop: CanyonProp,
        map: BattleMap,
    ) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val w = prop.scaleX
        val h = prop.scaleY
        val d = prop.scaleZ
        val pulse = 0.88f + 0.12f * sin(simulation.worldTime * 2.2f)

        // Reinforced Westminster stone plinth
        val plinthH = h * 0.12f
        setTransform(x, y + plinthH * 0.5f, z, prop.yawDeg, w * 1.18f, plinthH, d * 1.18f)
        drawMeshPbr(boxMesh, 0.46f, 0.42f, 0.36f, 0f, 0f, 0f, 0.25f, 0.72f, 0.90f)

        // Main Gothic sandstone clock shaft
        val shaftH = h * 0.52f
        val shaftBase = y + plinthH
        setTransform(x, shaftBase + shaftH * 0.5f, z, prop.yawDeg, w * 0.86f, shaftH, d * 0.86f)
        drawMeshPbr(boxMesh, 0.68f, 0.60f, 0.46f, 0.12f, 0.09f, 0.05f, 0.30f, 0.62f, 0.92f)

        // Glowing 4-sided clock chamber (warm gilded ivory light)
        val clockH = h * 0.14f
        val clockBase = shaftBase + shaftH
        setTransform(x, clockBase + clockH * 0.5f, z, prop.yawDeg, w * 0.94f, clockH, d * 0.94f)
        drawMeshPbr(boxMesh, 0.98f, 0.88f, 0.62f, 1.9f * pulse, 1.45f * pulse, 0.62f * pulse, 0.35f, 0.28f, 0.30f)

        // Belfry gallery collar
        val belfryBase = clockBase + clockH
        setTransform(x, belfryBase + h * 0.03f, z, prop.yawDeg, w * 0.78f, h * 0.06f, d * 0.78f)
        drawMeshPbr(boxMesh, 0.42f, 0.38f, 0.34f, 0.08f, 0.06f, 0.04f, 0.45f, 0.55f, 0.75f)

        // Steep Gothic slate spire roof + gilded finial beacon
        val spireH = h * 0.24f
        setTransform(x, belfryBase + h * 0.06f + spireH * 0.5f, z, prop.yawDeg + 45f, w * 0.72f, spireH, d * 0.72f)
        drawMeshPbr(coneMesh, 0.26f, 0.30f, 0.34f, 0.04f, 0.05f, 0.06f, 0.65f, 0.38f, 0.55f)

        setTransform(x, belfryBase + h * 0.06f + spireH + 0.4f, z, 0f, 0.50f, 0.50f, 0.50f)
        drawMeshPbr(sphereMesh, 1.0f, 0.82f, 0.32f, 2.4f * pulse, 1.75f * pulse, 0.55f * pulse, 0.1f, 0.2f, 0f)
    }

    /** Paris — Eiffel Tower: 4-legged wrought-iron lattice arch base, dual champagne-lit decks, and tapered spire. */
    private fun drawEiffelTower(
        prop: CanyonProp,
        map: BattleMap,
    ) {
        val x = prop.x
        val y = prop.y
        val z = prop.z
        val w = prop.scaleX
        val h = prop.scaleY
        val halfFoot = w * 0.46f
        val deck1Y = y + h * 0.26f
        val deck2Y = y + h * 0.52f
        val shimmer = 0.84f + 0.16f * sin(simulation.worldTime * 4.0f)

        // Four sweeping splayed wrought-iron legs
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(-1f, 1f)) {
                setTransform(
                    x + sx * halfFoot * 0.66f,
                    y + h * 0.14f,
                    z + sz * halfFoot * 0.66f,
                    prop.yawDeg,
                    w * 0.17f,
                    h * 0.32f,
                    w * 0.17f,
                    pitchDeg = -sz * 18f,
                    rollDeg = sx * 18f,
                )
                drawMeshPbr(boxMesh, 0.38f, 0.34f, 0.30f, 0.22f * shimmer, 0.16f * shimmer, 0.06f, 0.82f, 0.36f, 0.55f)
            }
        }

        // First-level viewing deck with champagne golden floodlights
        setTransform(x, deck1Y, z, prop.yawDeg, w * 0.72f, h * 0.055f, w * 0.72f)
        drawMeshPbr(boxMesh, 0.56f, 0.48f, 0.36f, 1.35f * shimmer, 0.98f * shimmer, 0.36f * shimmer, 0.72f, 0.30f, 0.45f)

        // Mid-section converging lattice legs
        val midH = h * 0.26f
        setTransform(x, deck1Y + midH * 0.5f, z, prop.yawDeg, w * 0.48f, midH, w * 0.48f)
        drawMeshPbr(coneMesh, 0.40f, 0.36f, 0.32f, 0.32f * shimmer, 0.24f * shimmer, 0.09f, 0.80f, 0.36f, 0.55f)

        // Second-level observation deck
        setTransform(x, deck2Y, z, prop.yawDeg, w * 0.40f, h * 0.05f, w * 0.40f)
        drawMeshPbr(boxMesh, 0.62f, 0.54f, 0.40f, 1.55f * shimmer, 1.15f * shimmer, 0.42f * shimmer, 0.72f, 0.28f, 0.40f)

        // Slender tapered upper tower + summit spire
        val upperH = h * 0.46f
        setTransform(x, deck2Y + upperH * 0.5f, z, prop.yawDeg, w * 0.26f, upperH, w * 0.26f)
        drawMeshPbr(coneMesh, 0.46f, 0.42f, 0.36f, 0.46f * shimmer, 0.34f * shimmer, 0.14f, 0.84f, 0.32f, 0.45f)

        // Parisian summit searchlight beacon
        val beacon = 2.0f + 1.4f * sin(simulation.worldTime * 3.4f)
        setTransform(x, deck2Y + upperH + 0.35f, z, 0f, 0.56f, 0.56f, 0.56f)
        drawMeshPbr(sphereMesh, 1.0f, 0.90f, 0.55f, beacon, beacon * 0.82f, beacon * 0.42f, 0.1f, 0.2f, 0f)
    }

    private fun drawNuclearSilo() {
        val sx = TerrainHeightfield.SILO_X
        val sz = TerrainHeightfield.SILO_Z
        val skin = simulation.selectedSkin
        val ship = simulation.selectedShip
        val recoil = simulation.siloRecoil

        when (ship) {
            DefenseShip.VANGUARD_SILO -> drawVanguardSilo(sx, sz, skin, recoil)
            DefenseShip.VALKYRIE_GUNSHIP -> drawValkyrieGunship(sx, sz, skin, recoil)
            DefenseShip.AEGIS_CRUISER -> drawAegisCruiser(sx, sz, skin, recoil)
            DefenseShip.TITAN_DREADNOUGHT -> drawTitanDreadnought(sx, sz, skin, recoil)
        }
    }

    private fun drawVanguardSilo(
        sx: Float,
        sz: Float,
        skin: SiloSkin,
        recoil: Float,
    ) {
        // Massive octagonal reinforced armored bunker base
        setTransform(sx, 0.48f, sz, 0f, 6.2f, 0.96f, 6.2f)
        drawMeshPbr(armoredHullMesh, skin.armorR * 0.65f, skin.armorG * 0.65f, skin.armorB * 0.68f, 0f, 0f, 0f, skin.metallic, 0.48f, 0.9f)

        // Upper beveled octagonal silo bastion
        setTransform(sx, 1.55f, sz, 0f, 4.1f, 1.65f, 4.1f)
        drawMeshPbr(armoredHullMesh, skin.armorR, skin.armorG, skin.armorB, 0f, 0f, 0f, skin.metallic, skin.roughness, 0.95f)

        // Gleaming Nuclear ICBM Warhead visibly primed inside launch bay (drops on recoil!)
        val icbmY = 2.85f - recoil * 0.95f
        setTransform(sx, icbmY, sz, 0f, 1.25f, 1.75f, 1.25f)
        drawMeshPbr(cylMesh, 0.72f, 0.74f, 0.78f, skin.trimR * 0.15f, skin.trimG * 0.15f, skin.trimB * 0.15f, 0.92f, 0.20f, 0.65f)
        setTransform(sx, icbmY + 1.45f, sz, 0f, 1.25f, 1.25f, 1.25f)
        drawMeshPbr(
            coneMesh,
            skin.trimR,
            skin.trimG,
            skin.trimB,
            skin.trimR * 0.35f,
            skin.trimG * 0.35f,
            skin.trimB * 0.35f,
            0.90f,
            0.18f,
            0.45f,
        )

        // Twin armored blast bay buttresses that open slightly during salvo recoil
        val doorSpread = 1.25f + recoil * 0.32f
        setTransform(sx - doorSpread, 1.95f, sz, 0f, 1.05f, 2.35f, 2.45f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.82f,
            skin.armorG * 0.82f,
            skin.armorB * 0.85f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.92f,
        )
        setTransform(sx + doorSpread, 1.95f, sz, 0f, 1.05f, 2.35f, 2.45f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.82f,
            skin.armorG * 0.82f,
            skin.armorB * 0.85f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.92f,
        )

        // Glowing launch throat collar
        val throatGlow = 0.85f + recoil * 2.8f
        setTransform(sx, 2.28f, sz, 0f, 1.95f, 0.35f, 1.95f)
        drawMeshPbr(
            cylMesh,
            0.15f,
            0.15f,
            0.18f,
            skin.trimR * throatGlow,
            skin.trimG * throatGlow,
            skin.trimB * throatGlow,
            0.8f,
            0.25f,
            0.2f,
        )

        // Left & Right CIWS Auto-Turret Pylons
        drawCiwsTurret(
            sx - 3.3f,
            sz + 0.15f,
            simulation.leftTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
        drawCiwsTurret(
            sx + 3.3f,
            sz + 0.15f,
            simulation.rightTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
    }

    private fun drawValkyrieGunship(
        sx: Float,
        sz: Float,
        skin: SiloSkin,
        recoil: Float,
    ) {
        // Low-profile landing pad cradle
        setTransform(sx, 0.32f, sz, 0f, 5.4f, 0.62f, 5.8f)
        drawMeshPbr(armoredHullMesh, skin.armorR * 0.52f, skin.armorG * 0.52f, skin.armorB * 0.56f, 0f, 0f, 0f, skin.metallic, 0.52f, 0.9f)

        // Sleek elongated gunship fuselage
        setTransform(sx, 1.38f, sz - 0.35f, 0f, 2.35f, 1.15f, 5.6f)
        drawMeshPbr(boxMesh, skin.armorR, skin.armorG, skin.armorB, 0f, 0f, 0f, skin.metallic, skin.roughness, 0.94f)

        // Forward armored nose cockpit canopy
        setTransform(sx, 1.52f, sz - 3.45f, 0f, 1.65f, 0.88f, 1.85f)
        drawMeshPbr(
            armoredHullMesh,
            skin.armorR * 0.88f,
            skin.armorG * 0.88f,
            skin.armorB * 0.92f,
            skin.shieldR * 0.28f,
            skin.shieldG * 0.28f,
            skin.shieldB * 0.28f,
            0.92f,
            0.18f,
            0.55f,
        )

        // Swept delta wing sponsons (left & right)
        setTransform(sx - 2.65f, 1.25f, sz + 0.15f, -18f, 3.3f, 0.42f, 2.4f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.86f,
            skin.armorG * 0.86f,
            skin.armorB * 0.90f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.92f,
        )
        setTransform(sx + 2.65f, 1.25f, sz + 0.15f, 18f, 3.3f, 0.42f, 2.4f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.86f,
            skin.armorG * 0.86f,
            skin.armorB * 0.90f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.92f,
        )

        // Dorsal twin-salvo missile pods (recoil visibly on launch)
        val podY = 2.35f - recoil * 0.65f
        for (side in floatArrayOf(-0.85f, 0.85f)) {
            setTransform(sx + side, podY, sz - 0.15f, 0f, 0.82f, 1.35f, 0.82f)
            drawMeshPbr(cylMesh, 0.72f, 0.75f, 0.80f, skin.trimR * 0.22f, skin.trimG * 0.22f, skin.trimB * 0.22f, 0.92f, 0.20f, 0.65f)
            setTransform(sx + side, podY + 1.02f, sz - 0.15f, 0f, 0.82f, 0.88f, 0.82f)
            drawMeshPbr(
                coneMesh,
                skin.trimR,
                skin.trimG,
                skin.trimB,
                skin.trimR * 0.45f,
                skin.trimG * 0.45f,
                skin.trimB * 0.45f,
                0.90f,
                0.18f,
                0.45f,
            )
        }

        // Rear twin vertical stabilizers + glowing thruster exhausts
        val thrustGlow = 1.15f + recoil * 2.4f
        for (side in floatArrayOf(-1.25f, 1.25f)) {
            setTransform(sx + side, 2.05f, sz + 2.15f, 0f, 0.26f, 1.45f, 1.35f)
            drawMeshPbr(
                boxMesh,
                skin.armorR * 0.78f,
                skin.armorG * 0.78f,
                skin.armorB * 0.82f,
                0f,
                0f,
                0f,
                skin.metallic,
                skin.roughness,
                0.9f,
            )
            setTransform(sx + side * 0.78f, 1.30f, sz + 2.68f, 0f, 0.72f, 0.75f, 0.72f, pitchDeg = 90f)
            drawMeshPbr(
                cylMesh,
                0.18f,
                0.20f,
                0.24f,
                skin.shieldR * thrustGlow,
                skin.shieldG * thrustGlow,
                skin.shieldB * thrustGlow,
                0.85f,
                0.22f,
                0.2f,
            )
        }

        // Wing-mounted CIWS turrets
        drawCiwsTurret(
            sx - 3.85f,
            sz + 0.35f,
            simulation.leftTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
        drawCiwsTurret(
            sx + 3.85f,
            sz + 0.35f,
            simulation.rightTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
    }

    private fun drawAegisCruiser(
        sx: Float,
        sz: Float,
        skin: SiloSkin,
        recoil: Float,
    ) {
        // Broad octagonal fortified cruiser deck
        setTransform(sx, 0.56f, sz, 0f, 7.2f, 1.12f, 6.8f)
        drawMeshPbr(armoredHullMesh, skin.armorR * 0.72f, skin.armorG * 0.72f, skin.armorB * 0.76f, 0f, 0f, 0f, skin.metallic, 0.42f, 0.92f)

        // Stepped armored citadel bridge
        setTransform(sx, 1.55f, sz + 0.35f, 0f, 4.6f, 1.25f, 3.9f)
        drawMeshPbr(boxMesh, skin.armorR, skin.armorG, skin.armorB, 0f, 0f, 0f, skin.metallic, skin.roughness, 0.95f)

        // Upper command superstructure
        setTransform(sx, 2.48f, sz + 0.65f, 0f, 2.8f, 0.95f, 2.3f)
        drawMeshPbr(armoredHullMesh, skin.armorR * 0.92f, skin.armorG * 0.92f, skin.armorB * 0.96f, 0f, 0f, 0f, skin.metallic, 0.28f, 0.90f)

        // Four perimeter glowing shield-emitter pylons in a defensive diamond
        val emitterGlow = 1.25f + recoil * 1.8f
        val pylonOffsets =
            arrayOf(
                floatArrayOf(-2.45f, -2.15f),
                floatArrayOf(2.45f, -2.15f),
                floatArrayOf(-2.45f, 2.35f),
                floatArrayOf(2.45f, 2.35f),
            )
        for (offset in pylonOffsets) {
            setTransform(sx + offset[0], 1.75f, sz + offset[1], 0f, 0.62f, 1.75f, 0.62f)
            drawMeshPbr(cylMesh, skin.armorR * 0.75f, skin.armorG * 0.75f, skin.armorB * 0.80f, 0f, 0f, 0f, skin.metallic, 0.32f, 0.85f)
            setTransform(sx + offset[0], 2.92f, sz + offset[1], 0f, 0.68f, 0.78f, 0.68f)
            drawMeshPbr(
                coneMesh,
                skin.shieldR,
                skin.shieldG,
                skin.shieldB,
                skin.shieldR * emitterGlow,
                skin.shieldG * emitterGlow,
                skin.shieldB * emitterGlow,
                0.75f,
                0.20f,
                0.2f,
            )
        }

        // Recessed forward VLS missile tube & primed interceptor
        val vlsY = 2.45f - recoil * 0.85f
        setTransform(sx, vlsY, sz - 1.25f, 0f, 1.15f, 1.35f, 1.15f)
        drawMeshPbr(cylMesh, 0.74f, 0.78f, 0.84f, skin.trimR * 0.18f, skin.trimG * 0.18f, skin.trimB * 0.18f, 0.90f, 0.22f, 0.6f)
        setTransform(sx, vlsY + 1.10f, sz - 1.25f, 0f, 1.15f, 0.98f, 1.15f)
        drawMeshPbr(
            coneMesh,
            skin.trimR,
            skin.trimG,
            skin.trimB,
            skin.trimR * 0.35f,
            skin.trimG * 0.35f,
            skin.trimB * 0.35f,
            0.88f,
            0.20f,
            0.45f,
        )

        // Elevated point-defense CIWS turrets
        drawCiwsTurret(
            sx - 3.55f,
            sz - 0.15f,
            simulation.leftTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
        drawCiwsTurret(
            sx + 3.55f,
            sz - 0.15f,
            simulation.rightTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
    }

    private fun drawTitanDreadnought(
        sx: Float,
        sz: Float,
        skin: SiloSkin,
        recoil: Float,
    ) {
        // Massive armored dreadnought fortress hull
        setTransform(sx, 0.68f, sz, 0f, 7.8f, 1.36f, 7.2f)
        drawMeshPbr(armoredHullMesh, skin.armorR * 0.62f, skin.armorG * 0.62f, skin.armorB * 0.66f, 0f, 0f, 0f, skin.metallic, 0.45f, 0.92f)

        // Heavy side armor sponsons
        setTransform(sx - 3.15f, 1.52f, sz + 0.15f, 0f, 1.55f, 1.45f, 4.9f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.84f,
            skin.armorG * 0.84f,
            skin.armorB * 0.88f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.94f,
        )
        setTransform(sx + 3.15f, 1.52f, sz + 0.15f, 0f, 1.55f, 1.45f, 4.9f)
        drawMeshPbr(
            boxMesh,
            skin.armorR * 0.84f,
            skin.armorG * 0.84f,
            skin.armorB * 0.88f,
            0f,
            0f,
            0f,
            skin.metallic,
            skin.roughness,
            0.94f,
        )

        // Central dreadnought bastion core
        setTransform(sx, 1.85f, sz, 0f, 4.5f, 1.95f, 4.8f)
        drawMeshPbr(armoredHullMesh, skin.armorR, skin.armorG, skin.armorB, 0f, 0f, 0f, skin.metallic, skin.roughness, 0.96f)

        // Towering twin-rail orbital siege gantry
        val railSpread = 1.05f + recoil * 0.25f
        setTransform(sx - railSpread, 3.25f, sz - 0.25f, 0f, 0.58f, 3.35f, 1.25f)
        drawMeshPbr(boxMesh, skin.armorR * 0.90f, skin.armorG * 0.90f, skin.armorB * 0.95f, 0f, 0f, 0f, 0.92f, 0.22f, 0.9f)
        setTransform(sx + railSpread, 3.25f, sz - 0.25f, 0f, 0.58f, 3.35f, 1.25f)
        drawMeshPbr(boxMesh, skin.armorR * 0.90f, skin.armorG * 0.90f, skin.armorB * 0.95f, 0f, 0f, 0f, 0.92f, 0.22f, 0.9f)

        // Glowing central siege railgun core + heavy warhead nose cone
        val coreGlow = 1.25f + recoil * 3.0f
        val coreY = 3.25f - recoil * 0.85f
        setTransform(sx, coreY, sz - 0.25f, 0f, 1.05f, 2.35f, 1.05f)
        drawMeshPbr(cylMesh, 0.22f, 0.24f, 0.28f, skin.trimR * coreGlow, skin.trimG * coreGlow, skin.trimB * coreGlow, 0.92f, 0.18f, 0.25f)
        setTransform(sx, coreY + 1.65f, sz - 0.25f, 0f, 1.25f, 1.35f, 1.25f)
        drawMeshPbr(
            coneMesh,
            skin.trimR,
            skin.trimG,
            skin.trimB,
            skin.trimR * 0.55f,
            skin.trimG * 0.55f,
            skin.trimB * 0.55f,
            0.92f,
            0.16f,
            0.4f,
        )

        // Rear fusion reactor stacks
        for (side in floatArrayOf(-1.65f, 1.65f)) {
            setTransform(sx + side, 2.35f, sz + 2.25f, 0f, 0.95f, 1.85f, 0.95f)
            drawMeshPbr(
                cylMesh,
                skin.armorR * 0.72f,
                skin.armorG * 0.72f,
                skin.armorB * 0.76f,
                skin.trimR * 0.35f,
                skin.trimG * 0.35f,
                skin.trimB * 0.35f,
                0.88f,
                0.26f,
                0.6f,
            )
        }

        // Heavy broadside CIWS turrets
        drawCiwsTurret(
            sx - 4.15f,
            sz + 0.10f,
            simulation.leftTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
        drawCiwsTurret(
            sx + 4.15f,
            sz + 0.10f,
            simulation.rightTurretYaw,
            skin.armorR,
            skin.armorG,
            skin.armorB,
            skin.shieldR,
            skin.shieldG,
            skin.shieldB,
        )
    }

    private fun drawCiwsTurret(
        x: Float,
        z: Float,
        yawRad: Float,
        ar: Float,
        ag: Float,
        ab: Float,
        glowR: Float,
        glowG: Float,
        glowB: Float,
    ) {
        setTransform(x, 0.95f, z, 0f, 1.35f, 1.85f, 1.35f)
        drawMeshPbr(armoredHullMesh, ar * 0.78f, ag * 0.78f, ab * 0.80f, 0f, 0f, 0f, 0.80f, 0.36f, 0.88f)

        val yawDeg = Math.toDegrees(yawRad.toDouble()).toFloat()
        setTransform(x, 2.08f, z, yawDeg, 1.1f, 0.68f, 1.4f)
        drawMeshPbr(armoredHullMesh, ar, ag, ab, 0f, 0f, 0f, 0.85f, 0.30f, 0.92f)

        val sinY = sin(yawRad)
        val cosY = cos(yawRad)
        for (side in floatArrayOf(-0.28f, 0.28f)) {
            val bx = x + cosY * side + sinY * 0.9f
            val bz = z - sinY * side + cosY * 0.9f
            setTransform(bx, 2.10f, bz, yawDeg, 0.16f, 1.35f, 0.16f, pitchDeg = 90f)
            drawMeshPbr(cylMesh, 0.25f, 0.28f, 0.32f, glowR * 0.55f, glowG * 0.55f, glowB * 0.55f, 0.92f, 0.22f, 0.5f)
        }
    }

    private fun drawFuelDepot(
        x: Float,
        y: Float,
        z: Float,
        pulsePhase: Float,
    ) {
        val pulse = 0.65f + 0.35f * sin(pulsePhase)
        // Base armored rack
        setTransform(x, y + 0.25f, z, 25f, 2.2f, 0.45f, 1.9f)
        drawMeshPbr(armoredHullMesh, 0.22f, 0.23f, 0.26f, 0f, 0f, 0f, 0.78f, 0.42f, 0.85f)
        // 3 pressurized hazard crimson-amber fuel tanks
        val offsets = arrayOf(floatArrayOf(-0.48f, -0.35f), floatArrayOf(0.52f, -0.30f), floatArrayOf(0.02f, 0.48f))
        for (o in offsets) {
            setTransform(x + o[0], y + 1.05f, z + o[1], 0f, 0.72f, 1.45f, 0.72f)
            drawMeshPbr(cylMesh, 0.88f, 0.18f, 0.12f, 0.95f * pulse, 0.28f * pulse, 0.06f, 0.65f, 0.32f, 0.55f)
        }
        // Glowing hazard core cap
        setTransform(x, y + 1.95f, z, 0f, 0.42f, 0.42f, 0.42f)
        drawMeshPbr(sphereMesh, 1.0f, 0.65f, 0.15f, 2.4f * pulse, 1.1f * pulse, 0.18f, 0.1f, 0.2f, 0f)
    }

    private fun drawEnemy(e: EnemyUnit) {
        val flash = e.hitFlash
        val frozen = e.freezeTimer > 0f
        val stunned = e.stunTimer > 0f
        val yawDeg = Math.toDegrees(e.yaw.toDouble()).toFloat()
        val trait = e.eliteTrait
        val eliteScale = if (trait != null && !e.archetype.isBoss) 1.18f else 1.0f

        val emR =
            when {
                frozen -> 0.12f + flash * 1.2f
                stunned -> 0.2f
                trait != null -> trait.tintR * 0.65f + flash * 1.4f
                else -> flash * 1.8f
            }
        val emG =
            when {
                frozen -> 0.78f + flash * 0.8f
                stunned -> 0.88f
                trait != null -> trait.tintG * 0.65f + flash * 0.8f
                else -> flash * 0.95f
            }
        val emB =
            when {
                frozen -> 1.45f
                stunned -> 1.25f
                trait != null -> trait.tintB * 0.65f + flash * 0.4f
                else -> flash * 0.4f
            }

        when (e.archetype) {
            EnemyArchetype.ARACHNID -> {
                val bob = sin(e.animPhase) * 0.10f
                val c = cos(e.yaw)
                val s = sin(e.yaw)
                // Tapered octagonal metallic spider carapace
                setTransform(e.x, e.y + 0.78f * eliteScale + bob, e.z, yawDeg, 1.25f * eliteScale, 0.62f * eliteScale, 1.38f * eliteScale)
                drawMeshPbr(armoredHullMesh, 0.28f, 0.30f, 0.35f, emR, emG, emB, 0.84f, 0.30f, 0.96f)
                // Twin glowing crimson optic eyes
                for (eyeSide in floatArrayOf(-0.22f, 0.22f)) {
                    setTransform(
                        e.x + s * 0.60f * eliteScale + c * eyeSide * eliteScale,
                        e.y + 0.84f * eliteScale + bob,
                        e.z + c * 0.60f * eliteScale - s * eyeSide * eliteScale,
                        yawDeg,
                        0.20f * eliteScale,
                        0.16f * eliteScale,
                        0.20f * eliteScale,
                    )
                    drawMeshPbr(sphereMesh, 1.0f, 0.12f, 0.15f, 2.6f, 0.22f, 0.25f, 0.1f, 0.2f, 0f)
                }
                // 6 articulated two-segment bent spider legs (angled upper femur + planted lower tibia)
                for (side in floatArrayOf(-1f, 1f)) {
                    for (legIdx in -1..1) {
                        val stride = sin(e.animPhase + legIdx * 1.5f + side * 1.6f) * 0.26f
                        val lift = maxOf(0f, cos(e.animPhase + legIdx * 1.5f + side * 1.6f)) * 0.22f
                        // Knee joint outward from carapace
                        val kx = e.x + c * side * 0.82f * eliteScale + s * (legIdx * 0.38f + stride * 0.6f) * eliteScale
                        val kz = e.z - s * side * 0.82f * eliteScale + c * (legIdx * 0.38f + stride * 0.6f) * eliteScale
                        val ky = e.y + 0.96f * eliteScale + lift
                        // Upper femur
                        setTransform(
                            (e.x + kx) * 0.5f,
                            (e.y + 0.82f * eliteScale + ky) * 0.5f,
                            (e.z + kz) * 0.5f,
                            yawDeg,
                            0.13f * eliteScale,
                            0.62f * eliteScale,
                            0.13f * eliteScale,
                            rollDeg = side * -58f,
                        )
                        drawMeshPbr(boxMesh, 0.20f, 0.22f, 0.26f, emR * 0.35f, emG * 0.35f, emB * 0.35f, 0.85f, 0.36f, 0.6f)
                        // Lower tibia down to ground
                        val fx = e.x + c * side * 1.24f * eliteScale + s * (legIdx * 0.52f + stride) * eliteScale
                        val fz = e.z - s * side * 1.24f * eliteScale + c * (legIdx * 0.52f + stride) * eliteScale
                        setTransform(
                            (kx + fx) * 0.5f,
                            (ky + e.y + lift * 0.4f) * 0.5f,
                            (kz + fz) * 0.5f,
                            yawDeg,
                            0.11f * eliteScale,
                            0.98f * eliteScale,
                            0.11f * eliteScale,
                            rollDeg = side * 24f,
                        )
                        drawMeshPbr(boxMesh, 0.15f, 0.16f, 0.20f, emR * 0.25f, emG * 0.25f, emB * 0.25f, 0.82f, 0.40f, 0.5f)
                    }
                }
            }

            EnemyArchetype.IRONCLAD -> {
                val stride = sin(e.animPhase) * 0.35f
                val c = cos(e.yaw)
                val s = sin(e.yaw)
                // Tapered armored mech torso
                setTransform(
                    e.x,
                    e.y + (1.62f + abs(stride) * 0.2f) * eliteScale,
                    e.z,
                    yawDeg,
                    1.95f * eliteScale,
                    1.45f * eliteScale,
                    1.75f * eliteScale,
                )
                drawMeshPbr(armoredHullMesh, 0.34f, 0.36f, 0.42f, emR, emG, emB, 0.86f, 0.30f, 0.96f)
                // Shoulder armor cap
                setTransform(
                    e.x,
                    e.y + (2.48f + abs(stride) * 0.2f) * eliteScale,
                    e.z,
                    yawDeg,
                    1.35f * eliteScale,
                    0.55f * eliteScale,
                    1.25f * eliteScale,
                )
                drawMeshPbr(armoredHullMesh, 0.26f, 0.29f, 0.34f, emR * 0.6f, emG * 0.6f, emB * 0.6f, 0.88f, 0.26f, 0.92f)
                // Blazing crimson front chest core
                setTransform(
                    e.x + s * 0.85f * eliteScale,
                    e.y + 1.72f * eliteScale,
                    e.z + c * 0.85f * eliteScale,
                    yawDeg,
                    0.42f * eliteScale,
                    0.42f * eliteScale,
                    0.26f * eliteScale,
                )
                drawMeshPbr(sphereMesh, 1.0f, 0.15f, 0.2f, 3.0f, 0.25f, 0.28f, 0.1f, 0.2f, 0f)
                // Twin arm autocannons & heavy legs
                for (side in floatArrayOf(-0.98f, 0.98f)) {
                    setTransform(
                        e.x + (c * side + s * 0.55f) * eliteScale,
                        e.y + 1.55f * eliteScale,
                        e.z + (-s * side + c * 0.55f) * eliteScale,
                        yawDeg,
                        0.26f * eliteScale,
                        1.35f * eliteScale,
                        0.26f * eliteScale,
                        pitchDeg = 90f,
                    )
                    drawMeshPbr(cylMesh, 0.22f, 0.24f, 0.28f, 0.6f, 0.12f, 0.12f, 0.90f, 0.26f, 0.7f)
                }
                for (side in floatArrayOf(-0.62f, 0.62f)) {
                    val legZOff = if (side < 0f) stride else -stride
                    setTransform(
                        e.x + (c * side + s * legZOff) * eliteScale,
                        e.y + 0.68f * eliteScale,
                        e.z + (-s * side + c * legZOff) * eliteScale,
                        yawDeg,
                        0.48f * eliteScale,
                        1.35f * eliteScale,
                        0.56f * eliteScale,
                    )
                    drawMeshPbr(armoredHullMesh, 0.22f, 0.24f, 0.28f, emR * 0.4f, emG * 0.4f, emB * 0.4f, 0.82f, 0.36f, 0.85f)
                }
            }

            EnemyArchetype.VIPER -> {
                val bank = sin(simulation.worldTime * 2.2f + e.id) * 24f
                // Sleek fighter fuselage
                setTransform(e.x, e.y, e.z, yawDeg, 0.75f * eliteScale, 0.42f * eliteScale, 2.45f * eliteScale, rollDeg = bank)
                drawMeshPbr(armoredHullMesh, 0.24f, 0.26f, 0.35f, emR, emG, emB, 0.90f, 0.22f, 0.95f)
                // Swept forward nose cone
                setTransform(
                    e.x + sin(e.yaw) * 1.45f * eliteScale,
                    e.y,
                    e.z + cos(e.yaw) * 1.45f * eliteScale,
                    yawDeg,
                    0.68f * eliteScale,
                    1.15f * eliteScale,
                    0.40f * eliteScale,
                    pitchDeg = 90f,
                )
                drawMeshPbr(coneMesh, 0.30f, 0.32f, 0.42f, emR * 0.5f, emG * 0.5f, emB * 0.5f, 0.9f, 0.22f, 0.8f)
                // Wide delta wings
                setTransform(e.x, e.y, e.z, yawDeg, 3.15f * eliteScale, 0.12f * eliteScale, 1.05f * eliteScale, rollDeg = bank)
                drawMeshPbr(armoredHullMesh, 0.28f, 0.30f, 0.40f, emR * 0.6f, emG * 0.6f, emB * 0.6f, 0.88f, 0.24f, 0.9f)
                // Twin glowing magenta thruster nacelles
                val c = cos(e.yaw)
                val s = sin(e.yaw)
                for (side in floatArrayOf(-0.42f, 0.42f)) {
                    setTransform(
                        e.x + (-s * 1.25f + c * side) * eliteScale,
                        e.y,
                        e.z + (-c * 1.25f - s * side) * eliteScale,
                        yawDeg,
                        0.28f * eliteScale,
                        0.22f * eliteScale,
                        0.28f * eliteScale,
                    )
                    drawMeshPbr(sphereMesh, 0.95f, 0.2f, 1.0f, 2.8f, 0.45f, 3.2f, 0.1f, 0.2f, 0f)
                }
            }

            EnemyArchetype.MORTAR -> {
                setTransform(e.x, e.y + 0.68f * eliteScale, e.z, yawDeg, 2.2f * eliteScale, 0.85f * eliteScale, 2.45f * eliteScale)
                drawMeshPbr(armoredHullMesh, 0.38f, 0.33f, 0.27f, emR, emG, emB, 0.78f, 0.38f, 0.95f)
                setTransform(
                    e.x,
                    e.y + 1.48f * eliteScale,
                    e.z,
                    yawDeg,
                    0.48f * eliteScale,
                    2.0f * eliteScale,
                    0.48f * eliteScale,
                    pitchDeg = 42f,
                )
                drawMeshPbr(cylMesh, 0.24f, 0.24f, 0.28f, 1.6f, 0.48f, 0.12f, 0.88f, 0.26f, 0.65f)
            }

            EnemyArchetype.COLOSSUS -> {
                val stride = sin(e.animPhase) * 0.55f
                val pulse = 0.75f + 0.25f * sin(simulation.worldTime * 5.5f)
                val c = cos(e.yaw)
                val s = sin(e.yaw)

                // Sculpted octagonal dreadnought chest armor
                setTransform(e.x, e.y + 3.45f, e.z, yawDeg, 4.0f, 2.75f, 3.3f)
                drawMeshPbr(armoredHullMesh, 0.28f, 0.30f, 0.36f, emR, emG, emB, 0.90f, 0.26f, 0.98f)

                // Armored dreadnought helmet head with twin blazing red eyes
                setTransform(e.x + s * 0.35f, e.y + 5.15f, e.z + c * 0.35f, yawDeg, 1.65f, 1.15f, 1.55f)
                drawMeshPbr(armoredHullMesh, 0.22f, 0.24f, 0.28f, emR * 0.7f, emG * 0.5f, emB * 0.5f, 0.92f, 0.24f, 0.95f)
                for (eye in floatArrayOf(-0.34f, 0.34f)) {
                    setTransform(e.x + s * 1.05f + c * eye, e.y + 5.15f, e.z + c * 1.05f - s * eye, yawDeg, 0.26f, 0.18f, 0.20f)
                    drawMeshPbr(sphereMesh, 1.0f, 0.12f, 0.12f, 3.8f, 0.25f, 0.22f, 0.1f, 0.15f, 0f)
                }

                // Broad armored shoulder pauldrons & twin siege cannons
                for (side in floatArrayOf(-2.45f, 2.45f)) {
                    setTransform(e.x + c * side, e.y + 4.15f, e.z - s * side, yawDeg, 1.65f, 1.95f, 2.35f)
                    drawMeshPbr(armoredHullMesh, 0.42f, 0.16f, 0.18f, emR * 0.8f, emG * 0.4f, emB * 0.4f, 0.88f, 0.28f, 0.92f)
                    setTransform(
                        e.x + c * side + s * 1.5f,
                        e.y + 3.45f,
                        e.z - s * side + c * 1.5f,
                        yawDeg,
                        0.48f,
                        2.9f,
                        0.48f,
                        pitchDeg = 90f,
                    )
                    drawMeshPbr(cylMesh, 0.18f, 0.18f, 0.22f, 1.5f * pulse, 0.18f, 0.18f, 0.92f, 0.22f, 0.7f)
                }

                // Giant glowing incandescent chest reactor core
                setTransform(e.x + s * 1.65f, e.y + 3.45f, e.z + c * 1.65f, yawDeg, 1.05f, 1.05f, 0.60f)
                drawMeshPbr(sphereMesh, 1.0f, 0.15f, 0.15f, 3.8f * pulse, 0.35f * pulse, 0.25f, 0.1f, 0.15f, 0f)

                // Heavy hydraulic titan legs
                for (side in floatArrayOf(-1.42f, 1.42f)) {
                    val off = if (side < 0f) stride else -stride
                    setTransform(e.x + c * side + s * off, e.y + 1.38f, e.z - s * side + c * off, yawDeg, 1.18f, 2.75f, 1.25f)
                    drawMeshPbr(armoredHullMesh, 0.20f, 0.22f, 0.26f, emR * 0.4f, emG * 0.4f, emB * 0.4f, 0.86f, 0.34f, 0.90f)
                }
            }
        }
    }

    private fun drawSupplyPod(
        x: Float,
        y: Float,
        z: Float,
        landed: Boolean,
        pulsePhase: Float,
    ) {
        val pulse = 0.65f + 0.35f * sin(pulsePhase)
        setTransform(x, y + 0.85f, z, pulsePhase * 12f, 1.45f, 1.65f, 1.45f)
        drawMeshPbr(armoredHullMesh, 0.24f, 0.36f, 0.40f, 0.18f * pulse, 1.35f * pulse, 1.05f * pulse, 0.80f, 0.30f, 0.78f)

        setTransform(x, y + 1.92f, z, 0f, 0.50f, 0.50f, 0.50f)
        drawMeshPbr(sphereMesh, 0.2f, 1.0f, 0.8f, 0.6f * pulse, 2.9f * pulse, 2.2f * pulse, 0.1f, 0.2f, 0f)

        if (!landed) {
            setTransform(x, y + 4.3f, z, 0f, 2.3f, 1.15f, 2.3f)
            drawMeshPbr(sphereMesh, 0.95f, 0.60f, 0.18f, 0.35f, 0.20f, 0.05f, 0.1f, 0.85f, 0f)
        }
    }

    private fun drawMissile(m: MissileProjectile) {
        val isNuke = m.kind == WarheadKind.NUKE
        val scale =
            if (isNuke) {
                2.2f
            } else if (m.kind == WarheadKind.RAIL) {
                1.25f
            } else {
                1.0f
            }
        val upLen = sqrt(m.dirX * m.dirX + m.dirY * m.dirY + m.dirZ * m.dirZ).coerceAtLeast(0.0001f)
        val ux = m.dirX / upLen
        val uy = m.dirY / upLen
        val uz = m.dirZ / upLen
        setAlignedBasisTransform(m.x, m.y, m.z, ux, uy, uz, 0.36f * scale, 1.95f * scale)

        val (er, eg, eb) =
            when (m.kind) {
                WarheadKind.CRYO -> Triple(0.25f, 1.4f, 1.8f)
                WarheadKind.RAIL -> Triple(1.5f, 0.4f, 1.8f)
                WarheadKind.NUKE -> Triple(1.8f, 1.0f, 0.2f)
                else -> Triple(1.0f, 0.55f, 0.12f)
            }

        drawMeshPbr(cylMesh, 0.82f, 0.84f, 0.88f, er, eg, eb, 0.88f, 0.22f, 0.5f)
        setTransform(
            m.x - ux * 0.95f * scale,
            m.y - uy * 0.95f * scale,
            m.z - uz * 0.95f * scale,
            0f,
            0.42f * scale,
            0.42f * scale,
            0.42f * scale,
        )
        drawMeshPbr(sphereMesh, 1.0f, 0.9f, 0.5f, er * 2.4f, eg * 2.4f, eb * 2.4f, 0f, 0.2f, 0f)
    }

    private fun drawShieldDome() {
        if (shieldProg == 0) return
        val shieldRatio =
            if (simulation.phase == GamePhase.TITLE) {
                0.95f
            } else {
                val frac = simulation.shieldFraction
                if (frac <= 0.01f) 0.08f else 0.25f + 0.75f * frac
            }
        withBlendPass(GLES30.GL_ONE) {
            GLES30.glUseProgram(shieldProg)
            setTransform(TerrainHeightfield.SILO_X, 0.1f, TerrainHeightfield.SILO_Z, 0f, 5.45f, 4.65f, 5.45f)

            GLES30.glUniformMatrix4fv(uShieldModel, 1, false, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(uShieldViewProj, 1, false, viewProjMatrix, 0)
            GLES30.glUniform3f(uShieldCameraPos, currentCamX, currentCamY, currentCamZ)
            val skin = simulation.selectedSkin
            val overdriveGold = simulation.overdriveTimer > 0f
            GLES30.glUniform3f(
                uShieldColor,
                if (overdriveGold) 1.0f else skin.shieldR,
                if (overdriveGold) 0.80f else skin.shieldG,
                if (overdriveGold) 0.22f else skin.shieldB,
            )
            GLES30.glUniform1f(uShieldStrength, shieldRatio)
            GLES30.glUniform1f(uShieldTime, simulation.worldTime)

            val numRip = simulation.shieldRipples.size.coerceAtMost(4)
            for (i in 0 until numRip) {
                val r = simulation.shieldRipples[i]
                rippleUniforms[i * 4] = r.dirX
                rippleUniforms[i * 4 + 1] = r.dirY
                rippleUniforms[i * 4 + 2] = r.dirZ
                rippleUniforms[i * 4 + 3] = (r.elapsed / r.duration).coerceIn(0f, 1f)
            }
            GLES30.glUniform1i(uShieldNumRipples, numRip)
            if (numRip > 0) {
                GLES30.glUniform4fv(uShieldRipples, numRip, rippleUniforms, 0)
            }

            sphereMesh.draw()
        }
    }

    private fun drawVfxPass() {
        if (vfxProg == 0 && vfxRibbonProg == 0 && vfxInstancedProg == 0) return
        withBlendPass(GLES30.GL_ONE) {
            // 1. ICONIC LUMINOUS 3D PARABOLIC BALLISTIC MISSILE ARC RIBBONS (1 batched draw call)
            drawBatchedMissileRibbons()

            if (vfxProg != 0) {
                GLES30.glUseProgram(vfxProg)
                GLES30.glUniformMatrix4fv(uVfxViewProj, 1, false, viewProjMatrix, 0)
                GLES30.glUniform3f(uVfxCameraPos, currentCamX, currentCamY, currentCamZ)

                // 2. Live Finger Aim Blast-Radius Preview Ring + Persistent High-Contrast Assistive Reticle
                if (simulation.phase == GamePhase.PLAYING && simulation.pointerActive && !simulation.orbitalLaserActive) {
                    val (pr, pg, pb) =
                        when (simulation.warheadMode) {
                            WarheadMode.CRYO_SHATTER -> Triple(0.24f, 0.92f, 1.0f)
                            WarheadMode.RAIL_LANCE -> Triple(0.88f, 0.36f, 1.0f)
                            WarheadMode.THERMOBARIC -> Triple(1.0f, 0.68f, 0.16f)
                        }
                    val rPreview = simulation.currentPreviewRadius
                    setTransform(
                        simulation.pointerTargetX,
                        simulation.pointerTargetY + 0.16f,
                        simulation.pointerTargetZ,
                        simulation.worldTime * 75f,
                        rPreview,
                        1f,
                        rPreview,
                    )
                    drawMeshVfx(ringMesh, pr, pg, pb, 0.72f, 0.4f)
                    setTransform(
                        simulation.pointerTargetX,
                        simulation.pointerTargetY + 0.18f,
                        simulation.pointerTargetZ,
                        -simulation.worldTime * 110f,
                        rPreview * 0.42f,
                        1f,
                        rPreview * 0.42f,
                    )
                    drawMeshVfx(ringMesh, pr, pg, pb, 0.85f, 0.8f)
                    drawAimTrajectoryArc(pr, pg, pb)
                }
                if (simulation.phase == GamePhase.PLAYING && simulation.reticleActive) {
                    val isLocked = simulation.lockedTargetId != null
                    val pulse = 1.0f + 0.08f * sin(simulation.worldTime * 8.5f)
                    val outerRadius = (if (simulation.orbitalLaserActive) 5.6f else simulation.currentPreviewRadius) * pulse
                    val (rr, rg, rb) =
                        when {
                            simulation.orbitalLaserActive -> Triple(0.18f, 0.95f, 1.0f)
                            isLocked -> Triple(1.0f, 0.90f, 0.24f)
                            else -> Triple(0.95f, 0.98f, 1.0f)
                        }
                    setTransform(
                        simulation.reticleX,
                        simulation.reticleY + 0.20f,
                        simulation.reticleZ,
                        simulation.worldTime * 60f,
                        outerRadius,
                        1f,
                        outerRadius,
                    )
                    drawMeshVfx(ringMesh, rr, rg, rb, 0.95f, 0.65f)
                    setTransform(
                        simulation.reticleX,
                        simulation.reticleY + 0.22f,
                        simulation.reticleZ,
                        -simulation.worldTime * 95f,
                        outerRadius * 0.48f,
                        1f,
                        outerRadius * 0.48f,
                    )
                    drawMeshVfx(ringMesh, 1.0f, 0.98f, 0.92f, 0.98f, 0.9f)
                }

                // 3. Pulsing Danger Rings around Explosive Canyon Fuel Depots
                for (depot in simulation.fuelDepots) {
                    val pulse = 0.55f + 0.45f * sin(depot.pulsePhase)
                    setTransform(depot.x, depot.y + 0.14f, depot.z, simulation.worldTime * 35f, 2.35f, 1f, 2.35f)
                    drawMeshVfx(ringMesh, 1.0f, 0.34f, 0.12f, 0.55f * pulse, 0.4f)
                }

                // 4. Colossus Boss Telegraphed Laser Charge Warning Line
                for (e in simulation.enemies) {
                    if (e.archetype.isBoss && e.telegraphTimer > 0f) {
                        val p = (e.telegraphTimer / 0.75f).coerceIn(0f, 1f)
                        drawBeamSegment(
                            e.x,
                            e.y + 3.4f,
                            e.z,
                            TerrainHeightfield.SILO_X,
                            2.0f,
                            TerrainHeightfield.SILO_Z,
                            0.12f + p * 0.18f,
                            1.0f,
                            0.12f,
                            0.16f,
                            0.35f + p * 0.55f,
                        )
                    }
                }

                // 5. Crimson Concentric Meteor Target Warning Rings on Terrain
                for (met in simulation.meteors) {
                    val p = (met.elapsed / met.duration).coerceIn(0f, 1f)
                    val pulse = 0.65f + 0.35f * sin(simulation.worldTime * 16f)
                    for (ringScale in floatArrayOf(5.8f, 3.8f, 1.8f)) {
                        setTransform(met.targetX, met.targetY + 0.14f, met.targetZ, 0f, ringScale, 1f, ringScale)
                        drawMeshVfx(ringMesh, 1.0f, 0.14f, 0.20f, (0.35f + p * 0.55f) * pulse, 0.2f)
                    }
                }

                // 6. Player Lock-on Target Reticles
                for (ret in simulation.reticles) {
                    val t = (ret.elapsed / ret.duration).coerceIn(0f, 1f)
                    val rad = ret.radius * (1.15f - t * 0.45f)
                    setTransform(ret.x, ret.y + 0.12f, ret.z, simulation.worldTime * 90f, rad, 1f, rad)
                    drawMeshVfx(ringMesh, ret.r, ret.g, ret.b, (1f - t) * 0.85f, 0.5f)
                }

                // 7. Expanding Shockwave Rings
                for (sw in simulation.shockwaves) {
                    val t = (sw.elapsed / sw.duration).coerceIn(0f, 1f)
                    val eased = 1f - (1f - t) * (1f - t)
                    val rad = 0.8f + sw.maxRadius * eased
                    setTransform(sw.x, sw.y + 0.15f, sw.z, 0f, rad, 1f, rad)
                    drawMeshVfx(ringMesh, sw.r, sw.g, sw.b, (1f - t) * 0.92f, 0.7f)
                }

                // 8. Volumetric Multi-Shell Explosions & Nuclear Mushroom Plume
                for (ex in simulation.explosions) {
                    val t = (ex.elapsed / ex.duration).coerceIn(0f, 1f)
                    val grow = sin(t * PI * 0.65).toFloat().coerceAtLeast(0.1f)
                    val fade = (1f - t) * (1f - t * 0.35f)
                    val rOuter = ex.maxRadius * grow
                    setTransform(ex.x, ex.y + rOuter * 0.35f, ex.z, 0f, rOuter, rOuter * 0.85f, rOuter)
                    drawMeshVfx(sphereMesh, ex.r, ex.g * 0.7f, ex.b * 0.4f, fade * 0.85f, 0.65f)
                    setTransform(ex.x, ex.y + rOuter * 0.32f, ex.z, 0f, rOuter * 0.56f, rOuter * 0.52f, rOuter * 0.56f)
                    drawMeshVfx(sphereMesh, 1.0f, 0.96f, 0.78f, fade * 0.95f, 1.0f)

                    if (ex.isNuke) {
                        val stemH = 14f * grow
                        setTransform(ex.x, ex.y + stemH * 0.5f, ex.z, 0f, 3.2f, stemH, 3.2f)
                        drawMeshVfx(cylMesh, 1.0f, 0.55f, 0.18f, fade * 0.82f, 0.6f)
                        setTransform(ex.x, ex.y + stemH, ex.z, 0f, 11.5f * grow, 4.8f * grow, 11.5f * grow)
                        drawMeshVfx(sphereMesh, 1.0f, 0.72f, 0.25f, fade * 0.9f, 0.85f)
                    }
                }

                // 9. Orbital Laser Sky-to-Ground Beam
                if (simulation.orbitalLaserActive) {
                    val lx = simulation.orbitalLaserX
                    val lz = simulation.orbitalLaserZ
                    val gy = TerrainHeightfield.getHeight(lx, lz)
                    val pulse = 0.85f + 0.15f * sin(simulation.worldTime * 35f)
                    setTransform(lx, gy + 24f, lz, 0f, 3.4f * pulse, 48f, 3.4f * pulse)
                    drawMeshVfx(cylMesh, 0.18f, 0.86f, 1.0f, 0.48f, 0.65f)
                    setTransform(lx, gy + 24f, lz, 0f, 1.25f * pulse, 48f, 1.25f * pulse)
                    drawMeshVfx(cylMesh, 0.95f, 0.98f, 1.0f, 0.95f, 1.0f)
                    setTransform(lx, gy + 0.5f, lz, 0f, 3.6f * pulse, 2.2f * pulse, 3.6f * pulse)
                    drawMeshVfx(sphereMesh, 0.45f, 0.94f, 1.0f, 0.88f, 1.0f)
                    setTransform(lx, gy + 0.18f, lz, simulation.worldTime * 120f, 5.4f, 1f, 5.4f)
                    drawMeshVfx(ringMesh, 0.35f, 0.92f, 1.0f, 0.82f, 0.8f)
                }

                // 10. CIWS Auto-Turret & Boss Laser Beam Tracers
                for (tr in simulation.tracers) {
                    val alpha = (1f - tr.elapsed / tr.duration).coerceIn(0f, 1f)
                    drawBeamSegment(tr.x1, tr.y1, tr.z1, tr.x2, tr.y2, tr.z2, tr.width, tr.r, tr.g, tr.b, alpha)
                }

                // 11. Enemy Mortar/Plasma Projectiles
                for (shot in simulation.enemyShots) {
                    setTransform(shot.x, shot.y, shot.z, 0f, 0.44f, 0.44f, 0.44f)
                    drawMeshVfx(sphereMesh, 1.0f, 0.24f, 0.28f, 0.92f, 0.85f)
                }
            }

            // 12. Fire Trails, Sparks & Debris Particles (1 instanced draw call)
            drawInstancedParticlesAndDust()
        }
    }

    /** Packs all active particles into the dynamic instance VBO and draws in 1 ES 3.0 instanced call. */
    private fun drawInstancedParticlesAndDust() {
        if (vfxInstancedProg == 0 || particleInstanceVbo == 0) return
        val totalCount = simulation.particles.size
        if (totalCount <= 0) return

        val resized = ensureParticleInstanceCapacity(totalCount)
        val packedCount =
            VfxBatchBuilder.packParticleAndDustInstances(
                particles = simulation.particles,
                ambientDust = emptyAmbientDust,
                atmosphere = simulation.atmosphere,
                outBuffer = particleInstanceBuffer,
            )
        if (packedCount <= 0) return

        val uploadBytes = packedCount * VfxBatchBuilder.PARTICLE_INSTANCE_STRIDE_BYTES
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleInstanceVbo)
        if (resized) {
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                particleVboCapacity * VfxBatchBuilder.PARTICLE_INSTANCE_STRIDE_BYTES,
                null,
                GLES30.GL_STREAM_DRAW,
            )
        }
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, uploadBytes, particleInstanceBuffer)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        GLES30.glUseProgram(vfxInstancedProg)
        GLES30.glUniformMatrix4fv(uVfxInstViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(uVfxInstCameraPos, currentCamX, currentCamY, currentCamZ)

        GLES30.glBindVertexArray(particleMesh.vao)
        GLES30.glDrawElementsInstanced(
            GLES30.GL_TRIANGLES,
            particleMesh.indexCount,
            GLES30.GL_UNSIGNED_INT,
            0,
            packedCount,
        )
        GLES30.glBindVertexArray(0)
    }

    /** GPU-instanced weather precipitation & atmospheric debris rendered in a single glDrawElementsInstanced call. */
    private fun drawWeatherParticlesPass() {
        if (weatherProg == 0 || weatherVao == 0) return
        val wp = simulation.weatherParticles
        val profile = wp.activeProfile
        val count = profile.activeCount.coerceIn(0, WeatherParticleSystem.MAX_PARTICLES)
        if (count == 0) return

        val floatCount = count * WeatherParticleSystem.FLOATS_PER_INSTANCE
        weatherInstanceBuf.clear()
        weatherInstanceBuf.put(wp.instanceData, 0, floatCount)
        weatherInstanceBuf.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, weatherInstanceVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatCount * 4, weatherInstanceBuf)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        withBlendPass(GLES30.GL_ONE_MINUS_SRC_ALPHA) {
            GLES30.glUseProgram(weatherProg)
            GLES30.glUniformMatrix4fv(uWeatherViewProj, 1, false, viewProjMatrix, 0)
            // Extract camera right & up basis vectors from column-major view matrix rows
            GLES30.glUniform3f(uWeatherCamRight, viewMatrix[0], viewMatrix[4], viewMatrix[8])
            GLES30.glUniform3f(uWeatherCamUp, viewMatrix[1], viewMatrix[5], viewMatrix[9])
            GLES30.glUniform3f(uWeatherVel, profile.velX, profile.velY, profile.velZ)
            GLES30.glUniform2f(uWeatherSize, profile.width, profile.length)
            GLES30.glUniform3f(uWeatherColor, profile.colorR, profile.colorG, profile.colorB)
            GLES30.glUniform1f(uWeatherAlpha, profile.alpha)

            GLES30.glBindVertexArray(weatherVao)
            GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, 6, GLES30.GL_UNSIGNED_INT, 0, count)
            GLES30.glBindVertexArray(0)
        }
    }

    /** Renders a lightweight dotted 3D parabolic trajectory preview arc from the silo to the live aim target. */
    private fun drawAimTrajectoryArc(
        r: Float,
        g: Float,
        b: Float,
    ) {
        val sx = TerrainHeightfield.SILO_X
        val sy = 3.4f
        val sz = TerrainHeightfield.SILO_Z - 0.4f
        val tx = simulation.pointerTargetX
        val ty = simulation.pointerTargetY
        val tz = simulation.pointerTargetZ

        val kind =
            when (simulation.warheadMode) {
                WarheadMode.CRYO_SHATTER -> WarheadKind.CRYO
                WarheadMode.RAIL_LANCE -> WarheadKind.RAIL
                WarheadMode.THERMOBARIC -> WarheadKind.STANDARD
            }
        val apex = RayPickingMath.computeMissileApex(sx, sz, tx, tz, kind)
        val dotCount = 12
        val flowOffset = if (simulation.reducedMotionEnabled) 0f else (simulation.worldTime * 0.85f) % 1f
        val baseScale = if (kind == WarheadKind.RAIL) 0.24f else 0.30f

        for (i in 0 until dotCount) {
            val t = ((i + flowOffset) / dotCount).coerceIn(0.02f, 0.98f)
            RayPickingMath.sampleParabolaPoint(sx, sy, sz, tx, ty, tz, apex, t, scratchArcPos)
            val edgeFade = (t * 8f).coerceAtMost(1f) * ((1f - t) * 8f).coerceAtMost(1f)
            val dotScale = baseScale * (0.78f + 0.34f * edgeFade)
            val alpha = 0.28f + 0.62f * edgeFade
            setTransform(scratchArcPos[0], scratchArcPos[1], scratchArcPos[2], 0f, dotScale, dotScale, dotScale)
            drawMeshVfx(sphereMesh, r, g, b, alpha, 0.9f)
        }
    }

    /** Half-resolution bright-pass threshold + 2-pass separable Gaussian blur + ACES filmic composite. */
    private fun drawHdrBloomCompositePass() {
        if (bloomBrightProg == 0 || bloomBlurProg == 0 || compositeProg == 0) return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glBindVertexArray(skyVao)

        // Pass 1: Bright-pass extraction into half-res bloomFboA
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
        GLES30.glViewport(0, 0, bloomW, bloomH)
        GLES30.glUseProgram(bloomBrightProg)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hdrColorTex)
        GLES30.glUniform1i(uBrightSceneTex, 0)
        GLES30.glUniform1f(uBrightThreshold, 1.08f)
        GLES30.glUniform1f(uBrightKnee, 0.45f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Pass 2: Horizontal separable Gaussian blur (bloomTexA -> bloomFboB)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB)
        GLES30.glUseProgram(bloomBlurProg)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
        GLES30.glUniform1i(uBlurSourceTex, 0)
        GLES30.glUniform2f(uBlurTexelStep, 1f / bloomW.toFloat(), 0f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Pass 3: Vertical separable Gaussian blur (bloomTexB -> bloomFboA)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexB)
        GLES30.glUniform2f(uBlurTexelStep, 0f, 1f / bloomH.toFloat())
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Pass 4: Composite HDR scene + blurred bloom with ACES filmic tone mapping & gamma into default FBO
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        GLES30.glUseProgram(compositeProg)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hdrColorTex)
        GLES30.glUniform1i(uCompSceneTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
        GLES30.glUniform1i(uCompBloomTex, 1)
        GLES30.glUniform1f(uCompBloomStrength, 0.42f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    /** Packs all active missile parabolic arcs into one camera-facing ribbon VBO and draws in 1 batched call. */
    private fun drawBatchedMissileRibbons() {
        if (vfxRibbonProg == 0 || ribbonVao == 0 || ribbonVbo == 0) return
        val missileCount = simulation.missiles.size
        if (missileCount <= 0) return

        val resized = ensureMissileRibbonCapacity(missileCount)
        val packedMissiles =
            VfxBatchBuilder.packMissileRibbons(
                missiles = simulation.missiles,
                camX = currentCamX,
                camY = currentCamY,
                camZ = currentCamZ,
                outBuffer = ribbonVertexBuffer,
            )
        if (packedMissiles <= 0) return

        val uploadBytes =
            packedMissiles *
                VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE *
                VfxBatchBuilder.RIBBON_VERTEX_STRIDE_BYTES
        GLES30.glBindVertexArray(ribbonVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ribbonVbo)
        if (resized) {
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                ribbonVboMissileCapacity *
                    VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE *
                    VfxBatchBuilder.RIBBON_VERTEX_STRIDE_BYTES,
                null,
                GLES30.GL_STREAM_DRAW,
            )
            uploadMissileRibbonIndices(ribbonVboMissileCapacity)
        }
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, uploadBytes, ribbonVertexBuffer)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        GLES30.glUseProgram(vfxRibbonProg)
        GLES30.glUniformMatrix4fv(uVfxRibbonViewProj, 1, false, viewProjMatrix, 0)

        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES,
            packedMissiles * VfxBatchBuilder.RIBBON_INDICES_PER_MISSILE,
            GLES30.GL_UNSIGNED_INT,
            0,
        )
        GLES30.glBindVertexArray(0)
    }

    private fun ensureParticleInstanceCapacity(requiredCount: Int): Boolean {
        var resized = false
        if (requiredCount > particleBufferCapacity) {
            var newCap = particleBufferCapacity.coerceAtLeast(VfxBatchBuilder.INITIAL_PARTICLE_CAPACITY)
            while (newCap < requiredCount) {
                newCap *= 2
            }
            particleBufferCapacity = newCap
            particleInstanceBuffer =
                allocateDirectFloatBuffer(
                    newCap * VfxBatchBuilder.PARTICLE_INSTANCE_FLOATS,
                )
            resized = true
        }
        if (particleVboCapacity < particleBufferCapacity) {
            particleVboCapacity = particleBufferCapacity
            resized = true
        }
        return resized
    }

    private fun ensureMissileRibbonCapacity(requiredMissiles: Int): Boolean {
        var resized = false
        if (requiredMissiles > ribbonBufferMissileCapacity) {
            var newCap = ribbonBufferMissileCapacity.coerceAtLeast(VfxBatchBuilder.INITIAL_RIBBON_MISSILE_CAPACITY)
            while (newCap < requiredMissiles) {
                newCap *= 2
            }
            ribbonBufferMissileCapacity = newCap
            ribbonVertexBuffer =
                allocateDirectFloatBuffer(
                    newCap * VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE * VfxBatchBuilder.RIBBON_VERTEX_FLOATS,
                )
            resized = true
        }
        if (ribbonVboMissileCapacity < ribbonBufferMissileCapacity) {
            ribbonVboMissileCapacity = ribbonBufferMissileCapacity
            resized = true
        }
        return resized
    }

    private fun initInstancedParticleBuffer() {
        val vbos = IntArray(1)
        GLES30.glGenBuffers(1, vbos, 0)
        particleInstanceVbo = vbos[0]
        particleVboCapacity = particleBufferCapacity

        GLES30.glBindVertexArray(particleMesh.vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleInstanceVbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            particleVboCapacity * VfxBatchBuilder.PARTICLE_INSTANCE_STRIDE_BYTES,
            null,
            GLES30.GL_STREAM_DRAW,
        )

        val stride = VfxBatchBuilder.PARTICLE_INSTANCE_STRIDE_BYTES
        // location 3: aInstPos (vec3)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glVertexAttribDivisor(3, 1)
        // location 4: aInstScale (vec3)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glVertexAttribDivisor(4, 1)
        // location 5: aInstColor (vec3)
        GLES30.glEnableVertexAttribArray(5)
        GLES30.glVertexAttribPointer(5, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glVertexAttribDivisor(5, 1)
        // location 6: aInstAlphaGlow (vec2: alpha, coreGlow)
        GLES30.glEnableVertexAttribArray(6)
        GLES30.glVertexAttribPointer(6, 2, GLES30.GL_FLOAT, false, stride, 9 * 4)
        GLES30.glVertexAttribDivisor(6, 1)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun initMissileRibbonBuffers() {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        ribbonVao = vaos[0]
        ribbonVbo = bufs[0]
        ribbonIbo = bufs[1]
        ribbonVboMissileCapacity = ribbonBufferMissileCapacity

        GLES30.glBindVertexArray(ribbonVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ribbonVbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            ribbonVboMissileCapacity *
                VfxBatchBuilder.RIBBON_VERTICES_PER_MISSILE *
                VfxBatchBuilder.RIBBON_VERTEX_STRIDE_BYTES,
            null,
            GLES30.GL_STREAM_DRAW,
        )

        val stride = VfxBatchBuilder.RIBBON_VERTEX_STRIDE_BYTES
        // location 0: aPos (vec3)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        // location 1: aColor (vec3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        // location 2: aAlpha (float)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, stride, 6 * 4)
        // location 3: aAcross (float)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 7 * 4)

        uploadMissileRibbonIndices(ribbonVboMissileCapacity)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadMissileRibbonIndices(missileCapacity: Int) {
        val indices = VfxBatchBuilder.buildMissileRibbonIndices(missileCapacity)
        val iBuf =
            ByteBuffer
                .allocateDirect(indices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer()
                .put(indices)
        iBuf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ribbonIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)
    }

    private fun allocateDirectFloatBuffer(floatCount: Int): FloatBuffer =
        ByteBuffer
            .allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    private fun drawBeamSegment(
        x1: Float,
        y1: Float,
        z1: Float,
        x2: Float,
        y2: Float,
        z2: Float,
        width: Float,
        r: Float,
        g: Float,
        b: Float,
        alpha: Float,
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val dz = z2 - z1
        val length = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        val ux = dx / length
        val uy = dy / length
        val uz = dz / length
        setAlignedBasisTransform((x1 + x2) * 0.5f, (y1 + y2) * 0.5f, (z1 + z2) * 0.5f, ux, uy, uz, width, length)

        drawMeshVfx(cylMesh, r, g, b, alpha, 0.9f)
    }

    private fun bindLightingUniforms(u: LightUniforms) {
        val atm = simulation.atmosphere
        GLES30.glUniform3f(u.uCameraPos, currentCamX, currentCamY, currentCamZ)
        GLES30.glUniform3f(u.uSunDir, atm.sunDirX, atm.sunDirY, atm.sunDirZ)
        GLES30.glUniform3f(u.uSunColor, atm.sunR, atm.sunG, atm.sunB)
        GLES30.glUniform1f(u.uSunIntensity, atm.sunIntensity)
        GLES30.glUniform3f(u.uAmbientSky, atm.ambientSkyR, atm.ambientSkyG, atm.ambientSkyB)
        GLES30.glUniform3f(u.uAmbientGround, atm.ambientGroundR, atm.ambientGroundG, atm.ambientGroundB)
        GLES30.glUniform3f(u.uFogColor, atm.fogR, atm.fogG, atm.fogB)
        GLES30.glUniform1f(u.uFogDensity, atm.fogDensity)
        GLES30.glUniform1i(u.uNumLights, activeLightCount)
        if (activeLightCount > 0) {
            GLES30.glUniform4fv(u.uLightPosRad, activeLightCount, lightPosRad, 0)
            GLES30.glUniform3fv(u.uLightCol, activeLightCount, lightCol, 0)
        }
    }

    private inline fun withBlendPass(
        dstFactor: Int,
        block: () -> Unit,
    ) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, dstFactor)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        try {
            block()
        } finally {
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun setAlignedBasisTransform(
        cx: Float,
        cy: Float,
        cz: Float,
        ux: Float,
        uy: Float,
        uz: Float,
        radialScale: Float,
        axialScale: Float,
    ) {
        val refX = if (abs(uy) > 0.9f) 1f else 0f
        val refY = if (abs(uy) > 0.9f) 0f else 1f
        val refZ = 0f
        var rx = refY * uz - refZ * uy
        var ry = refZ * ux - refX * uz
        var rz = refX * uy - refY * ux
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(0.0001f)
        rx /= rLen
        ry /= rLen
        rz /= rLen
        val fx = uy * rz - uz * ry
        val fy = uz * rx - ux * rz
        val fz = ux * ry - uy * rx

        modelMatrix[0] = rx * radialScale
        modelMatrix[1] = ry * radialScale
        modelMatrix[2] = rz * radialScale
        modelMatrix[3] = 0f
        modelMatrix[4] = ux * axialScale
        modelMatrix[5] = uy * axialScale
        modelMatrix[6] = uz * axialScale
        modelMatrix[7] = 0f
        modelMatrix[8] = fx * radialScale
        modelMatrix[9] = fy * radialScale
        modelMatrix[10] = fz * radialScale
        modelMatrix[11] = 0f
        modelMatrix[12] = cx
        modelMatrix[13] = cy
        modelMatrix[14] = cz
        modelMatrix[15] = 1f
    }

    private fun setTransform(
        x: Float,
        y: Float,
        z: Float,
        yawDeg: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
    }

    private fun drawMeshPbr(
        mesh: GlMesh,
        ar: Float,
        ag: Float,
        ab: Float,
        er: Float,
        eg: Float,
        eb: Float,
        metallic: Float,
        roughness: Float,
        texMix: Float,
    ) {
        if (shadowDepthPass) {
            GLES30.glUniformMatrix4fv(uShadowDepthModel, 1, false, modelMatrix, 0)
            mesh.draw()
            return
        }
        GLES30.glUniformMatrix4fv(uEntityModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uEntityAlbedo, ar, ag, ab)
        GLES30.glUniform3f(uEntityEmissive, er, eg, eb)
        GLES30.glUniform1f(uEntityMetallic, metallic)
        GLES30.glUniform1f(uEntityRoughness, roughness)
        GLES30.glUniform1f(uEntityTexMix, texMix)
        mesh.draw()
    }

    private fun drawMeshVfx(
        mesh: GlMesh,
        r: Float,
        g: Float,
        b: Float,
        alpha: Float,
        coreGlow: Float,
    ) {
        GLES30.glUniformMatrix4fv(uVfxModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uVfxColor, r, g, b)
        GLES30.glUniform1f(uVfxAlpha, alpha)
        GLES30.glUniform1f(uVfxCoreGlow, coreGlow)
        mesh.draw()
    }

    private fun initSkyQuad() {
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        skyVao = vaos[0]
        GLES30.glBindVertexArray(skyVao)
        val buf =
            ByteBuffer
                .allocateDirect(quad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(quad)
        buf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 2 * 4, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun createSolidFallbackTexture(
        r: Int,
        g: Int,
        b: Int,
    ): Int {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texIds[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val pixel =
            ByteBuffer.allocateDirect(4).apply {
                put(r.toByte())
                put(g.toByte())
                put(b.toByte())
                put(255.toByte())
                position(0)
            }
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixel)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texIds[0]
    }

    private fun initShadowMapFbo() {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        shadowFbo = fbos[0]
        shadowDepthTex = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_DEPTH_COMPONENT24,
            ShadowMapMath.SHADOW_MAP_SIZE,
            ShadowMapMath.SHADOW_MAP_SIZE,
            0,
            GLES30.GL_DEPTH_COMPONENT,
            GLES30.GL_UNSIGNED_INT,
            null,
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D,
            shadowDepthTex,
            0,
        )
        GLES30.glDrawBuffers(1, singleNoneDrawBuffer, 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)

        shadowMapReady = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun releaseHdrAndBloomFbos() {
        if (hdrFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(hdrFbo), 0)
        if (hdrColorTex != 0) GLES30.glDeleteTextures(1, intArrayOf(hdrColorTex), 0)
        if (hdrDepthRbo != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(hdrDepthRbo), 0)
        if (bloomFboA != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(bloomFboA), 0)
        if (bloomTexA != 0) GLES30.glDeleteTextures(1, intArrayOf(bloomTexA), 0)
        if (bloomFboB != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(bloomFboB), 0)
        if (bloomTexB != 0) GLES30.glDeleteTextures(1, intArrayOf(bloomTexB), 0)
        hdrFbo = 0
        hdrColorTex = 0
        hdrDepthRbo = 0
        bloomFboA = 0
        bloomTexA = 0
        bloomFboB = 0
        bloomTexB = 0
        hdrReady = false
    }

    private fun createFloatColorTexture(
        w: Int,
        h: Int,
        internalFormat: Int,
        format: Int,
        type: Int,
    ): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFormat, w, h, 0, format, type, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun tryInitHdrWithFormat(
        w: Int,
        h: Int,
        internalFormat: Int,
        format: Int,
        type: Int,
    ): Boolean {
        val fbos = IntArray(3)
        val rbos = IntArray(1)
        GLES30.glGenFramebuffers(3, fbos, 0)
        GLES30.glGenRenderbuffers(1, rbos, 0)

        hdrFbo = fbos[0]
        bloomFboA = fbos[1]
        bloomFboB = fbos[2]
        hdrDepthRbo = rbos[0]

        bloomW = (w / 2).coerceAtLeast(1)
        bloomH = (h / 2).coerceAtLeast(1)

        hdrColorTex = createFloatColorTexture(w, h, internalFormat, format, type)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, hdrDepthRbo)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, w, h)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, hdrFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, hdrColorTex, 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, hdrDepthRbo)
        val hdrOk = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE

        bloomTexA = createFloatColorTexture(bloomW, bloomH, internalFormat, format, type)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTexA, 0)
        val bloomAOk = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE

        bloomTexB = createFloatColorTexture(bloomW, bloomH, internalFormat, format, type)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTexB, 0)
        val bloomBOk = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, 0)

        if (hdrOk && bloomAOk && bloomBOk) {
            return true
        }
        releaseHdrAndBloomFbos()
        return false
    }

    private fun initHdrAndBloomFbos(
        w: Int,
        h: Int,
    ) {
        releaseHdrAndBloomFbos()
        if (w <= 0 || h <= 0) return
        // Prefer compact 32-bit packed float GL_R11F_G11F_B10F; fall back to GL_RGBA16F; else direct default FBO
        hdrReady = tryInitHdrWithFormat(
            w,
            h,
            GLES30.GL_R11F_G11F_B10F,
            GLES30.GL_RGB,
            GLES30.GL_UNSIGNED_INT_10F_11F_11F_REV,
        ) ||
            tryInitHdrWithFormat(
                w,
                h,
                GLES30.GL_RGBA16F,
                GLES30.GL_RGBA,
                GLES30.GL_HALF_FLOAT,
            )
    }

    private fun initWeatherParticleMesh() {
        val quadVerts =
            floatArrayOf(
                -0.5f,
                -0.5f,
                0f,
                0f,
                0.5f,
                -0.5f,
                1f,
                0f,
                0.5f,
                0.5f,
                1f,
                1f,
                -0.5f,
                0.5f,
                0f,
                1f,
            )
        val quadIndices = intArrayOf(0, 1, 2, 0, 2, 3)

        val vaos = IntArray(1)
        val vbos = IntArray(3)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(3, vbos, 0)
        weatherVao = vaos[0]
        weatherQuadVbo = vbos[0]
        weatherQuadIbo = vbos[1]
        weatherInstanceVbo = vbos[2]

        GLES30.glBindVertexArray(weatherVao)

        val vBuf =
            ByteBuffer
                .allocateDirect(quadVerts.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(quadVerts)
        vBuf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, weatherQuadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quadVerts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 4 * 4, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 4 * 4, 2 * 4)

        val iBuf =
            ByteBuffer
                .allocateDirect(quadIndices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer()
                .put(quadIndices)
        iBuf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, weatherQuadIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, quadIndices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, weatherInstanceVbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            WeatherParticleSystem.MAX_PARTICLES * WeatherParticleSystem.FLOATS_PER_INSTANCE * 4,
            null,
            GLES30.GL_STREAM_DRAW,
        )
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 4 * 4, 0)
        GLES30.glVertexAttribDivisor(2, 1)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun enqueueAsyncTextureDecode(
        diffuseTexId: Int,
        surfaceTexId: Int,
        resId: Int,
    ) {
        if (isDisposed.get() || texDecodeExecutor.isShutdown) return
        val expectedContextGen = contextGeneration.get()
        val expectedMapGen = mapGeneration.get()
        val resources = appContext.resources
        try {
            texDecodeExecutor.execute {
                try {
                    if (
                        Thread.currentThread().isInterrupted ||
                        isDisposed.get() ||
                        contextGeneration.get() != expectedContextGen ||
                        mapGeneration.get() != expectedMapGen
                    ) {
                        return@execute
                    }
                    val bounds =
                        BitmapFactory.Options().apply {
                            inScaled = false
                            inJustDecodeBounds = true
                        }
                    BitmapFactory.decodeResource(resources, resId, bounds)
                    var sample = 1
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                    while (maxDim / sample > 512) {
                        sample *= 2
                    }
                    val opts =
                        BitmapFactory.Options().apply {
                            inScaled = false
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.RGB_565
                        }
                    val bmp = BitmapFactory.decodeResource(resources, resId, opts)
                    if (bmp != null) {
                        if (
                            Thread.currentThread().isInterrupted ||
                            isDisposed.get() ||
                            contextGeneration.get() != expectedContextGen ||
                            mapGeneration.get() != expectedMapGen
                        ) {
                            bmp.recycle()
                            return@execute
                        }
                        // Synthesize tangent-space normal XY + roughness RGB surface map on worker thread
                        // before offering diffuse bitmap to the GL thread (which recycles it after upload).
                        val surfaceBmp = PbrSurfaceMapGenerator.generateSurfaceBitmap(bmp)
                        if (
                            Thread.currentThread().isInterrupted ||
                            isDisposed.get() ||
                            contextGeneration.get() != expectedContextGen ||
                            mapGeneration.get() != expectedMapGen
                        ) {
                            bmp.recycle()
                            surfaceBmp.recycle()
                            return@execute
                        }
                        pendingTextureUploads.offer(
                            PendingTextureUpload(diffuseTexId, bmp, expectedContextGen, expectedMapGen),
                        )
                        pendingTextureUploads.offer(
                            PendingTextureUpload(surfaceTexId, surfaceBmp, expectedContextGen, expectedMapGen),
                        )
                        if (isDisposed.get()) {
                            drainPendingTextureUploads()
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun uploadBitmapToTexture(
        texId: Int,
        bmp: Bitmap,
    ) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }
}

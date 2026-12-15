package com.example.render

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.GraphicsRecoveryBanner
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.game.GameSimulation
import com.example.ui.GameViewModel
import com.example.ui.theme.AtomStrikeTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.nio.Buffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowGLES20::class, ShadowGLES30::class, ShadowGLUtils::class])
class RendererLifecycleAndShaderGuardTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var appContext: Application
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation

    @Before
    fun setUp() {
        ShadowGLES30.reset()
        ShadowGLUtils.reset()
        appContext = ApplicationProvider.getApplicationContext()
        soundEngine = ProceduralSoundEngine(appContext)
        simulation = GameSimulation(soundEngine)
    }

    @After
    fun tearDown() {
        soundEngine.release()
    }

    @Test
    fun switchingMaps20Times_releasesEveryReplacedTerrainMeshWithZeroLeakedHandles() {
        val renderer = AtomStrikeRenderer(appContext, simulation)
        try {
            initializeRendererToStage6(renderer)

            val baselineBuffers = ShadowGLES30.liveBuffers.size
            val baselineVaos = ShadowGLES30.liveVaos.size
            val maps = BattleMap.entries

            var currentIdx = maps.indexOf(simulation.selectedMap)
            repeat(20) {
                currentIdx = (currentIdx + 1) % maps.size
                simulation.selectMap(maps[currentIdx])
                renderer.onDrawFrame(null)
            }

            assertEquals(
                "Expected zero leaked VBO/IBO handles across 20 map switches",
                baselineBuffers,
                ShadowGLES30.liveBuffers.size,
            )
            assertEquals(
                "Expected zero leaked VAO handles across 20 map switches",
                baselineVaos,
                ShadowGLES30.liveVaos.size,
            )
            assertTrue(
                "Expected at least 40 deleted terrain buffer handles (VBO+IBO x 20)",
                ShadowGLES30.deletedBuffersCount >= 40,
            )
            assertTrue(
                "Expected at least 20 deleted terrain VAO handles",
                ShadowGLES30.deletedVaosCount >= 20,
            )
        } finally {
            renderer.dispose()
        }
    }

    @Test
    fun stalePendingTextureUploads_areRecycledAndNeverUploaded() {
        val renderer = AtomStrikeRenderer(appContext, simulation)
        try {
            initializeRendererToStage6(renderer)

            val currentCtxGen = getAtomicIntField(renderer, "contextGeneration").get()
            val currentMapGen = getAtomicIntField(renderer, "mapGeneration").get()
            val queue = getPendingUploadQueue(renderer)
            // Clear any uploads that may have been queued by async decode
            while (true) {
                val item = queue.poll() ?: break
                val bmp =
                    item.javaClass
                        .getDeclaredField("bitmap")
                        .apply { isAccessible = true }
                        .get(item) as Bitmap
                bmp.recycle()
            }
            ShadowGLUtils.reset()

            val staleContextBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)
            val staleMapBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)
            val currentBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)

            queue.offer(newPendingUpload(101, staleContextBmp, currentCtxGen - 1, currentMapGen))
            queue.offer(newPendingUpload(102, staleMapBmp, currentCtxGen, currentMapGen - 1))
            queue.offer(newPendingUpload(103, currentBmp, currentCtxGen, currentMapGen))

            renderer.onDrawFrame(null)

            assertTrue("Stale context-generation bitmap must be recycled", staleContextBmp.isRecycled)
            assertTrue("Stale map-generation bitmap must be recycled", staleMapBmp.isRecycled)
            assertTrue("Current bitmap must be recycled after upload", currentBmp.isRecycled)
            assertFalse("Stale context bitmap must never be uploaded", ShadowGLUtils.uploadedBitmaps.contains(staleContextBmp))
            assertFalse("Stale map bitmap must never be uploaded", ShadowGLUtils.uploadedBitmaps.contains(staleMapBmp))
            assertEquals("Only the current bitmap should be uploaded", listOf(103), ShadowGLUtils.uploadedTexIds)

            // Verify onSurfaceCreated increments contextGeneration and drains/recycles queued bitmaps
            val queuedBeforeRecreate = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)
            queue.offer(newPendingUpload(104, queuedBeforeRecreate, currentCtxGen, currentMapGen))
            renderer.onSurfaceCreated(null, null)

            assertEquals(currentCtxGen + 1, getAtomicIntField(renderer, "contextGeneration").get())
            assertTrue("Queued bitmap must be recycled on surface recreation", queuedBeforeRecreate.isRecycled)
            assertTrue("Queue must be empty after onSurfaceCreated", queue.isEmpty())
        } finally {
            renderer.dispose()
        }
    }

    @Test
    fun renderer_storesApplicationContext_andDisposeCleansUpSafely() {
        val fakeActivityContext =
            object : ContextWrapper(appContext) {
                override fun getApplicationContext(): Context = appContext
            }

        val renderer = AtomStrikeRenderer(fakeActivityContext, simulation)
        val storedAppContext =
            AtomStrikeRenderer::class.java
                .getDeclaredField("appContext")
                .apply { isAccessible = true }
                .get(renderer) as Context
        assertSame("Renderer must store applicationContext, not Activity context", appContext, storedAppContext)

        assertNotNull(simulation.screenProjector)
        assertNotNull(simulation.screenRaycaster)
        assertNotNull(simulation.screenRayUnprojector)

        val pendingBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)
        getPendingUploadQueue(renderer).offer(newPendingUpload(201, pendingBmp, 1, 0))

        renderer.dispose()

        assertNull("dispose() must clear simulation.screenProjector", simulation.screenProjector)
        assertNull("dispose() must clear simulation.screenRaycaster", simulation.screenRaycaster)
        assertNull("dispose() must clear simulation.screenRayUnprojector", simulation.screenRayUnprojector)
        assertTrue("dispose() must recycle queued bitmaps", pendingBmp.isRecycled)

        val executor =
            AtomStrikeRenderer::class.java
                .getDeclaredField("texDecodeExecutor")
                .apply { isAccessible = true }
                .get(renderer) as ExecutorService
        assertTrue("dispose() must shut down texDecodeExecutor", executor.isShutdown)
    }

    @Test
    fun dispose_doesNotClearProjectorOwnedByNewerRenderer() {
        val renderer1 = AtomStrikeRenderer(appContext, simulation)
        val renderer2 = AtomStrikeRenderer(appContext, simulation)
        try {
            val projector2 = simulation.screenProjector
            assertNotNull(projector2)

            renderer1.dispose()

            assertSame(
                "Disposing an older renderer must not clear callbacks owned by a newer renderer",
                projector2,
                simulation.screenProjector,
            )
            assertNotNull(simulation.screenRaycaster)
            assertNotNull(simulation.screenRayUnprojector)
        } finally {
            renderer2.dispose()
        }
    }

    @Test
    fun gameViewModel_onCleared_clearsSimulationProjectorCallbacks() {
        val viewModel = GameViewModel(appContext)
        val renderer = AtomStrikeRenderer(appContext, viewModel.simulation)
        try {
            assertNotNull(viewModel.simulation.screenProjector)
            assertNotNull(viewModel.simulation.screenRaycaster)
            assertNotNull(viewModel.simulation.screenRayUnprojector)

            val onCleared = GameViewModel::class.java.getDeclaredMethod("onCleared")
            onCleared.isAccessible = true
            onCleared.invoke(viewModel)

            assertNull(viewModel.simulation.screenProjector)
            assertNull(viewModel.simulation.screenRaycaster)
            assertNull(viewModel.simulation.screenRayUnprojector)
        } finally {
            renderer.dispose()
        }
    }

    @Test
    fun glShaders_createProgram_deletesShaderHandlesOnCompileAndLinkFailure() {
        // 1. Vertex compile failure
        ShadowGLES30.reset()
        ShadowGLES30.failVertexCompile = true
        assertEquals(0, GlShaders.createProgram(GlShaders.SKY_VERTEX, GlShaders.SKY_FRAGMENT))
        assertTrue("No shader handles should leak on vertex compile failure", ShadowGLES30.liveShaders.isEmpty())
        assertTrue("No program should be created on vertex compile failure", ShadowGLES30.livePrograms.isEmpty())

        // 2. Fragment compile failure
        ShadowGLES30.reset()
        ShadowGLES30.failFragmentCompile = true
        assertEquals(0, GlShaders.createProgram(GlShaders.SKY_VERTEX, GlShaders.SKY_FRAGMENT))
        assertTrue("Vertex shader must be deleted on fragment compile failure", ShadowGLES30.liveShaders.isEmpty())
        assertTrue("No program should be created on fragment compile failure", ShadowGLES30.livePrograms.isEmpty())

        // 3. Program link failure
        ShadowGLES30.reset()
        ShadowGLES30.failAllLinks = true
        assertEquals(0, GlShaders.createProgram(GlShaders.SKY_VERTEX, GlShaders.SKY_FRAGMENT))
        assertTrue("Both shader handles must be deleted on link failure", ShadowGLES30.liveShaders.isEmpty())
        assertTrue("Failed program must be deleted on link failure", ShadowGLES30.livePrograms.isEmpty())
        assertEquals("Expected 2 deleted shader handles on link failure", 2, ShadowGLES30.deletedShadersCount)
    }

    @Test
    fun coreShaderLinkFailures_skipZeroProgramCallsAndNotifyOnce() {
        val coreShaderMarkers = listOf("uSkyZenith", "uGroundTex", "uArmorTex")
        for (marker in coreShaderMarkers) {
            ShadowGLES30.reset()
            ShadowGLES30.failLinkWhenSourceContains = marker

            var failureCallbacks = 0
            val renderer =
                AtomStrikeRenderer(appContext, simulation) {
                    failureCallbacks += 1
                }
            try {
                initializeRendererToStage6(renderer)
                // Run several regular render frames
                repeat(3) { renderer.onDrawFrame(null) }

                assertFalse(
                    "Renderer must never call glUseProgram(0) when $marker fails to link",
                    ShadowGLES30.useProgramCalls.contains(0),
                )
                assertFalse(
                    "Renderer must never query uniform locations on program 0 when $marker fails to link",
                    ShadowGLES30.getUniformLocationProgramCalls.contains(0),
                )
                assertEquals(
                    "Core shader failure callback should fire once for $marker",
                    1,
                    failureCallbacks,
                )
            } finally {
                renderer.dispose()
            }
        }
    }

    @Test
    fun graphicsRecoveryBanner_showsPlainCopyAndInvokesRetry() {
        var retried = false
        composeRule.setContent {
            AtomStrikeTheme {
                GraphicsRecoveryBanner(onRetry = { retried = true })
            }
        }

        composeRule.onNodeWithTag("graphics_recovery_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Display issue detected").assertIsDisplayed()
        composeRule
            .onNodeWithText("3D graphics couldn't load properly. Tap Retry to reload the battlefield.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("graphics_recovery_retry_button").assertIsDisplayed().performClick()

        assertTrue("Clicking Retry must invoke onRetry callback", retried)
    }

    private fun initializeRendererToStage6(renderer: AtomStrikeRenderer) {
        renderer.onSurfaceCreated(null, null)
        renderer.onSurfaceChanged(null, 1080, 1920)
        // Stages 0..5 -> 6
        repeat(6) {
            renderer.onDrawFrame(null)
        }
    }

    private fun getAtomicIntField(
        renderer: AtomStrikeRenderer,
        name: String,
    ): AtomicInteger {
        val field = AtomStrikeRenderer::class.java.getDeclaredField(name)
        field.isAccessible = true
        return field.get(renderer) as AtomicInteger
    }

    @Suppress("UNCHECKED_CAST")
    private fun getPendingUploadQueue(renderer: AtomStrikeRenderer): ConcurrentLinkedQueue<Any> {
        val field = AtomStrikeRenderer::class.java.getDeclaredField("pendingTextureUploads")
        field.isAccessible = true
        return field.get(renderer) as ConcurrentLinkedQueue<Any>
    }

    private fun newPendingUpload(
        texId: Int,
        bitmap: Bitmap,
        ctxGen: Int,
        mapGen: Int,
    ): Any {
        val clazz = Class.forName("com.example.render.AtomStrikeRenderer\$PendingTextureUpload")
        val ctor =
            clazz.getDeclaredConstructor(
                Int::class.javaPrimitiveType,
                Bitmap::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            )
        ctor.isAccessible = true
        return ctor.newInstance(texId, bitmap, ctxGen, mapGen)
    }
}

@Implements(GLES30::class)
class ShadowGLES30 {
    companion object {
        private var nextId = 1
        val liveBuffers = mutableSetOf<Int>()
        val liveVaos = mutableSetOf<Int>()
        val liveShaders = mutableSetOf<Int>()
        val livePrograms = mutableSetOf<Int>()
        val shaderSources = mutableMapOf<Int, String>()
        val programShaders = mutableMapOf<Int, MutableList<Int>>()
        val useProgramCalls = mutableListOf<Int>()
        val getUniformLocationProgramCalls = mutableListOf<Int>()

        var deletedBuffersCount = 0
        var deletedVaosCount = 0
        var deletedShadersCount = 0
        var lastBoundTextureId = 0

        var failVertexCompile = false
        var failFragmentCompile = false
        var failAllLinks = false
        var failLinkWhenSourceContains: String? = null

        internal val shaderTypes = mutableMapOf<Int, Int>()
        internal val shaderCompileOk = mutableMapOf<Int, Boolean>()
        internal val programLinkOk = mutableMapOf<Int, Boolean>()

        internal fun allocId(): Int = nextId++

        fun reset() {
            nextId = 1
            liveBuffers.clear()
            liveVaos.clear()
            liveShaders.clear()
            livePrograms.clear()
            shaderSources.clear()
            programShaders.clear()
            useProgramCalls.clear()
            getUniformLocationProgramCalls.clear()
            shaderTypes.clear()
            shaderCompileOk.clear()
            programLinkOk.clear()
            deletedBuffersCount = 0
            deletedVaosCount = 0
            deletedShadersCount = 0
            lastBoundTextureId = 0
            failVertexCompile = false
            failFragmentCompile = false
            failAllLinks = false
            failLinkWhenSourceContains = null
        }

        @JvmStatic
        @Implementation
        fun glGenVertexArrays(
            n: Int,
            arrays: IntArray,
            offset: Int,
        ) {
            for (i in 0 until n) {
                val id = allocId()
                arrays[offset + i] = id
                liveVaos.add(id)
            }
        }

        @JvmStatic
        @Implementation
        fun glDeleteVertexArrays(
            n: Int,
            arrays: IntArray,
            offset: Int,
        ) {
            for (i in 0 until n) {
                val id = arrays[offset + i]
                if (liveVaos.remove(id)) {
                    deletedVaosCount++
                }
            }
        }

        @JvmStatic
        @Implementation
        fun glBindVertexArray(array: Int) {}
    }
}

@Implements(GLES20::class)
class ShadowGLES20 {
    companion object {
        @JvmStatic
        @Implementation
        fun glGenBuffers(
            n: Int,
            buffers: IntArray,
            offset: Int,
        ) {
            for (i in 0 until n) {
                val id = ShadowGLES30.allocId()
                buffers[offset + i] = id
                ShadowGLES30.liveBuffers.add(id)
            }
        }

        @JvmStatic
        @Implementation
        fun glDeleteBuffers(
            n: Int,
            buffers: IntArray,
            offset: Int,
        ) {
            for (i in 0 until n) {
                val id = buffers[offset + i]
                if (ShadowGLES30.liveBuffers.remove(id)) {
                    ShadowGLES30.deletedBuffersCount++
                }
            }
        }

        @JvmStatic
        @Implementation
        fun glBindBuffer(
            target: Int,
            buffer: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glBufferData(
            target: Int,
            size: Int,
            data: Buffer?,
            usage: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glEnableVertexAttribArray(index: Int) {}

        @JvmStatic
        @Implementation
        fun glVertexAttribPointer(
            indx: Int,
            size: Int,
            type: Int,
            normalized: Boolean,
            stride: Int,
            offset: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glGenTextures(
            n: Int,
            textures: IntArray,
            offset: Int,
        ) {
            for (i in 0 until n) {
                textures[offset + i] = ShadowGLES30.allocId()
            }
        }

        @JvmStatic
        @Implementation
        fun glBindTexture(
            target: Int,
            texture: Int,
        ) {
            ShadowGLES30.lastBoundTextureId = texture
        }

        @JvmStatic
        @Implementation
        fun glTexParameteri(
            target: Int,
            pname: Int,
            param: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glTexImage2D(
            target: Int,
            level: Int,
            internalformat: Int,
            width: Int,
            height: Int,
            border: Int,
            format: Int,
            type: Int,
            pixels: Buffer?,
        ) {}

        @JvmStatic
        @Implementation
        fun glGenerateMipmap(target: Int) {}

        @JvmStatic
        @Implementation
        fun glActiveTexture(texture: Int) {}

        @JvmStatic
        @Implementation
        fun glCreateShader(type: Int): Int {
            val id = ShadowGLES30.allocId()
            ShadowGLES30.liveShaders.add(id)
            ShadowGLES30.shaderTypes[id] = type
            return id
        }

        @JvmStatic
        @Implementation
        fun glShaderSource(
            shader: Int,
            string: String,
        ) {
            ShadowGLES30.shaderSources[shader] = string
        }

        @JvmStatic
        @Implementation
        fun glCompileShader(shader: Int) {
            val type = ShadowGLES30.shaderTypes[shader]
            val failed =
                (type == GLES30.GL_VERTEX_SHADER && ShadowGLES30.failVertexCompile) ||
                    (type == GLES30.GL_FRAGMENT_SHADER && ShadowGLES30.failFragmentCompile)
            ShadowGLES30.shaderCompileOk[shader] = !failed
        }

        @JvmStatic
        @Implementation
        fun glGetShaderiv(
            shader: Int,
            pname: Int,
            params: IntArray,
            offset: Int,
        ) {
            if (pname == GLES30.GL_COMPILE_STATUS) {
                params[offset] = if (ShadowGLES30.shaderCompileOk[shader] == true) 1 else 0
            }
        }

        @JvmStatic
        @Implementation
        fun glGetShaderInfoLog(shader: Int): String = "mock shader log"

        @JvmStatic
        @Implementation
        fun glDeleteShader(shader: Int) {
            if (ShadowGLES30.liveShaders.remove(shader)) {
                ShadowGLES30.deletedShadersCount++
            }
        }

        @JvmStatic
        @Implementation
        fun glCreateProgram(): Int {
            val id = ShadowGLES30.allocId()
            ShadowGLES30.livePrograms.add(id)
            ShadowGLES30.programShaders[id] = mutableListOf()
            return id
        }

        @JvmStatic
        @Implementation
        fun glAttachShader(
            program: Int,
            shader: Int,
        ) {
            ShadowGLES30.programShaders.getOrPut(program) { mutableListOf() }.add(shader)
        }

        @JvmStatic
        @Implementation
        fun glLinkProgram(program: Int) {
            val attached = ShadowGLES30.programShaders[program].orEmpty()
            val marker = ShadowGLES30.failLinkWhenSourceContains
            val matchesMarker = marker != null && attached.any { ShadowGLES30.shaderSources[it]?.contains(marker) == true }
            ShadowGLES30.programLinkOk[program] = !(ShadowGLES30.failAllLinks || matchesMarker)
        }

        @JvmStatic
        @Implementation
        fun glGetProgramiv(
            program: Int,
            pname: Int,
            params: IntArray,
            offset: Int,
        ) {
            if (pname == GLES30.GL_LINK_STATUS) {
                params[offset] = if (ShadowGLES30.programLinkOk[program] == true) 1 else 0
            }
        }

        @JvmStatic
        @Implementation
        fun glGetProgramInfoLog(program: Int): String = "mock program link log"

        @JvmStatic
        @Implementation
        fun glDeleteProgram(program: Int) {
            ShadowGLES30.livePrograms.remove(program)
        }

        @JvmStatic
        @Implementation
        fun glUseProgram(program: Int) {
            ShadowGLES30.useProgramCalls.add(program)
        }

        @JvmStatic
        @Implementation
        fun glGetUniformLocation(
            program: Int,
            name: String,
        ): Int {
            ShadowGLES30.getUniformLocationProgramCalls.add(program)
            return if (program == 0) -1 else 1
        }

        @JvmStatic
        @Implementation
        fun glEnable(cap: Int) {}

        @JvmStatic
        @Implementation
        fun glDisable(cap: Int) {}

        @JvmStatic
        @Implementation
        fun glDepthFunc(func: Int) {}

        @JvmStatic
        @Implementation
        fun glDepthMask(flag: Boolean) {}

        @JvmStatic
        @Implementation
        fun glCullFace(mode: Int) {}

        @JvmStatic
        @Implementation
        fun glBlendFunc(
            sfactor: Int,
            dfactor: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glViewport(
            x: Int,
            y: Int,
            width: Int,
            height: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glClearColor(
            red: Float,
            green: Float,
            blue: Float,
            alpha: Float,
        ) {}

        @JvmStatic
        @Implementation
        fun glClear(mask: Int) {}

        @JvmStatic
        @Implementation
        fun glDrawArrays(
            mode: Int,
            first: Int,
            count: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glDrawElements(
            mode: Int,
            count: Int,
            type: Int,
            offset: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform1i(
            location: Int,
            x: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform1f(
            location: Int,
            x: Float,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform2f(
            location: Int,
            x: Float,
            y: Float,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform3f(
            location: Int,
            x: Float,
            y: Float,
            z: Float,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform3fv(
            location: Int,
            count: Int,
            v: FloatArray,
            offset: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniform4fv(
            location: Int,
            count: Int,
            v: FloatArray,
            offset: Int,
        ) {}

        @JvmStatic
        @Implementation
        fun glUniformMatrix4fv(
            location: Int,
            count: Int,
            transpose: Boolean,
            value: FloatArray,
            offset: Int,
        ) {}
    }
}

@Implements(GLUtils::class)
class ShadowGLUtils {
    companion object {
        val uploadedTexIds = mutableListOf<Int>()
        val uploadedBitmaps = mutableListOf<Bitmap>()

        fun reset() {
            uploadedTexIds.clear()
            uploadedBitmaps.clear()
        }

        @JvmStatic
        @Implementation
        fun texImage2D(
            target: Int,
            level: Int,
            bitmap: Bitmap,
            border: Int,
        ) {
            uploadedBitmaps.add(bitmap)
            // Capture the most recently bound texture via ShadowGLES30 if needed;
            // we track bound texId in ShadowGLES30 via glBindTexture below.
            uploadedTexIds.add(ShadowGLES30.lastBoundTextureId)
        }
    }
}

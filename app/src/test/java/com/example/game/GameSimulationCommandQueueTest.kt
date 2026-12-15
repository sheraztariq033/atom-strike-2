package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.data.BattleMap
import com.example.data.DifficultyMode
import com.example.data.SiloSkin
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationCommandQueueTest {
    private lateinit var soundEngine: ProceduralSoundEngine
    private lateinit var simulation: GameSimulation
    private val latestHud = AtomicReference<GameHudState?>(null)
    private var lastEndedRunId: Long = -1L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        soundEngine =
            ProceduralSoundEngine(context).apply {
                sfxEnabled = false
                hapticsEnabled = false
            }
        simulation = GameSimulation(soundEngine)
        simulation.listener =
            object : SimulationListener {
                override fun onHudSnapshot(state: GameHudState) {
                    latestHud.set(state)
                }

                override fun onRunEnded(
                    runId: Long,
                    score: Int,
                    wave: Int,
                    kills: Int,
                    bossesDefeated: Int,
                    difficulty: DifficultyMode,
                    skin: SiloSkin,
                    map: BattleMap,
                ) {
                    lastEndedRunId = runId
                }
            }
    }

    @After
    fun tearDown() {
        simulation.listener = null
        soundEngine.release()
    }

    @Test
    fun mutatorsCompleteImmediatelyWhileSimulatedRenderPassRuns() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        val renderPassStarted = CountDownLatch(1)
        val allowRenderPassToFinish = CountDownLatch(1)
        val renderPassActive = AtomicBoolean(false)

        val glThread =
            Thread({
                // Simulate a slow OpenGL ES render pass reading GL-thread-owned simulation state
                simulation.drainPendingCommands()
                simulation.step(0.016f)
                renderPassActive.set(true)
                renderPassStarted.countDown()
                // Hold the GL thread busy in simulated draw calls for up to 500ms until worker finishes
                allowRenderPassToFinish.await(500, TimeUnit.MILLISECONDS)
                renderPassActive.set(false)
            }, "Simulated-GLThread")
        glThread.start()

        assertTrue("GL thread should enter render pass", renderPassStarted.await(2, TimeUnit.SECONDS))

        val workerElapsedNanos = AtomicLong(-1L)
        val workerDone = CountDownLatch(1)
        val workerThread =
            Thread({
                val start = System.nanoTime()
                simulation.onBattlefieldTouchDown(1.5f, 0f, -12f)
                simulation.onBattlefieldTouchMove(2.5f, 0f, -14f)
                simulation.onBattlefieldScreenTouchDown(320f, 480f)
                simulation.onBattlefieldScreenTouchMove(360f, 500f)
                simulation.onBattlefieldTouchUp()
                simulation.togglePause()
                workerElapsedNanos.set(System.nanoTime() - start)
                workerDone.countDown()
            }, "Simulated-MainThread")
        workerThread.start()

        // Must complete immediately while the GL thread is still blocked in its render pass
        assertTrue(
            "Worker mutators blocked during render pass!",
            workerDone.await(100, TimeUnit.MILLISECONDS),
        )
        assertTrue(
            "Render pass should still be active when worker mutators return",
            renderPassActive.get(),
        )
        val elapsedMs = workerElapsedNanos.get() / 1_000_000.0
        assertTrue("Enqueue overhead should be < 25ms, was ${elapsedMs}ms", elapsedMs < 25.0)

        allowRenderPassToFinish.countDown()
        glThread.join(2_000)

        // Next frame drains the queued commands and commits togglePause
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PAUSED, simulation.phase)
    }

    @Test
    fun fastTapWithinSingleFramePreservesFifoAndFiresBeforeClearingPointer() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)
        assertEquals(0, simulation.missiles.size)

        // Fast tap: ACTION_DOWN immediately followed by ACTION_UP in the same frame
        simulation.onBattlefieldTouchDown(0f, 0f, -12f)
        simulation.onBattlefieldTouchUp()

        // Neither command has applied until the GL thread drains the queue
        assertEquals(0, simulation.missiles.size)

        simulation.drainPendingCommands()

        assertTrue("Fast tap must fire a salvo before TouchUp clears pointerActive", simulation.missiles.isNotEmpty())
        assertFalse("TouchUp must clear pointerActive after TouchDown fires", simulation.pointerActive)
    }

    @Test
    fun screenTouchRaycastingRunsOnlyOnGlThreadAndCoalescesConsecutiveMoves() {
        simulation.startNewRun()
        simulation.drainPendingCommands()

        val raycastCalls = AtomicInteger(0)
        val raycastThreads = mutableListOf<String>()
        val raycastCoords = mutableListOf<Pair<Float, Float>>()

        simulation.screenRaycaster = { sx, sy, outHit ->
            raycastCalls.incrementAndGet()
            raycastThreads.add(Thread.currentThread().name)
            raycastCoords.add(sx to sy)
            outHit[0] = sx * 0.01f
            outHit[1] = 0f
            outHit[2] = -10f - sy * 0.01f
            true
        }

        // Enqueue from a simulated UI thread: down + 5 consecutive moves + up
        val uiThread =
            Thread({
                simulation.onBattlefieldScreenTouchDown(100f, 200f)
                simulation.onBattlefieldScreenTouchMove(110f, 210f)
                simulation.onBattlefieldScreenTouchMove(120f, 220f)
                simulation.onBattlefieldScreenTouchMove(130f, 230f)
                simulation.onBattlefieldScreenTouchMove(140f, 240f)
                simulation.onBattlefieldScreenTouchMove(150f, 250f)
                simulation.onBattlefieldTouchUp()
            }, "UI-TouchThread")
        uiThread.start()
        uiThread.join(2_000)

        // Zero raycasts on UI thread
        assertEquals(0, raycastCalls.get())

        // Drain on simulated GL thread
        val glThread =
            Thread({
                simulation.drainPendingCommands()
            }, "GL-RenderThread")
        glThread.start()
        glThread.join(2_000)

        // 1 raycast for TouchDown + 1 coalesced raycast for the 5 consecutive TouchMoves
        assertEquals(2, raycastCalls.get())
        assertTrue(raycastThreads.all { it == "GL-RenderThread" })
        assertEquals(100f to 200f, raycastCoords[0])
        assertEquals(150f to 250f, raycastCoords[1])
        assertEquals(1.50f, simulation.pointerTargetX, 0.001f)
        assertEquals(-12.50f, simulation.pointerTargetZ, 0.001f)
        assertTrue("ScreenTouchDown should have fired a salvo", simulation.missiles.isNotEmpty())
        assertFalse("TouchUp should clear pointerActive", simulation.pointerActive)
    }

    @Test
    fun onPauseFlushCommitsPausedPhaseBeforeRenderingHalts() {
        simulation.startNewRun()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.PLAYING, simulation.phase)

        simulation.onBattlefieldTouchDown(0f, 0f, -12f)
        simulation.drainPendingCommands()
        assertTrue(simulation.pointerActive)

        // Matches MainActivity ON_PAUSE: viewModel.pauseIfPlaying() -> glView.queueEvent { drainPendingCommands() }
        simulation.pauseIfPlaying()
        simulation.drainPendingCommands()

        assertEquals(GamePhase.PAUSED, simulation.phase)
        assertFalse(simulation.pointerActive)
        val snapshot = latestHud.get()
        assertNotNull(snapshot)
        assertEquals(GamePhase.PAUSED, snapshot?.phase)
    }

    @Test
    fun preGlMountCommandsQueueAndApplyOnFirstDrain() {
        // Simulates GameViewModel.syncProfileToEngine() running before GLSurfaceView mounts
        simulation.setSkin(SiloSkin.OBSIDIAN_STEALTH)
        simulation.setDifficulty(DifficultyMode.OVERDRIVE)
        simulation.selectMap(BattleMap.GLACIER_OUTPOST)
        simulation.selectWarheadMode(WarheadMode.CRYO_SHATTER)

        // First onDrawFrame() drains pending commands
        simulation.drainPendingCommands()

        assertEquals(SiloSkin.OBSIDIAN_STEALTH, simulation.selectedSkin)
        assertEquals(DifficultyMode.OVERDRIVE, simulation.difficulty)
        assertEquals(BattleMap.GLACIER_OUTPOST, simulation.selectedMap)
        assertEquals(WarheadMode.CRYO_SHATTER, simulation.warheadMode)

        // Verify markRunSaveResult drains cleanly for an ended run
        simulation.startNewRun()
        simulation.drainPendingCommands()
        simulation.triggerGameOverForTest()
        simulation.markRunSaveResult(lastEndedRunId, true, listOf(SiloSkin.OBSIDIAN_STEALTH))
        simulation.drainPendingCommands()

        val snapshot = latestHud.get()
        assertNotNull(snapshot)
        assertTrue(snapshot!!.isNewHighScore)
        assertEquals(listOf(SiloSkin.OBSIDIAN_STEALTH), snapshot.newlyUnlockedSkins)

        // Verify superweapon + returnToTitle also drain cleanly
        simulation.startNewRun()
        simulation.activateSuperweapon(SuperweaponType.EMP_PULSE)
        simulation.returnToTitle()
        simulation.drainPendingCommands()
        assertEquals(GamePhase.TITLE, simulation.phase)
    }

    @Test
    fun setMap_isIdempotentAndSkipsPropRebuildWhenMapUnchanged() {
        val initialProps = simulation.canyonProps
        assertEquals(BattleMap.NEW_YORK, simulation.selectedMap)

        // Setting the already-active map should not rebuild canyonProps
        simulation.setMap(BattleMap.NEW_YORK)
        simulation.drainPendingCommands()
        assertTrue("Expected canyonProps instance to be reused when map is unchanged", initialProps === simulation.canyonProps)

        // Switching to a different map updates selectedMap and rebuilds props
        simulation.setMap(BattleMap.LONDON)
        simulation.drainPendingCommands()
        assertEquals(BattleMap.LONDON, simulation.selectedMap)
        val londonProps = simulation.canyonProps
        assertFalse("Expected canyonProps to rebuild when switching maps", initialProps === londonProps)

        // Repeating setMap with LONDON is a no-op
        simulation.setMap(BattleMap.LONDON)
        simulation.drainPendingCommands()
        assertTrue("Expected canyonProps instance to be reused on repeated setMap", londonProps === simulation.canyonProps)
    }

    @Test
    fun microbenchmarkLockFreeCommandQueueEliminatesRenderStalls() {
        simulation.startNewRun()
        simulation.drainPendingCommands()

        val frameCount = 15
        val renderHoldMs = 12L
        val touchSamples = 60

        // 1. Baseline measurement: mutex held across the simulated 12ms render pass
        val baselineLock = Any()
        val baselineRunning = AtomicBoolean(true)
        val baselineReady = CountDownLatch(1)
        val baselineGl =
            Thread({
                baselineReady.countDown()
                repeat(frameCount) {
                    synchronized(baselineLock) {
                        Thread.sleep(renderHoldMs)
                    }
                    Thread.sleep(1L)
                }
                baselineRunning.set(false)
            }, "Baseline-GL")
        baselineGl.start()
        assertTrue(baselineReady.await(1, TimeUnit.SECONDS))

        val baselineLatenciesUs = LongArray(touchSamples)
        for (i in 0 until touchSamples) {
            val t0 = System.nanoTime()
            synchronized(baselineLock) {
                // Simulates acquiring simulation.lock from onTouchEvent
            }
            baselineLatenciesUs[i] = (System.nanoTime() - t0) / 1_000L
            Thread.sleep(2L)
        }
        baselineGl.join(3_000)

        // 2. After measurement: lock-free command queue while GL thread renders without mutex
        val queueReady = CountDownLatch(1)
        val queueGl =
            Thread({
                queueReady.countDown()
                repeat(frameCount) {
                    simulation.drainPendingCommands()
                    simulation.step(0.016f)
                    Thread.sleep(renderHoldMs)
                }
            }, "Queue-GL")
        queueGl.start()
        assertTrue(queueReady.await(1, TimeUnit.SECONDS))

        val queueLatenciesUs = LongArray(touchSamples)
        for (i in 0 until touchSamples) {
            val t0 = System.nanoTime()
            simulation.onBattlefieldScreenTouchMove(100f + i, 200f + i)
            queueLatenciesUs[i] = (System.nanoTime() - t0) / 1_000L
            Thread.sleep(2L)
        }
        queueGl.join(3_000)

        baselineLatenciesUs.sort()
        queueLatenciesUs.sort()

        val baseP50 = baselineLatenciesUs[touchSamples / 2]
        val baseP95 = baselineLatenciesUs[(touchSamples * 95) / 100]
        val baseP99 = baselineLatenciesUs[(touchSamples * 99) / 100]
        val queueP50 = queueLatenciesUs[touchSamples / 2]
        val queueP95 = queueLatenciesUs[(touchSamples * 95) / 100]
        val queueP99 = queueLatenciesUs[(touchSamples * 99) / 100]

        println(
            "Touch Dispatch Microbenchmark (us) — " +
                "Baseline(locked): p50=$baseP50, p95=$baseP95, p99=$baseP99 | " +
                "CommandQueue(lock-free): p50=$queueP50, p95=$queueP95, p99=$queueP99",
        )

        // Baseline experiences multi-millisecond render stalls, whereas lock-free queue stays sub-millisecond
        assertTrue("Expected baseline p95 >= 2000us, got ${baseP95}us", baseP95 >= 2_000L)
        assertTrue("Expected lock-free queue p99 < 1000us (1ms), got ${queueP99}us", queueP99 < 1_000L)
    }
}

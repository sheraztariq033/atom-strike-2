package com.example.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.audio.SoundEffect
import com.example.data.SuperweaponType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameSimulationAudioLifecycleTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun createReadyEngine(): ProceduralSoundEngine =
        runBlocking {
            val engine =
                ProceduralSoundEngine(
                    context = context,
                    ioDispatcher = UnconfinedTestDispatcher(),
                )
            engine.initJob.join()
            val shadowPool = shadowOf(requireNotNull(engine.soundPool))
            for (effect in SoundEffect.entries) {
                shadowPool.notifyPathLoaded(engine.cacheFileFor(effect).absolutePath, true)
            }
            engine
        }

    private fun prepareSimulationWithChargedLaser(engine: ProceduralSoundEngine): GameSimulation {
        val sim = GameSimulation(engine)
        sim.startNewRun()
        sim.drainPendingCommands()
        // Charge orbital laser to 100% by setting laserCharge via reflection or enough score/damage;
        // use declared field to keep test focused on laser lifecycle without depending on wave enemy positions.
        val field = GameSimulation::class.java.getDeclaredField("laserCharge")
        field.isAccessible = true
        field.setFloat(sim, SuperweaponType.ORBITAL_LASER.chargeRequired)
        return sim
    }

    @Test
    fun `orbital laser plays a single managed looping stream across full 4_8s duration and stops on expiration`() {
        val engine = createReadyEngine()
        try {
            val shadowPool = shadowOf(requireNotNull(engine.soundPool))
            val laserPath = engine.cacheFileFor(SoundEffect.LASER).absolutePath
            val sim = prepareSimulationWithChargedLaser(engine)

            sim.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
            sim.drainPendingCommands()

            assertTrue("Orbital laser should be active", sim.orbitalLaserActive)
            assertNotEquals("Laser loop stream should be active", 0, engine.activeLaserStreamId)
            assertTrue("LASER path should have been played", shadowPool.wasPathPlayed(laserPath))
            val initialStreamId = engine.activeLaserStreamId

            // Clear played state in shadow so any stacked per-tick LASER play() calls would be detected
            shadowPool.clearPlayed()

            // Step 4.0 seconds (over 30 ticks of 0.13s) — beam still active, no stacked play() calls
            repeat(80) {
                sim.step(0.05f)
            }
            assertTrue("Orbital laser should still be active at 4.0s", sim.orbitalLaserActive)
            assertEquals("Same managed loop stream should remain active", initialStreamId, engine.activeLaserStreamId)
            assertFalse(
                "Orbital laser ticks must not stack additional SoundEffect.LASER play() calls",
                shadowPool.wasPathPlayed(laserPath),
            )

            // Step remaining 1.0 second to expire the 4.8s beam
            repeat(20) {
                sim.step(0.05f)
            }
            assertFalse("Orbital laser should expire after 4.8s", sim.orbitalLaserActive)
            assertEquals("Laser loop stream should stop on expiration", 0, engine.activeLaserStreamId)
        } finally {
            engine.release()
        }
    }

    @Test
    fun `pausing stops orbital laser loop and resuming restarts it while beam remains active`() {
        val engine = createReadyEngine()
        try {
            val sim = prepareSimulationWithChargedLaser(engine)
            sim.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
            sim.drainPendingCommands()
            assertNotEquals(0, engine.activeLaserStreamId)

            // Pause gameplay
            sim.togglePause()
            sim.drainPendingCommands()
            assertEquals(GamePhase.PAUSED, sim.phase)
            assertEquals("Pausing must stop the orbital laser loop", 0, engine.activeLaserStreamId)

            // Resume gameplay while beam still has remaining time
            sim.togglePause()
            sim.drainPendingCommands()
            assertEquals(GamePhase.PLAYING, sim.phase)
            assertTrue(sim.orbitalLaserActive)
            assertNotEquals("Resuming with active laser must restart the loop", 0, engine.activeLaserStreamId)
        } finally {
            engine.release()
        }
    }

    @Test
    fun `returning to title stops orbital laser loop and clears active state`() {
        val engine = createReadyEngine()
        try {
            val sim = prepareSimulationWithChargedLaser(engine)
            sim.activateSuperweapon(SuperweaponType.ORBITAL_LASER)
            sim.drainPendingCommands()
            assertNotEquals(0, engine.activeLaserStreamId)

            sim.returnToTitle()
            sim.drainPendingCommands()

            assertEquals(GamePhase.TITLE, sim.phase)
            assertFalse(sim.orbitalLaserActive)
            assertEquals("Returning to title must stop the orbital laser loop", 0, engine.activeLaserStreamId)
        } finally {
            engine.release()
        }
    }
}

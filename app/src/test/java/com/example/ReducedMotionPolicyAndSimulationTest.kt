package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.ProceduralSoundEngine
import com.example.game.GameSimulation
import com.example.render.AtomStrikeRenderer
import com.example.ui.resolveReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReducedMotionPolicyAndSimulationTest {
    @Test
    fun `resolveReducedMotion combines system and user preference`() {
        assertFalse(resolveReducedMotion(systemReducedMotion = false, userReducedMotionEnabled = false))
        assertTrue(resolveReducedMotion(systemReducedMotion = true, userReducedMotionEnabled = false))
        assertTrue(resolveReducedMotion(systemReducedMotion = false, userReducedMotionEnabled = true))
        assertTrue(resolveReducedMotion(systemReducedMotion = true, userReducedMotionEnabled = true))
    }

    @Test
    fun `simulation suppresses flash and camera shake when reduced motion is enabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        val sim = GameSimulation(soundEngine)

        try {
            sim.setReducedMotion(true)
            assertFalse(sim.triggerFlash(0.94f))
            sim.triggerCameraShake(1.9f)
            assertEquals(0f, sim.nukeFlashAlpha, 0.0001f)
            assertEquals(0f, sim.cameraShake, 0.0001f)

            // Enabling reduced motion mid-flash clears active flash and shake immediately
            sim.setReducedMotion(false)
            assertTrue(sim.triggerFlash(0.94f))
            sim.triggerCameraShake(1.8f)
            assertTrue(sim.nukeFlashAlpha > 0f)
            assertTrue(sim.cameraShake > 0f)

            sim.setReducedMotion(true)
            assertEquals(0f, sim.nukeFlashAlpha, 0.0001f)
            assertEquals(0f, sim.cameraShake, 0.0001f)
        } finally {
            soundEngine.release()
        }
    }

    @Test
    fun `default motion mode enforces WCAG 2_3_1 flash rate limit under 3 flashes per second`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val soundEngine = ProceduralSoundEngine(context)
        val sim = GameSimulation(soundEngine)

        try {
            sim.setReducedMotion(false)
            var triggeredCount = 0

            // Attempt 20 flashes spaced 0.05s apart across 1.0 second (0.00s..0.95s)
            for (i in 0 until 20) {
                if (sim.triggerFlash(0.94f)) {
                    triggeredCount++
                    assertTrue(
                        "Flash alpha must be capped to DEFAULT_MAX_FLASH_ALPHA",
                        sim.nukeFlashAlpha <= GameSimulation.DEFAULT_MAX_FLASH_ALPHA + 0.0001f,
                    )
                }
                sim.step(0.05f)
            }

            assertTrue(
                "WCAG 2.3.1 G19 requires fewer than 3 flashes per second, got $triggeredCount",
                triggeredCount < 3,
            )
            assertEquals(2, triggeredCount)

            // Once >1.0s has passed since the first flash, a new flash is allowed
            sim.step(0.05f)
            assertTrue(sim.triggerFlash(0.7f))
        } finally {
            soundEngine.release()
        }
    }

    @Test
    fun `renderer holds title and armory showcase camera static and zeroes shake in reduced motion`() {
        // Title showcase static when reducedMotion = true
        val titleT0 = AtomStrikeRenderer.computeShowcaseCamera(0f, armoryShowcaseActive = false, reducedMotion = true)
        val titleT5 = AtomStrikeRenderer.computeShowcaseCamera(5.0f, armoryShowcaseActive = false, reducedMotion = true)
        assertEquals(titleT0, titleT5)

        // Armory showcase static when reducedMotion = true
        val armoryT0 = AtomStrikeRenderer.computeShowcaseCamera(0f, armoryShowcaseActive = true, reducedMotion = true)
        val armoryT5 = AtomStrikeRenderer.computeShowcaseCamera(5.0f, armoryShowcaseActive = true, reducedMotion = true)
        assertEquals(armoryT0, armoryT5)

        // Normal mode still animates showcase camera
        val normalTitleT0 = AtomStrikeRenderer.computeShowcaseCamera(0f, armoryShowcaseActive = false, reducedMotion = false)
        val normalTitleT5 = AtomStrikeRenderer.computeShowcaseCamera(5.0f, armoryShowcaseActive = false, reducedMotion = false)
        assertNotEquals(normalTitleT0.eyeX, normalTitleT5.eyeX)

        // Camera shake is zeroed in reduced motion
        val (sxReduced, syReduced) = AtomStrikeRenderer.computeCameraShakeOffset(1.23f, 1.9f, reducedMotion = true)
        assertEquals(0f, sxReduced, 0.0001f)
        assertEquals(0f, syReduced, 0.0001f)

        // Camera shake is non-zero in normal mode
        val (sxNormal, syNormal) = AtomStrikeRenderer.computeCameraShakeOffset(1.23f, 1.9f, reducedMotion = false)
        assertTrue(sxNormal != 0f || syNormal != 0f)
    }
}

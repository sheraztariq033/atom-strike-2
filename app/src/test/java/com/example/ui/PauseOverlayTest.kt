package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.ui.theme.AtomStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PauseOverlayTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `pause overlay displays volume slider and reduced flash toggle and invokes callbacks`() {
        var sfxToggled = 0
        var hapticsToggled = 0
        var reducedFlashToggled = 0
        val liveVolumes = mutableListOf<Float>()
        val finishedVolumes = mutableListOf<Float>()

        composeRule.setContent {
            AtomStrikeTheme {
                PauseOverlay(
                    sfxEnabled = true,
                    sfxVolume = 0.75f,
                    hapticsEnabled = true,
                    reducedFlashAndShake = false,
                    onToggleSfx = { sfxToggled++ },
                    onSfxVolumeChange = { liveVolumes.add(it) },
                    onSfxVolumeChangeFinished = { finishedVolumes.add(it) },
                    onToggleHaptics = { hapticsToggled++ },
                    onToggleReducedFlashAndShake = { reducedFlashToggled++ },
                    onResume = {},
                    onRestart = {},
                    onReturnMenu = {},
                )
            }
        }

        composeRule.onNodeWithText("COMMAND PAUSED").assertIsDisplayed()
        composeRule.onNodeWithText("SFX Audio").assertIsDisplayed()
        composeRule.onNodeWithText("SFX Volume").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_sfx_volume_percent").assertTextEquals("75%")
        composeRule.onNodeWithText("Haptic Blast").assertIsDisplayed()
        composeRule.onNodeWithText("Reduce Flash & Shake").assertIsDisplayed()

        composeRule.onNodeWithTag("pause_sfx_switch").performClick()
        composeRule.onNodeWithTag("pause_haptics_switch").performClick()
        composeRule.onNodeWithTag("pause_reduced_flash_switch").performClick()

        assertEquals(1, sfxToggled)
        assertEquals(1, hapticsToggled)
        assertEquals(1, reducedFlashToggled)

        composeRule.onNodeWithTag("pause_sfx_volume_slider").performTouchInput {
            down(Offset(width * 0.75f, centerY))
            moveTo(Offset(width * 0.25f, centerY))
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Expected live volume callbacks during drag", liveVolumes.isNotEmpty())
        assertTrue("Expected finished volume callback after drag", finishedVolumes.isNotEmpty())
        assertTrue("Expected volume to decrease after drag", finishedVolumes.last() < 0.75f)
    }
}

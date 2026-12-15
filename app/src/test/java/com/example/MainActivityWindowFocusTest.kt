package com.example

import androidx.lifecycle.ViewModelProvider
import com.example.game.GamePhase
import com.example.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityWindowFocusTest {
    @Test
    fun onWindowFocusChangedFalse_pausesActiveGameplay() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            val viewModel = ViewModelProvider(activity)[GameViewModel::class.java]

            viewModel.startGame()
            viewModel.simulation.drainPendingCommands()
            assertEquals(GamePhase.PLAYING, viewModel.simulation.phase)

            // Simulate pulling down notification shade / transient focus loss
            activity.onWindowFocusChanged(false)
            viewModel.simulation.drainPendingCommands()

            assertEquals(GamePhase.PAUSED, viewModel.simulation.phase)
            assertEquals(GamePhase.PAUSED, viewModel.hudState.value.phase)
        } finally {
            controller.destroy()
            ShadowLooper.idleMainLooper()
        }
    }
}
